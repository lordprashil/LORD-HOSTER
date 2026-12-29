package com.lord.hoster.server

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Read-only HTTP/1.1 static server for a SAF folder chosen by the user.
 *
 * Behaviour:
 * - "/dir/" serves dir/index.html (then index.htm) when present; otherwise a generated listing.
 * - "/dir" (no trailing slash) redirects to "/dir/" so relative asset paths resolve correctly.
 * - "/file" streams the file. "/file/" is 404.
 *
 * Security and limits:
 * - GET and HEAD only; other methods get 405.
 * - Request heads are capped at [MAX_HEAD_BYTES] (431 when exceeded).
 * - At most [MAX_ACTIVE] requests run at once and [MAX_QUEUED] wait; extra connections get 503.
 * - Sockets have read timeouts. Every socket is closed in a finally block, and open sockets are closed on stop.
 * - Paths are decoded once and validated segment by segment. "." and ".." and any encoded
 *   separator are rejected with 403. Names starting with "." return 404. Control characters and
 *   malformed encodings return 400.
 * - Resolution walks SAF children one at a time, so nothing outside the selected root is reachable.
 * - Files stream in fixed-size chunks and are never loaded into memory.
 * - Unreadable SAF resources return 403. Unexpected failures return 500.
 */
class StaticHttpServer(
    private val context: Context,
    private val treeUri: Uri,
    val port: Int,
) {
    @Volatile
    private var running = false
    private var listener: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null
    private val openClients: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())

    /** Result of validating the request path before any SAF access. */
    private sealed interface ParsedPath {
        class Segments(val names: List<String>) : ParsedPath
        class Reject(val status: String, val body: String) : ParsedPath
    }

    fun start() {
        val socket = ServerSocket()
        try {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(port), BACKLOG)
        } catch (e: IOException) {
            closeQuietly(socket)
            throw e
        }
        listener = socket
        pool = ThreadPoolExecutor(
            MAX_ACTIVE, MAX_ACTIVE, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(MAX_QUEUED)
        ).apply { allowCoreThreadTimeOut(true) }
        running = true
        Thread({ acceptLoop(socket) }, "hoster-accept").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        closeQuietly(listener)
        listener = null
        pool?.shutdownNow()
        pool = null
        openClients.forEach { closeQuietly(it) }
        openClients.clear()
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running) {
            val client = try {
                server.accept()
            } catch (_: IOException) {
                break
            }
            openClients.add(client)
            val executor = pool
            if (executor == null) {
                openClients.remove(client)
                closeQuietly(client)
                break
            }
            try {
                executor.execute { runClient(client) }
            } catch (_: RejectedExecutionException) {
                openClients.remove(client)
                rejectBusy(client)
            }
        }
    }

    private fun runClient(client: Socket) {
        try {
            handleClient(client)
        } finally {
            openClients.remove(client)
            closeQuietly(client)
        }
    }

    private fun rejectBusy(client: Socket) {
        try {
            client.soTimeout = 500
            val out = client.getOutputStream()
            out.write(BUSY_RESPONSE)
            out.flush()
        } catch (_: IOException) {
            // The client already went away.
        } finally {
            closeQuietly(client)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = READ_TIMEOUT_MS
        socket.tcpNoDelay = true
        val out = BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE)
        try {
            val input = BufferedInputStream(socket.getInputStream(), BUFFER_SIZE)
            val head = readHead(input)
            if (head == null) {
                sendText(out, "431 Request Header Fields Too Large", "Request headers too large", isHead = false)
            } else if (head.isEmpty()) {
                // Connected and closed without sending anything.
            } else if (!isComplete(head)) {
                sendText(out, "400 Bad Request", "Incomplete request", isHead = false)
            } else {
                handleRequest(head, out)
            }
        } catch (_: SocketTimeoutException) {
            sendTextQuietly(out, "408 Request Timeout", "Request timed out")
        } catch (_: IOException) {
            // The client disconnected mid-transfer. Nothing more to send.
        } catch (_: Exception) {
            sendTextQuietly(out, "500 Internal Server Error", "Internal error")
        }
    }

    private fun handleRequest(head: String, out: OutputStream) {
        val requestLine = head.substringBefore('\n').trimEnd('\r')
        val parts = requestLine.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) {
            sendText(out, "400 Bad Request", "Bad request", isHead = false)
            return
        }
        val method = parts[0]
        val isHead = method == "HEAD"
        if (method != "GET" && !isHead) {
            sendText(out, "405 Method Not Allowed", "Method not allowed", isHead = false, extra = "Allow: GET, HEAD\r\n")
            return
        }
        if (!folderAccessible()) {
            sendText(out, "503 Service Unavailable", "The website folder is no longer accessible. Choose it again in HOSTER.", isHead)
            return
        }
        try {
            serve(parts[1], isHead, rangeHeader(head), out)
        } catch (_: SecurityException) {
            sendText(out, "403 Forbidden", "Forbidden", isHead)
        }
    }

    /**
     * Reads bytes up to the blank line that ends the request head.
     * Returns null when the head exceeds MAX_HEAD_BYTES, so an oversized head is never buffered.
     */
    private fun readHead(input: InputStream): String? {
        val buffer = ByteArrayOutputStream(512)
        var window = 0
        while (true) {
            val b = input.read()
            if (b < 0) break
            if (buffer.size() >= MAX_HEAD_BYTES) return null
            buffer.write(b)
            window = (window shl 8) or b
            if (window == CRLF_CRLF || (window and 0xFFFF) == LF_LF) break
        }
        return String(buffer.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun isComplete(head: String): Boolean =
        head.contains("\r\n\r\n") || head.contains("\n\n")

    private fun serve(target: String, isHead: Boolean, rangeSpec: String?, out: OutputStream) {
        val rawPath = target.substringBefore('?').substringBefore('#')
        if (!rawPath.startsWith("/")) {
            sendText(out, "400 Bad Request", "Bad request", isHead)
            return
        }
        val trailingSlash = rawPath.endsWith("/")
        when (val parsed = parsePath(rawPath)) {
            is ParsedPath.Reject -> sendText(out, parsed.status, parsed.body, isHead)
            is ParsedPath.Segments -> serveSegments(parsed.names, trailingSlash, isHead, rangeSpec, out)
        }
    }

    private fun serveSegments(
        segments: List<String>,
        trailingSlash: Boolean,
        isHead: Boolean,
        rangeSpec: String?,
        out: OutputStream,
    ) {
        val node = resolve(segments)
        if (node == null) {
            sendText(out, "404 Not Found", "Not found", isHead)
            return
        }
        if (!node.isDirectory) {
            if (trailingSlash) sendText(out, "404 Not Found", "Not found", isHead)
            else sendFile(node, isHead, rangeSpec, out)
            return
        }
        if (!trailingSlash) {
            redirect(out, canonicalDirectoryPath(segments))
            return
        }
        serveDirectory(node, segments, isHead, rangeSpec, out)
    }

    /**
     * Decodes and validates every path segment before any SAF access.
     * Rejects are explicit: malformed encodings are 400, traversal and separators are 403,
     * hidden names are 404, and control characters are 400.
     */
    private fun parsePath(rawPath: String): ParsedPath {
        val names = ArrayList<String>()
        for (raw in rawPath.split('/')) {
            if (raw.isEmpty()) continue
            val name = try {
                URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
            } catch (_: IllegalArgumentException) {
                return ParsedPath.Reject("400 Bad Request", "Malformed URL")
            }
            if (name.any { it < ' ' || it == '\u007F' }) {
                return ParsedPath.Reject("400 Bad Request", "Malformed URL")
            }
            if (name == "." || name == ".." || name.contains('/') || name.contains('\\')) {
                return ParsedPath.Reject("403 Forbidden", "Forbidden")
            }
            if (name.startsWith(".")) {
                return ParsedPath.Reject("404 Not Found", "Not found")
            }
            names += name
        }
        return ParsedPath.Segments(names)
    }

    private fun serveDirectory(
        dir: DocumentFile,
        segments: List<String>,
        isHead: Boolean,
        rangeSpec: String?,
        out: OutputStream,
    ) {
        // Check readability first. An unreadable directory must not reach index lookup or listing.
        if (!dir.canRead()) {
            sendText(out, "403 Forbidden", "This folder cannot be read.", isHead)
            return
        }
        val index = listOf("index.html", "index.htm")
            .asSequence()
            .mapNotNull { dir.findFile(it) }
            .firstOrNull { it.isFile }
        if (index != null) {
            sendFile(index, isHead, rangeSpec, out)
            return
        }

        val entries = dir.listFiles()
            .mapNotNull { child ->
                val name = child.name ?: return@mapNotNull null
                if (name.isEmpty() || name.startsWith(".")) return@mapNotNull null
                DirEntry(name, child.isDirectory, if (child.isFile) child.length() else 0L)
            }
            .sortedWith(compareBy<DirEntry>({ !it.isDirectory }, { it.name.lowercase() }))

        val truncated = entries.size > DirectoryPage.MAX_ENTRIES
        val shown = if (truncated) entries.subList(0, DirectoryPage.MAX_ENTRIES) else entries
        val body = DirectoryPage.render(segments, shown, truncated, entries.size)
        sendBytes(
            out,
            "200 OK",
            "text/html; charset=utf-8",
            body,
            isHead,
            extra = "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'\r\n",
        )
    }

    /** Walks the tree one verified child at a time. Returns null when a segment does not exist. */
    private fun resolve(segments: List<String>): DocumentFile? {
        var node: DocumentFile = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        for (segment in segments) {
            if (!isSafeName(segment)) return null
            node = node.findFile(segment) ?: return null
        }
        return node
    }

    private fun isSafeName(name: String): Boolean =
        name.isNotEmpty() &&
            name != "." &&
            name != ".." &&
            !name.startsWith(".") &&
            name.none { it == '/' || it == '\\' || it == '\u0000' }

    private fun canonicalDirectoryPath(segments: List<String>): String =
        "/" + segments.joinToString("") { DirectoryPage.encodeSegment(it) + "/" }

    private fun folderAccessible(): Boolean = try {
        val granted = context.contentResolver.persistedUriPermissions
            .any { it.uri == treeUri && it.isReadPermission }
        granted && DocumentFile.fromTreeUri(context, treeUri)?.let { it.exists() && it.canRead() } == true
    } catch (_: SecurityException) {
        false
    }

    private fun sendFile(file: DocumentFile, isHead: Boolean, rangeSpec: String?, out: OutputStream) {
        val input: InputStream? = try {
            context.contentResolver.openInputStream(file.uri)
        } catch (_: SecurityException) {
            null
        } catch (_: IOException) {
            sendText(out, "500 Internal Server Error", "The file could not be opened.", isHead)
            return
        }
        if (input == null) {
            sendText(out, "403 Forbidden", "This file cannot be read.", isHead)
            return
        }
        input.use { stream ->
            val length = file.length()
            val mime = MimeTypes.forName(file.name.orEmpty())
            when (val range = if (length >= 0) parseRange(rangeSpec, length) else RangeParse.None) {
                is RangeParse.Unsatisfiable ->
                    sendText(out, "416 Range Not Satisfiable", "Requested range not satisfiable", isHead, "Content-Range: bytes */$length\r\n")
                is RangeParse.Partial -> sendPartial(stream, mime, length, range, isHead, out)
                RangeParse.None -> sendWhole(stream, mime, length, isHead, out)
            }
        }
    }

    /**
     * Full-file response. With a known length, exactly that many bytes are sent, and a source that
     * ends early throws EOFException, so the connection drops instead of passing a truncated body.
     * With an unknown length (-1), the body ends where the source ends, which is correct without a Content-Length.
     */
    private fun sendWhole(stream: InputStream, mime: String, length: Long, isHead: Boolean, out: OutputStream) {
        val header = StringBuilder("HTTP/1.1 200 OK\r\n")
        header.append("Content-Type: ").append(mime).append("\r\n")
        if (length >= 0) header.append("Content-Length: ").append(length).append("\r\n")
        header.append("Accept-Ranges: bytes\r\n")
        header.append("Cache-Control: no-cache\r\n")
        header.append("X-Content-Type-Options: nosniff\r\n")
        header.append("Connection: close\r\n\r\n")
        out.write(header.toString().toByteArray(Charsets.ISO_8859_1))
        if (!isHead) {
            if (length >= 0) copyLimited(stream, out, length) else stream.copyTo(out, BUFFER_SIZE)
        }
        out.flush()
    }

    private fun sendPartial(
        stream: InputStream,
        mime: String,
        length: Long,
        range: RangeParse.Partial,
        isHead: Boolean,
        out: OutputStream,
    ) {
        val count = range.end - range.start + 1
        // Skip before writing the 206 header, so a file that is shorter than expected gets a clean 416.
        if (!isHead && !skipFully(stream, range.start)) {
            sendText(out, "416 Range Not Satisfiable", "Requested range not satisfiable", isHead, "Content-Range: bytes */$length\r\n")
            return
        }
        val header = "HTTP/1.1 206 Partial Content\r\n" +
            "Content-Type: $mime\r\n" +
            "Content-Length: $count\r\n" +
            "Content-Range: bytes ${range.start}-${range.end}/$length\r\n" +
            "Accept-Ranges: bytes\r\n" +
            "Cache-Control: no-cache\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        if (!isHead) copyLimited(stream, out, count)
        out.flush()
    }

    /** Result of interpreting a Range header against a known file length. */
    private sealed interface RangeParse {
        data object None : RangeParse
        class Partial(val start: Long, val end: Long) : RangeParse
        data object Unsatisfiable : RangeParse
    }

    /**
     * Supports one range in the forms bytes=a-b, bytes=a-, and bytes=-n.
     * Multi-range requests and unknown units are ignored, so the full file is served as RFC 9110 allows.
     */
    private fun parseRange(spec: String?, length: Long): RangeParse {
        if (spec == null || !spec.startsWith("bytes=", ignoreCase = true)) return RangeParse.None
        val value = spec.substring(6).trim()
        if (value.contains(',')) return RangeParse.None
        val dash = value.indexOf('-')
        if (dash < 0) return RangeParse.None

        // Syntax first. A malformed header is ignored, so the full file is served.
        val first = value.substring(0, dash).trim()
        val last = value.substring(dash + 1).trim()
        val firstPos: Long? = if (first.isEmpty()) null else (parseDigits(first) ?: return RangeParse.None)
        val lastPos: Long? = if (last.isEmpty()) null else (parseDigits(last) ?: return RangeParse.None)
        if (firstPos == null && lastPos == null) return RangeParse.None

        // An empty representation has no satisfiable byte range.
        if (length == 0L) return RangeParse.Unsatisfiable

        if (firstPos == null) {
            // Suffix form "-n": the last n bytes. n larger than the file means the whole file. n == 0 is unsatisfiable.
            val suffix = lastPos ?: return RangeParse.None
            if (suffix == 0L) return RangeParse.Unsatisfiable
            return RangeParse.Partial((length - suffix).coerceAtLeast(0L), length - 1)
        }

        // Absolute form "a-" or "a-b". A first position at or beyond the end is unsatisfiable.
        // Oversized numbers saturate to Long.MAX_VALUE, so they take this path correctly.
        if (firstPos >= length) return RangeParse.Unsatisfiable
        if (lastPos != null && lastPos < firstPos) return RangeParse.Unsatisfiable
        val end = if (lastPos == null) length - 1 else minOf(lastPos, length - 1)
        return RangeParse.Partial(firstPos, end)
    }

    /**
     * Parses a run of ASCII digits. Values above Long.MAX_VALUE saturate to Long.MAX_VALUE instead of failing,
     * because a syntactically valid oversized byte position is meaningful to the range rules.
     * Returns null for empty input or any non-digit character.
     */
    private fun parseDigits(text: String): Long? {
        if (text.isEmpty()) return null
        var value = 0L
        for (c in text) {
            if (c !in '0'..'9') return null
            val digit = (c - '0').toLong()
            value = if (value > (Long.MAX_VALUE - digit) / 10L) Long.MAX_VALUE else value * 10L + digit
        }
        return value
    }

    /** Skips exactly [count] bytes. Returns false if the stream ends first. */
    private fun skipFully(stream: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (stream.read() < 0) return false
                remaining--
            }
        }
        return true
    }

    /**
     * Copies exactly [count] bytes. If the source ends early, throws EOFException so the connection
     * closes without a complete response. A shorter body must never pass as the advertised length.
     * Headers are already sent at this point, so no error response can follow. handleClient treats
     * an IOException as a dropped connection and runClient closes the socket.
     */
    private fun copyLimited(input: InputStream, out: OutputStream, count: Long) {
        val buffer = ByteArray(BUFFER_SIZE)
        var remaining = count
        while (remaining > 0L) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) {
                throw EOFException("Source ended with $remaining bytes still owed to the advertised Content-Length")
            }
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    /** Returns the first Range header value from the request head, or null. */
    private fun rangeHeader(head: String): String? =
        head.split('\n')
            .drop(1)
            .map { it.trimEnd('\r') }
            .firstOrNull { it.length > 6 && it.regionMatches(0, "Range:", 0, 6, ignoreCase = true) }
            ?.substring(6)
            ?.trim()

    private fun redirect(out: OutputStream, location: String) {
        val header = "HTTP/1.1 301 Moved Permanently\r\n" +
            "Location: $location\r\n" +
            "Content-Length: 0\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun sendBytes(
        out: OutputStream,
        status: String,
        contentType: String,
        body: ByteArray,
        isHead: Boolean,
        extra: String = "",
    ) {
        val header = "HTTP/1.1 $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-cache\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            extra +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        if (!isHead) out.write(body)
        out.flush()
    }

    private fun sendText(out: OutputStream, status: String, body: String, isHead: Boolean, extra: String = "") {
        sendBytes(out, status, "text/plain; charset=utf-8", body.toByteArray(Charsets.UTF_8), isHead, extra)
    }

    private fun sendTextQuietly(out: OutputStream, status: String, body: String) {
        try {
            sendText(out, status, body, isHead = false)
        } catch (_: IOException) {
        }
    }

    private fun closeQuietly(closeable: Closeable?) {
        try {
            closeable?.close()
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val MAX_HEAD_BYTES = 8 * 1024
        const val MAX_ACTIVE = 4
        const val MAX_QUEUED = 12
        const val BACKLOG = 16
        const val READ_TIMEOUT_MS = 10_000
        const val BUFFER_SIZE = 16 * 1024
        const val CRLF_CRLF = 0x0D0A0D0A
        const val LF_LF = 0x0A0A
        val BUSY_RESPONSE =
            "HTTP/1.1 503 Service Unavailable\r\nRetry-After: 2\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                .toByteArray(Charsets.ISO_8859_1)
    }
}

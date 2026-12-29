package com.lord.hoster.server

import com.lord.hoster.util.formatBytes
import java.net.URLEncoder

/** One child of a directory, as shown in a generated listing. */
class DirEntry(val name: String, val isDirectory: Boolean, val size: Long)

/**
 * Generates the HOSTER-styled directory listing.
 * All user-controlled text is HTML-escaped and every link is URL-encoded.
 * The page contains no scripts, and the response CSP forbids them as well.
 */
object DirectoryPage {

    const val MAX_ENTRIES = 1000

    /** Percent-encodes one path segment. Spaces become %20 rather than '+'. */
    fun encodeSegment(name: String): String =
        URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    fun render(segments: List<String>, entries: List<DirEntry>, truncated: Boolean, totalCount: Int): ByteArray {
        val depth = segments.size
        val title = "Index of /" + segments.joinToString("") { escape(it) + "/" }
        val sb = StringBuilder(8192)

        sb.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.append("<title>").append(title).append("</title>")
        sb.append("<style>").append(CSS).append("</style></head><body><main>")

        sb.append("<div class=\"brand\">HOSTER</div>")
        sb.append("<h1>").append(title).append("</h1>")

        // Breadcrumbs. From a directory at depth d, "../" repeated (d - k) times reaches the ancestor with k segments.
        sb.append("<nav class=\"crumbs\" aria-label=\"Path\">")
        if (depth == 0) {
            sb.append("<span class=\"here\">root</span>")
        } else {
            sb.append("<a href=\"").append("../".repeat(depth)).append("\">root</a>")
            for (k in 1..depth) {
                sb.append("<span class=\"sep\">/</span>")
                val label = escape(segments[k - 1])
                if (k == depth) {
                    sb.append("<span class=\"here\">").append(label).append("</span>")
                } else {
                    sb.append("<a href=\"").append("../".repeat(depth - k)).append("\">")
                        .append(label).append("</a>")
                }
            }
        }
        sb.append("</nav>")

        sb.append("<ul class=\"list\">")
        if (depth > 0) {
            sb.append("<li><a class=\"row up\" href=\"../\">")
            sb.append("<span class=\"badge\">UP</span>")
            sb.append("<span class=\"name\">Parent directory</span>")
            sb.append("<span class=\"meta\">..</span></a></li>")
        }
        for (entry in entries) {
            val href = encodeSegment(entry.name) + if (entry.isDirectory) "/" else ""
            val kind = if (entry.isDirectory) "dir" else "file"
            val badge = if (entry.isDirectory) "DIR" else extensionBadge(entry.name)
            val meta = if (entry.isDirectory) "Folder" else formatBytes(entry.size)
            sb.append("<li><a class=\"row ").append(kind).append("\" href=\"").append(href).append("\">")
            sb.append("<span class=\"badge\">").append(badge).append("</span>")
            sb.append("<span class=\"name\">").append(escape(entry.name)).append("</span>")
            sb.append("<span class=\"meta\">").append(meta).append("</span></a></li>")
        }
        sb.append("</ul>")

        if (entries.isEmpty()) {
            sb.append("<p class=\"empty\">This folder is empty.</p>")
        }

        sb.append("<footer>").append(totalCount).append(if (totalCount == 1) " item" else " items")
        if (truncated) sb.append(" · showing the first ").append(MAX_ENTRIES)
        sb.append(" · served by HOSTER</footer>")
        sb.append("</main></body></html>")

        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun extensionBadge(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return "FILE"
        val ext = name.substring(dot + 1)
        if (ext.length > 5) return "FILE"
        return escape(ext.uppercase())
    }

    private fun escape(text: String): String {
        val sb = StringBuilder(text.length + 8)
        for (c in text) {
            when (c) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private const val CSS = """
:root{color-scheme:dark}
*{box-sizing:border-box}
html,body{margin:0;min-height:100%}
body{background:radial-gradient(900px 520px at 12% 0%,rgba(124,58,237,.22),transparent 70%),#050409;color:#F2EEFF;font:15px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:920px;margin:0 auto;padding:20px 16px 40px}
.brand{font-weight:700;letter-spacing:.14em;font-size:12px;color:#fff}
h1{font-size:19px;font-weight:600;margin:6px 0 12px;word-break:break-all}
.crumbs{display:flex;flex-wrap:wrap;gap:4px;align-items:center;font-size:13px;color:#8E85A8;margin-bottom:16px}
.crumbs a{color:#C4A5FF;text-decoration:none;padding:2px 4px;border-radius:6px}
.crumbs a:hover{background:rgba(168,85,247,.16)}
.crumbs .here{color:#F2EEFF;padding:2px 4px}
.list{list-style:none;margin:0;padding:0;display:grid;gap:8px}
.row{display:grid;grid-template-columns:58px minmax(0,1fr) auto;align-items:center;gap:12px;padding:11px 14px;border-radius:14px;background:linear-gradient(180deg,rgba(168,85,247,.10),rgba(124,58,237,.04));border:1px solid rgba(196,165,255,.16);color:#F2EEFF;text-decoration:none}
.row:hover,.row:focus-visible{border-color:rgba(196,165,255,.48);background:linear-gradient(180deg,rgba(168,85,247,.20),rgba(124,58,237,.09));outline:none}
.badge{font-size:10px;font-weight:700;letter-spacing:.08em;text-align:center;padding:5px 0;border-radius:10px;background:rgba(168,85,247,.20);color:#C4A5FF}
.file .badge{background:rgba(142,133,168,.16);color:#B9B2CC}
.up .badge{background:rgba(155,232,192,.14);color:#9BE8C0}
.dir .name{font-weight:600}
.name{min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.meta{color:#8E85A8;font-size:12px;white-space:nowrap}
.empty,footer{color:#8E85A8;font-size:13px;margin-top:16px}
@media (max-width:480px){.row{grid-template-columns:48px minmax(0,1fr);}.meta{grid-column:2;}}
"""
}

package com.lord.hoster.server

/** Content types for static assets. Unknown extensions fall back to application/octet-stream. */
object MimeTypes {
    private val byExtension = mapOf(
        // Documents and scripts
        "html" to "text/html; charset=utf-8",
        "htm" to "text/html; charset=utf-8",
        "css" to "text/css; charset=utf-8",
        "js" to "text/javascript; charset=utf-8",
        "mjs" to "text/javascript; charset=utf-8",
        "json" to "application/json; charset=utf-8",
        "map" to "application/json; charset=utf-8",
        "webmanifest" to "application/manifest+json; charset=utf-8",
        "txt" to "text/plain; charset=utf-8",
        "md" to "text/markdown; charset=utf-8",
        "csv" to "text/csv; charset=utf-8",
        "xml" to "application/xml; charset=utf-8",
        "wasm" to "application/wasm",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        // Images
        "svg" to "image/svg+xml",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "avif" to "image/avif",
        "bmp" to "image/bmp",
        "ico" to "image/x-icon",
        // Fonts
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "ttc" to "font/collection",
        "eot" to "application/vnd.ms-fontobject",
        // Audio
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/ogg",
        "flac" to "audio/flac",
        "aac" to "audio/aac",
        "m4a" to "audio/mp4",
        "weba" to "audio/webm",
        // Video
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "webm" to "video/webm",
        "ogv" to "video/ogg",
        "mov" to "video/quicktime",
    )

    /** Looks up the type from the extension only. Matching is case-insensitive. */
    fun forName(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        return byExtension[extension] ?: "application/octet-stream"
    }
}

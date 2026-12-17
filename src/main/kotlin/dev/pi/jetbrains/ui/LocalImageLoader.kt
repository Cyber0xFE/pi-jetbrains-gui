package dev.pi.jetbrains.ui

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Base64

/**
 * Loads local images referenced by Markdown in the webview and encodes them as data URIs.
 *
 * The webview is loaded with `JBCefBrowser.loadHTML()`, which has no base URL, so relative
 * `![alt](path)` references cannot be resolved by Chromium. The webview forwards the path to the
 * host instead, and the host resolves it against the project root.
 */
internal object LocalImageLoader {
    private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    private val MIME_TYPES = mapOf(
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "bmp" to "image/bmp",
        "svg" to "image/svg+xml",
    )

    fun load(basePath: Path?, rawPath: String): String {
        val file = resolve(basePath, rawPath)
            ?: throw IllegalArgumentException("cannot resolve image path: $rawPath")
        if (!Files.isRegularFile(file)) throw IllegalArgumentException("image not found: $rawPath")
        val extension = file.fileName?.toString()?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val mimeType = MIME_TYPES[extension]
            ?: throw IllegalArgumentException("unsupported image type: $rawPath")
        if (Files.size(file) > MAX_IMAGE_BYTES) {
            throw IllegalArgumentException("image is too large: $rawPath")
        }
        return "data:$mimeType;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(file))
    }

    private fun resolve(basePath: Path?, rawPath: String): Path? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return null
        val path = runCatching { Paths.get(trimmed) }.getOrNull() ?: return null
        if (path.isAbsolute) return path.normalize()
        return basePath?.resolve(path)?.normalize()
    }
}

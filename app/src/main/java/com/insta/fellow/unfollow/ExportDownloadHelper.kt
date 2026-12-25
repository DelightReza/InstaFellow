package com.insta.fellow.unfollow

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.URLUtil
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed interface ExportDownloadResult {
    data class Success(val fileName: String, val bytesWritten: Long, val savedToPublicDownloads: Boolean) :
        ExportDownloadResult

    data class NotAZip(val detail: String, val urlForBrowser: String) : ExportDownloadResult
    data class BlobUnsupported(val detail: String) : ExportDownloadResult
    data class Blocked(val url: String) : ExportDownloadResult
    data class Failed(val detail: String, val urlForBrowser: String) : ExportDownloadResult
}

/**
 * Downloads Instagram/Meta export files with per-hop WebView CookieManager cookies across
 * cross-domain redirects, validates HTTP status and ZIP magic bytes so HTML login/error
 * pages are never saved as corrupt `.zip` files, and writes atomically to Downloads.
 */
object ExportDownloadHelper {

    private const val MAX_REDIRECTS = 10
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val PEEK_BYTES = 64
    private const val BUFFER_BYTES = 64 * 1024

    fun downloadExport(
        context: Context,
        initialUrl: String,
        userAgent: String,
        contentDisposition: String,
        listenerMimeType: String,
        initialReferer: String?,
        webProfileName: String,
    ): ExportDownloadResult {
        if (initialUrl.startsWith("blob:", ignoreCase = true)) {
            DebugLogger.log(DebugTag.WEB, "Download rejected: blob URL cannot be fetched via HTTP")
            return ExportDownloadResult.BlobUnsupported("blob URL")
        }
        if (!initialUrl.startsWith("https://", ignoreCase = true) || !InstagramAuthHelper.isAllowedUrl(initialUrl)) {
            DebugLogger.log(
                DebugTag.ERROR,
                "Download blocked (disallowed URL): ${InstagramAuthHelper.formatDisplayUrl(initialUrl)}",
            )
            return ExportDownloadResult.Blocked(initialUrl)
        }

        val cookieManager = WebProfileHelper.getCookieManager(webProfileName)
        var currentUrl = initialUrl
        var referer = initialReferer?.takeIf { InstagramAuthHelper.isAllowedUrl(it) }
        var connection: HttpURLConnection? = null

        try {
            var hop = 0
            while (hop <= MAX_REDIRECTS) {
                if (!currentUrl.startsWith("https://", ignoreCase = true) ||
                    !InstagramAuthHelper.isAllowedUrl(currentUrl)
                ) {
                    DebugLogger.log(
                        DebugTag.ERROR,
                        "Download redirect blocked at hop $hop: ${InstagramAuthHelper.formatDisplayUrl(currentUrl)}",
                    )
                    return ExportDownloadResult.Blocked(currentUrl)
                }

                connection?.disconnect()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", "*/*")
                    // Request raw bytes so ZIP archives are never altered by double-gzip decoding
                    setRequestProperty("Accept-Encoding", "identity")
                    if (userAgent.isNotBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    if (!referer.isNullOrBlank()) {
                        setRequestProperty("Referer", referer)
                    }
                    val cookieHeader = runCatching { cookieManager.getCookie(currentUrl) }.getOrNull()
                    if (!cookieHeader.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookieHeader)
                    }
                }
                connection = conn

                val code = conn.responseCode
                persistSetCookies(cookieManager, currentUrl, conn)

                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        DebugLogger.log(DebugTag.ERROR, "Download redirect ($code) missing Location header")
                        return ExportDownloadResult.Failed("Redirect missing target URL", currentUrl)
                    }
                    val nextUrl = resolveRedirectUrl(currentUrl, location)
                        ?: return ExportDownloadResult.Failed("Invalid redirect URL", currentUrl)
                    DebugLogger.log(
                        DebugTag.WEB,
                        "Download redirect hop ${hop + 1} ($code) -> ${InstagramAuthHelper.formatDisplayUrl(nextUrl)}",
                    )
                    referer = currentUrl
                    currentUrl = nextUrl
                    hop++
                    continue
                }

                val responseMime = conn.contentType?.substringBefore(';')?.trim().orEmpty()
                val responseDisposition = conn.getHeaderField("Content-Disposition").orEmpty()
                val expectedLength = conn.contentLengthLong
                val effectiveDisposition = responseDisposition.ifBlank { contentDisposition }
                val effectiveMime = responseMime.ifBlank { listenerMimeType }

                val rawName = extractFileNameFromDisposition(effectiveDisposition)
                    ?: URLUtil.guessFileName(currentUrl, effectiveDisposition, effectiveMime)
                val safeName = sanitizeDownloadFileName(rawName)
                val expectsZip = isZipExpected(safeName, effectiveMime, listenerMimeType)

                DebugLogger.log(
                    DebugTag.WEB,
                    "Download response: HTTP $code, hops=$hop, mime=$effectiveMime, " +
                        "len=$expectedLength, file=$safeName, target=${InstagramAuthHelper.formatDisplayUrl(currentUrl)}",
                )

                if (code !in 200..299) {
                    return ExportDownloadResult.Failed("HTTP $code", currentUrl)
                }

                val rawStream = conn.inputStream
                val peekBuffer = ByteArray(PEEK_BYTES)
                val peekedCount = readFullyUpTo(rawStream, peekBuffer)
                if (peekedCount <= 0) {
                    return ExportDownloadResult.Failed("Server returned empty file", currentUrl)
                }

                val looksHtml = responseMime.contains("text/html", ignoreCase = true) ||
                    looksLikeHtml(peekBuffer, peekedCount)
                val isZip = hasZipMagic(peekBuffer, peekedCount)

                DebugLogger.log(
                    DebugTag.WEB,
                    "Download payload check: expectsZip=$expectsZip, isZipMagic=$isZip, looksHtml=$looksHtml",
                )

                if (expectsZip && (looksHtml || !isZip)) {
                    val reason = if (looksHtml) {
                        "Instagram returned a web page instead of a ZIP archive"
                    } else {
                        "Downloaded file is not a valid ZIP archive"
                    }
                    return ExportDownloadResult.NotAZip(reason, currentUrl)
                }

                val outputMime = when {
                    isZip -> "application/zip"
                    effectiveMime.isNotBlank() -> effectiveMime
                    else -> "application/octet-stream"
                }

                val finalName = if (isZip && !safeName.endsWith(".zip", ignoreCase = true)) {
                    sanitizeDownloadFileName("$safeName.zip")
                } else {
                    safeName
                }

                return writeVerifiedDownload(
                    context = context,
                    fileName = finalName,
                    mimeType = outputMime,
                    peekBuffer = peekBuffer,
                    peekedCount = peekedCount,
                    remainingStream = rawStream,
                    expectedLength = expectedLength,
                    finalUrl = currentUrl,
                )
            }

            return ExportDownloadResult.Failed("Too many redirects", currentUrl)
        } catch (err: Exception) {
            DebugLogger.log(DebugTag.ERROR, "Export download error: ${err.javaClass.simpleName}: ${err.message}")
            return ExportDownloadResult.Failed(err.message ?: err.javaClass.simpleName, currentUrl)
        } finally {
            connection?.disconnect()
            runCatching { cookieManager.flush() }
        }
    }

    private fun writeVerifiedDownload(
        context: Context,
        fileName: String,
        mimeType: String,
        peekBuffer: ByteArray,
        peekedCount: Int,
        remainingStream: InputStream,
        expectedLength: Long,
        finalUrl: String,
    ): ExportDownloadResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return ExportDownloadResult.Failed("Could not create file in Downloads", finalUrl)

            var bytesWritten = 0L
            return try {
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not open Downloads output stream")
                out.use { stream ->
                    bytesWritten = copyWithHeader(peekBuffer, peekedCount, remainingStream, stream)
                }
                if (expectedLength > 0L && bytesWritten != expectedLength) {
                    throw IllegalStateException("Incomplete download ($bytesWritten / $expectedLength bytes)")
                }
                if (bytesWritten <= 0L) {
                    throw IllegalStateException("Downloaded file was empty")
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                DebugLogger.log(DebugTag.WEB, "Download saved to Downloads: $fileName ($bytesWritten bytes)")
                ExportDownloadResult.Success(fileName, bytesWritten, savedToPublicDownloads = true)
            } catch (err: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                DebugLogger.log(DebugTag.ERROR, "Download aborted & cleaned up: ${err.message}")
                ExportDownloadResult.Failed(err.message ?: "Download incomplete", finalUrl)
            }
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        val target = uniqueFile(dir, fileName)
        var bytesWritten = 0L
        return try {
            FileOutputStream(target).use { out ->
                bytesWritten = copyWithHeader(peekBuffer, peekedCount, remainingStream, out)
            }
            if (expectedLength > 0L && bytesWritten != expectedLength) {
                throw IllegalStateException("Incomplete download ($bytesWritten / $expectedLength bytes)")
            }
            if (bytesWritten <= 0L) {
                throw IllegalStateException("Downloaded file was empty")
            }
            DebugLogger.log(DebugTag.WEB, "Download saved: ${target.name} ($bytesWritten bytes)")
            ExportDownloadResult.Success(target.name, bytesWritten, savedToPublicDownloads = false)
        } catch (err: Exception) {
            runCatching { if (target.exists()) target.delete() }
            ExportDownloadResult.Failed(err.message ?: "Download incomplete", finalUrl)
        }
    }

    private fun copyWithHeader(
        peekBuffer: ByteArray,
        peekedCount: Int,
        input: InputStream,
        output: OutputStream,
    ): Long {
        output.write(peekBuffer, 0, peekedCount)
        var total = peekedCount.toLong()
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        output.flush()
        return total
    }

    private fun readFullyUpTo(input: InputStream, target: ByteArray): Int {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    private fun persistSetCookies(
        cookieManager: CookieManager,
        url: String,
        connection: HttpURLConnection,
    ) {
        runCatching {
            val headers = connection.headerFields ?: return
            for ((key, values) in headers) {
                if (key.equals("Set-Cookie", ignoreCase = true) && values != null) {
                    for (cookie in values) {
                        if (!cookie.isNullOrBlank()) {
                            cookieManager.setCookie(url, cookie)
                        }
                    }
                }
            }
        }
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (index < 1000) {
            val next = File(dir, "${stem}_$index$ext")
            if (!next.exists()) return next
            index++
        }
        return File(dir, "${System.currentTimeMillis()}_$fileName")
    }

    internal fun resolveRedirectUrl(baseUrl: String, location: String): String? {
        return runCatching { URI(baseUrl).resolve(location.trim()).toString() }.getOrNull()
    }

    internal fun isZipExpected(fileName: String, responseMime: String, listenerMime: String): Boolean {
        if (fileName.endsWith(".zip", ignoreCase = true)) return true
        val lowerResp = responseMime.lowercase()
        val lowerList = listenerMime.lowercase()
        return lowerResp.contains("zip") || lowerList.contains("zip")
    }

    /**
     * Checks standard ZIP magic bytes:
     * - `PK\x03\x04` (local file header)
     * - `PK\x05\x06` (empty archive end of central directory)
     * - `PK\x07\x08` (spanned archive)
     */
    internal fun hasZipMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < 4) return false
        val p = bytes[0] == 0x50.toByte()
        val k = bytes[1] == 0x4B.toByte()
        if (!p || !k) return false
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return (b2 == 0x03 && b3 == 0x04) ||
            (b2 == 0x05 && b3 == 0x06) ||
            (b2 == 0x07 && b3 == 0x08)
    }

    /**
     * Detects HTML payloads (login walls, error pages, redirect stubs) even when
     * preceded by UTF-8 BOM or whitespace.
     */
    internal fun looksLikeHtml(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length <= 0) return false
        var start = 0
        if (length >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            start = 3
        }
        val snippet = String(bytes, start, length - start, StandardCharsets.UTF_8)
            .trimStart()
            .lowercase()
        return snippet.startsWith("<!doctype html") ||
            snippet.startsWith("<html") ||
            snippet.startsWith("<head") ||
            snippet.startsWith("<body") ||
            snippet.startsWith("<script") ||
            snippet.startsWith("<!--")
    }

    internal fun extractFileNameFromDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)""").find(disposition)
        if (utf8Match != null) {
            val decoded = runCatching {
                URLDecoder.decode(utf8Match.groupValues[1].trim().trim('"'), StandardCharsets.UTF_8.name())
            }.getOrNull()
            if (!decoded.isNullOrBlank()) return decoded
        }
        val quotedMatch = Regex("""filename\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(disposition)
        if (quotedMatch != null) {
            val value = quotedMatch.groupValues[1].trim()
            if (value.isNotEmpty()) return value
        }
        val plainMatch = Regex("""filename\s*=\s*([^;\s]+)""", RegexOption.IGNORE_CASE).find(disposition)
        if (plainMatch != null) {
            val value = plainMatch.groupValues[1].trim().trim('"')
            if (value.isNotEmpty()) return value
        }
        return null
    }

    internal fun sanitizeDownloadFileName(raw: String): String {
        val baseName = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._()\- ]"""), "_")
            .trim()
        if (baseName.isEmpty() || baseName == "." || baseName == "..") {
            return "instagram_export.zip"
        }
        return baseName.takeLast(120)
    }
}

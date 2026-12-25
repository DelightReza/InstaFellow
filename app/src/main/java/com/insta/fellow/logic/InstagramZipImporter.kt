package com.insta.fellow.logic

import com.insta.fellow.unfollow.ExportDownloadHelper
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

class InvalidZipFormatException(
    val isHtml: Boolean,
    message: String,
) : IllegalArgumentException(message)

data class InstagramZipImportResult(
    val followers: List<String> = emptyList(),
    val following: List<String> = emptyList(),
    val pendingFollowRequests: List<String> = emptyList(),
    val recentFollowRequests: List<String> = emptyList(),
    val recentlyUnfollowed: List<String> = emptyList(),
    val hasFollowersFile: Boolean = false,
    val hasFollowingFile: Boolean = false,
    val matchedFileCount: Int = 0,
) {
    val hasAnyFollowRequestsData: Boolean
        get() = pendingFollowRequests.isNotEmpty() ||
            recentFollowRequests.isNotEmpty() ||
            recentlyUnfollowed.isNotEmpty()
}

/**
 * Extracts Instagram export lists directly from an Instagram Data Export `.zip` stream.
 * Supports both HTML and JSON layouts under `connections/followers_and_following/`.
 */
object InstagramZipImporter {

    private const val MAX_ENTRIES = 5000
    private const val MAX_ENTRY_BYTES = 15 * 1024 * 1024
    private const val HEADER_PEEK_BYTES = 64

    enum class ExportKind {
        FOLLOWERS,
        FOLLOWING,
        PENDING_FOLLOW_REQUESTS,
        RECENT_FOLLOW_REQUESTS,
        RECENTLY_UNFOLLOWED,
    }

    /**
     * Classifies a zip entry path strictly by its base filename so parent folders like
     * `followers_and_following/` never collide with file matching.
     */
    internal fun classifyEntryName(entryPath: String): ExportKind? {
        val normalized = entryPath.replace('\\', '/')
        if (normalized.endsWith("/") || normalized.startsWith("__MACOSX/", ignoreCase = true)) {
            return null
        }
        val baseName = normalized.substringAfterLast('/').lowercase()
        if (baseName.isEmpty() || baseName.startsWith("._")) return null

        val isSupportedExt = baseName.endsWith(".html") ||
            baseName.endsWith(".htm") ||
            baseName.endsWith(".json")
        if (!isSupportedExt) return null

        val stem = baseName.substringBeforeLast('.')
        return when {
            stem == "followers" || stem.startsWith("followers_") -> ExportKind.FOLLOWERS
            stem == "following" || stem.startsWith("following_") -> ExportKind.FOLLOWING
            stem == "pending_follow_requests" || stem.startsWith("pending_follow_requests_") ->
                ExportKind.PENDING_FOLLOW_REQUESTS
            stem == "recent_follow_requests" || stem.startsWith("recent_follow_requests_") ->
                ExportKind.RECENT_FOLLOW_REQUESTS
            stem == "recently_unfollowed_profiles" ||
                stem.startsWith("recently_unfollowed_profiles_") ||
                stem == "recently_unfollowed" -> ExportKind.RECENTLY_UNFOLLOWED
            else -> null
        }
    }

    fun parseZip(inputStream: InputStream): InstagramZipImportResult {
        val followers = LinkedHashSet<String>()
        val following = LinkedHashSet<String>()
        val pendingRequests = LinkedHashSet<String>()
        val recentRequests = LinkedHashSet<String>()
        val recentlyUnfollowed = LinkedHashSet<String>()

        var hasFollowersFile = false
        var hasFollowingFile = false
        var matchedFiles = 0
        var scannedEntries = 0

        val peekable = PushbackInputStream(inputStream, HEADER_PEEK_BYTES)
        val header = ByteArray(HEADER_PEEK_BYTES)
        var readCount = 0
        while (readCount < HEADER_PEEK_BYTES) {
            val n = peekable.read(header, readCount, HEADER_PEEK_BYTES - readCount)
            if (n <= 0) break
            readCount += n
        }
        if (readCount <= 0) {
            throw InvalidZipFormatException(isHtml = false, message = "Selected file is empty")
        }
        if (!ExportDownloadHelper.hasZipMagic(header, readCount)) {
            val isHtml = ExportDownloadHelper.looksLikeHtml(header, readCount)
            throw InvalidZipFormatException(
                isHtml = isHtml,
                message = if (isHtml) {
                    "Selected file is an HTML web page, not a ZIP archive"
                } else {
                    "Selected file is not a valid ZIP archive"
                },
            )
        }
        peekable.unread(header, 0, readCount)

        ZipInputStream(peekable).use { zip ->
            while (scannedEntries < MAX_ENTRIES) {
                val entry = zip.nextEntry ?: break
                scannedEntries++
                val kind = classifyEntryName(entry.name)
                if (kind == null) {
                    zip.closeEntry()
                    continue
                }

                val content = readLimitedUtf8(zip)
                val baseName = entry.name.replace('\\', '/').substringAfterLast('/')
                val parsed = runCatching { FollowsLogic.parseExportFile(baseName, content) }
                    .getOrNull()
                zip.closeEntry()
                if (parsed == null) continue

                matchedFiles++
                when (kind) {
                    ExportKind.FOLLOWERS -> {
                        hasFollowersFile = true
                        followers.addAll(parsed)
                    }
                    ExportKind.FOLLOWING -> {
                        hasFollowingFile = true
                        following.addAll(parsed)
                    }
                    ExportKind.PENDING_FOLLOW_REQUESTS -> pendingRequests.addAll(parsed)
                    ExportKind.RECENT_FOLLOW_REQUESTS -> recentRequests.addAll(parsed)
                    ExportKind.RECENTLY_UNFOLLOWED -> recentlyUnfollowed.addAll(parsed)
                }
            }
        }

        if (matchedFiles == 0) {
            throw IllegalArgumentException("No supported Instagram export files found inside ZIP")
        }

        return InstagramZipImportResult(
            followers = followers.toList(),
            following = following.toList(),
            pendingFollowRequests = pendingRequests.toList(),
            recentFollowRequests = recentRequests.toList(),
            recentlyUnfollowed = recentlyUnfollowed.toList(),
            hasFollowersFile = hasFollowersFile,
            hasFollowingFile = hasFollowingFile,
            matchedFileCount = matchedFiles,
        )
    }

    private fun readLimitedUtf8(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_ENTRY_BYTES) {
                throw IllegalArgumentException("ZIP entry exceeds size limit")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }
}

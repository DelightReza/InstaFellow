package com.insta.fellow.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class InstagramZipImporterTest {

    @Test
    fun classifyEntryName_matchesInstagramExportPathsWithoutFolderCollisions() {
        assertEquals(
            InstagramZipImporter.ExportKind.FOLLOWERS,
            InstagramZipImporter.classifyEntryName("connections/followers_and_following/followers_1.html"),
        )
        assertEquals(
            InstagramZipImporter.ExportKind.FOLLOWING,
            InstagramZipImporter.classifyEntryName("connections/followers_and_following/following.html"),
        )
        assertEquals(
            InstagramZipImporter.ExportKind.PENDING_FOLLOW_REQUESTS,
            InstagramZipImporter.classifyEntryName("connections/followers_and_following/pending_follow_requests.html"),
        )
        assertEquals(
            InstagramZipImporter.ExportKind.RECENT_FOLLOW_REQUESTS,
            InstagramZipImporter.classifyEntryName("connections/followers_and_following/recent_follow_requests.html"),
        )
        assertEquals(
            InstagramZipImporter.ExportKind.RECENTLY_UNFOLLOWED,
            InstagramZipImporter.classifyEntryName("connections/followers_and_following/recently_unfollowed_profiles.html"),
        )
        assertEquals(null, InstagramZipImporter.classifyEntryName("start_here.html"))
        assertEquals(null, InstagramZipImporter.classifyEntryName("files/Instagram-Logo.png"))
        assertEquals(null, InstagramZipImporter.classifyEntryName("__MACOSX/connections/followers_and_following/._following.html"))
    }

    @Test
    fun parseZip_extractsAllFiveHtmlLists() {
        val bytes = buildZip(
            mapOf(
                "start_here.html" to "<html><body>index</body></html>",
                "connections/followers_and_following/followers_1.html" to
                    """<html><a href="https://www.instagram.com/alice">alice</a></html>""",
                "connections/followers_and_following/following.html" to
                    """<html><a href="https://www.instagram.com/_u/alice">alice</a><a href="https://www.instagram.com/_u/bob">bob</a></html>""",
                "connections/followers_and_following/pending_follow_requests.html" to
                    """<html><a href="https://www.instagram.com/private_one">private_one</a></html>""",
                "connections/followers_and_following/recent_follow_requests.html" to
                    """<html><a href="https://www.instagram.com/recent_one">recent_one</a></html>""",
                "connections/followers_and_following/recently_unfollowed_profiles.html" to
                    """<html><a href="https://www.instagram.com/old_one">old_one</a></html>""",
            ),
        )

        val result = InstagramZipImporter.parseZip(ByteArrayInputStream(bytes))
        assertTrue(result.hasFollowersFile)
        assertTrue(result.hasFollowingFile)
        assertEquals(5, result.matchedFileCount)
        assertEquals(listOf("alice"), result.followers)
        assertEquals(listOf("alice", "bob"), result.following)
        assertEquals(listOf("private_one"), result.pendingFollowRequests)
        assertEquals(listOf("recent_one"), result.recentFollowRequests)
        assertEquals(listOf("old_one"), result.recentlyUnfollowed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseZip_throwsWhenNoSupportedFilesExist() {
        val bytes = buildZip(mapOf("start_here.html" to "<html></html>"))
        InstagramZipImporter.parseZip(ByteArrayInputStream(bytes))
    }

    @Test
    fun parseZip_throwsHtmlFormatErrorWhenGivenHtmlPage() {
        val html = "<!DOCTYPE html><html><body>Please log in</body></html>".toByteArray(StandardCharsets.UTF_8)
        var thrown: InvalidZipFormatException? = null
        try {
            InstagramZipImporter.parseZip(ByteArrayInputStream(html))
        } catch (err: InvalidZipFormatException) {
            thrown = err
        }
        assertTrue(thrown != null && thrown.isHtml)
    }

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}

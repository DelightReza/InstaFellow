package com.insta.fellow.unfollow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ExportDownloadHelperTest {

    @Test
    fun hasZipMagic_detectsValidZipHeadersAndRejectsHtml() {
        assertTrue(ExportDownloadHelper.hasZipMagic(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)))
        assertTrue(ExportDownloadHelper.hasZipMagic(byteArrayOf(0x50, 0x4B, 0x05, 0x06)))
        assertTrue(ExportDownloadHelper.hasZipMagic(byteArrayOf(0x50, 0x4B, 0x07, 0x08)))

        val html = "<!DOCTYPE html><html><body>Login</body></html>".toByteArray(StandardCharsets.UTF_8)
        assertFalse(ExportDownloadHelper.hasZipMagic(html))
        assertFalse(ExportDownloadHelper.hasZipMagic(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun looksLikeHtml_handlesBomAndWhitespace() {
        val doctype = "\n  <!DOCTYPE html><html>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(ExportDownloadHelper.looksLikeHtml(doctype))

        val bomHtml = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "<html><head></head></html>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(ExportDownloadHelper.looksLikeHtml(bomHtml))

        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        assertFalse(ExportDownloadHelper.looksLikeHtml(zipHeader))
    }

    @Test
    fun extractFileNameFromDisposition_supportsRfc5987AndQuotedNames() {
        assertEquals(
            "instagram-user-2026-12-25.zip",
            ExportDownloadHelper.extractFileNameFromDisposition(
                """attachment; filename="instagram-user-2026-12-25.zip"""",
            ),
        )
        assertEquals(
            "instagram export.zip",
            ExportDownloadHelper.extractFileNameFromDisposition(
                "attachment; filename*=UTF-8''instagram%20export.zip; filename=\"fallback.zip\"",
            ),
        )
        assertEquals(
            "data.zip",
            ExportDownloadHelper.extractFileNameFromDisposition("attachment; filename=data.zip"),
        )
        assertEquals(null, ExportDownloadHelper.extractFileNameFromDisposition("inline"))
    }

    @Test
    fun sanitizeDownloadFileName_stripsTraversalAndUnsafeChars() {
        assertEquals(
            "export_2026.zip",
            ExportDownloadHelper.sanitizeDownloadFileName("../../evil/export:2026.zip"),
        )
        assertEquals("instagram_export.zip", ExportDownloadHelper.sanitizeDownloadFileName(".."))
    }

    @Test
    fun isZipExpected_checksExtensionAndMime() {
        assertTrue(ExportDownloadHelper.isZipExpected("export.zip", "application/octet-stream", ""))
        assertTrue(ExportDownloadHelper.isZipExpected("download", "application/zip", ""))
        assertFalse(ExportDownloadHelper.isZipExpected("photo.jpg", "image/jpeg", "image/jpeg"))
    }

    @Test
    fun resolveRedirectUrl_handlesRelativeAndAbsoluteLocations() {
        assertEquals(
            "https://bigzipfiles.instagram.com/export/file.zip",
            ExportDownloadHelper.resolveRedirectUrl(
                "https://accountscenter.instagram.com/dyi/",
                "https://bigzipfiles.instagram.com/export/file.zip",
            ),
        )
        assertEquals(
            "https://accountscenter.instagram.com/dyi/download?token=abc",
            ExportDownloadHelper.resolveRedirectUrl(
                "https://accountscenter.instagram.com/dyi/",
                "download?token=abc",
            ),
        )
    }
}

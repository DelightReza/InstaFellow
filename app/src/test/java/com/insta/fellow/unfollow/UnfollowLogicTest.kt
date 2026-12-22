package com.insta.fellow.unfollow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnfollowLogicTest {

    @Test
    fun isAllowedUrl_allowsInstagramAndMetaHttpsHosts() {
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://www.instagram.com/"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://instagram.com/accounts/login/"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://accountscenter.instagram.com/"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://www.facebook.com/login"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://static.cdninstagram.com/rsrc.php"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://auth.meta.com/"))
        assertTrue(InstagramAuthHelper.isAllowedUrl(UnfollowConfig.INSTAGRAM_EXPORT_URL))
    }

    @Test
    fun isAllowedUrl_blocksInsecureAndExternalUrls() {
        assertFalse(InstagramAuthHelper.isAllowedUrl("http://www.instagram.com/"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("javascript:alert(1)"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("data:text/html,<h1>hi</h1>"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("file:///etc/passwd"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("https://evil.com/"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("https://instagram.com.evil.com/"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("https://notinstagram.com/"))
        assertFalse(InstagramAuthHelper.isAllowedUrl(""))
    }

    @Test
    fun hasActiveSessionCookie_detectsValidSessionIdOnly() {
        assertTrue(InstagramAuthHelper.hasActiveSessionCookie("csrftoken=abc; sessionid=12345%3Axyz; ds_user_id=99"))
        assertFalse(InstagramAuthHelper.hasActiveSessionCookie("csrftoken=abc; ds_user_id=99"))
        assertFalse(InstagramAuthHelper.hasActiveSessionCookie("sessionid="))
        assertFalse(InstagramAuthHelper.hasActiveSessionCookie("sessionid=deleted"))
        assertFalse(InstagramAuthHelper.hasActiveSessionCookie("sessionid=\"\""))
        assertFalse(InstagramAuthHelper.hasActiveSessionCookie(""))
    }

    @Test
    fun formatDisplayUrl_stripsWwwAndQuery() {
        assertEquals("instagram.com", InstagramAuthHelper.formatDisplayUrl("https://www.instagram.com/"))
        assertEquals(
            "instagram.com/accounts/login",
            InstagramAuthHelper.formatDisplayUrl("https://www.instagram.com/accounts/login/?next=%2F"),
        )
    }

    @Test
    fun isCheckpointOrChallengeUrl_detectsVerificationPaths() {
        assertTrue(InstagramAuthHelper.isCheckpointOrChallengeUrl("https://www.instagram.com/challenge/1234/"))
        assertTrue(InstagramAuthHelper.isCheckpointOrChallengeUrl("https://www.instagram.com/accounts/suspended/"))
        assertFalse(InstagramAuthHelper.isCheckpointOrChallengeUrl("https://www.instagram.com/keshi/"))
    }

    @Test
    fun domScripts_properlyEscapeSpecialCharacters() {
        val tricky = "user\"';alert(1)//\\"
        val script = InstagramDomScripts.findSearchMatchJs(tricky)
        assertTrue(script.contains("\\\"';alert(1)//\\\\"))
        assertFalse(script.contains("var target = user\"'"))
    }

    @Test
    fun confirmUnfollowScript_handlesTopmostDialogAndPrivateProfiles() {
        val script = InstagramDomScripts.clickConfirmUnfollowJs()
        assertTrue(script.contains("div[role=\"dialog\"], div[role=\"alertdialog\"]"))
        assertTrue(script.contains("d = dialogs.length - 1"))
        assertTrue(script.contains("t === 'unfollow'"))
        assertTrue(script.contains("t === 'cancel request'"))
        assertFalse(script.contains("t === 'cancel'"))
    }

    @Test
    fun buildChromeUserAgent_stripsWebViewMarkerPreservingVersion() {
        val wvUa = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/128.0.6613.88 Mobile Safari/537.36"
        val chromeUa = InstagramAuthHelper.buildChromeUserAgent(wvUa)
        assertFalse(chromeUa.contains("; wv"))
        assertFalse(chromeUa.contains("Version/4.0"))
        assertTrue(chromeUa.contains("Chrome/128.0.6613.88"))
    }

    @Test
    fun isAllowedUrl_allowsAuthRedirectsAndAboutBlank() {
        assertTrue(InstagramAuthHelper.isAllowedUrl("about:blank"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://www.fbsbx.com/ajax/bootloader"))
        assertTrue(InstagramAuthHelper.isAllowedUrl("https://www.threads.net/"))
        assertFalse(InstagramAuthHelper.isAllowedUrl("http://www.fbsbx.com/"))
    }

    @Test
    fun debugLogger_redactsSensitiveValues() {
        val raw = "cookie: sessionid=abc123; csrftoken=xyz987; password=secretpass"
        val clean = com.insta.fellow.debug.DebugLogger.sanitize(raw)
        assertFalse(clean.contains("abc123"))
        assertFalse(clean.contains("xyz987"))
        assertFalse(clean.contains("secretpass"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun buildProfileUrl_validatesUsernameAndRejectsUnsafeInputs() {
        assertEquals("https://www.instagram.com/john.doe_1/", InstagramAuthHelper.buildProfileUrl("john.doe_1"))
        assertEquals("https://www.instagram.com/john.doe_1/", InstagramAuthHelper.buildProfileUrl("@john.doe_1"))
        assertEquals(null, InstagramAuthHelper.buildProfileUrl("../accounts/logout"))
        assertEquals(null, InstagramAuthHelper.buildProfileUrl("bad user"))
        assertEquals(null, InstagramAuthHelper.buildProfileUrl("javascript:alert(1)"))
        assertEquals(null, InstagramAuthHelper.buildProfileUrl(""))
    }

    @Test
    fun buildFollowingUrl_validatesUsernameAndRejectsUnsafeInputs() {
        assertEquals(
            "https://www.instagram.com/john.doe_1/following/",
            InstagramAuthHelper.buildFollowingUrl("john.doe_1"),
        )
        assertEquals(
            "https://www.instagram.com/john.doe_1/following/",
            InstagramAuthHelper.buildFollowingUrl("@john.doe_1"),
        )
        assertEquals(null, InstagramAuthHelper.buildFollowingUrl("../accounts/logout"))
        assertEquals(null, InstagramAuthHelper.buildFollowingUrl("bad user"))
        assertEquals(null, InstagramAuthHelper.buildFollowingUrl("javascript:alert(1)"))
        assertEquals(null, InstagramAuthHelper.buildFollowingUrl(""))
    }

    @Test
    fun inspectProfileActionJs_detectsUnavailableAndFollowStates() {
        val script = InstagramDomScripts.inspectProfileActionJs()
        assertTrue(script.contains("sorry, this page isn't available"))
        assertTrue(script.contains("page may have been removed"))
        assertTrue(script.contains("profile isn't available"))
        assertTrue(script.contains("user not found"))
        assertTrue(script.contains("NOT_FOLLOWING"))
        assertTrue(script.contains("FOLLOWING"))
    }

    @Test
    fun debugLogger_filtersHarmlessBrowserNoiseOnly() {
        val logger = com.insta.fellow.debug.DebugLogger
        assertTrue(logger.isHarmlessBrowserNoise("Error with Permissions-Policy header: Unrecognized feature: 'usb'."))
        assertTrue(logger.isHarmlessBrowserNoise("Permissions policy violation: unload is not allowed in this document."))
        assertTrue(logger.isHarmlessBrowserNoise("Origin trial controlled feature not enabled: 'foo'."))
        assertFalse(logger.isHarmlessBrowserNoise("TypeError: Cannot read properties of undefined"))
        assertFalse(logger.isHarmlessBrowserNoise("Failed to load resource: status 403"))
    }

    @Test
    fun cooldownRangeSec_clampsAndAppliesPlusMinusTwo() {
        assertEquals(1..5, UnfollowConfig.cooldownRangeSec(3))
        assertEquals(2..6, UnfollowConfig.cooldownRangeSec(4))
        assertEquals(6..10, UnfollowConfig.cooldownRangeSec(8))
        assertEquals(23..27, UnfollowConfig.cooldownRangeSec(25))
        assertEquals(1..5, UnfollowConfig.cooldownRangeSec(0))
        assertEquals(23..27, UnfollowConfig.cooldownRangeSec(99))
    }

    @Test
    fun queueController_updatesAndClearsSnapshot() {
        UnfollowQueueController.updateSnapshot(
            QueueNotificationSnapshot(
                active = true,
                isRunning = true,
                currentUsername = "sample_user",
                unfollowedCount = 3,
                maxPerSession = 25,
                remainingCount = 12,
                cooldownSecondsLeft = 5,
                cooldownTotalSeconds = 8,
            ),
        )
        val snap = UnfollowQueueController.snapshot.value
        assertTrue(snap.active)
        assertTrue(snap.isRunning)
        assertEquals("sample_user", snap.currentUsername)
        assertEquals(3, snap.unfollowedCount)

        UnfollowQueueController.clear()
        val cleared = UnfollowQueueController.snapshot.value
        assertFalse(cleared.active)
        assertFalse(cleared.isRunning)
        assertEquals(null, cleared.currentUsername)
    }

    @Test
    fun detectPageStatusJs_scopesToOwnUsernameAndEditProfile() {
        val script = InstagramDomScripts.detectPageStatusJs("MyHandle")
        assertTrue(script.contains("\"myhandle\""))
        assertTrue(script.contains("onOtherUserPath"))
        assertTrue(script.contains("edit profile"))
        assertTrue(script.contains("onOtherUser"))
        val detectOwn = InstagramDomScripts.detectOwnUsernameJs()
        assertTrue(detectOwn.contains("accounts/edit"))
    }

    @Test
    fun sessionLimitHelpers_supportUnlimitedAndFiniteRange() {
        assertEquals(25, UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION)
        assertTrue(UnfollowConfig.isUnlimitedSession(0))
        assertFalse(UnfollowConfig.isUnlimitedSession(25))
        assertEquals(0, UnfollowConfig.normalizeSessionLimit(0))
        assertEquals(5, UnfollowConfig.normalizeSessionLimit(-3))
        assertEquals(5, UnfollowConfig.normalizeSessionLimit(1))
        assertEquals(25, UnfollowConfig.normalizeSessionLimit(25))
        assertEquals(999, UnfollowConfig.normalizeSessionLimit(999))
        assertEquals(UnfollowConfig.SESSION_LIMIT_MAX_CUSTOM, UnfollowConfig.normalizeSessionLimit(50_000))
        assertEquals("∞", UnfollowConfig.formatSessionLimit(0))
        assertEquals("25", UnfollowConfig.formatSessionLimit(25))
        assertEquals("999", UnfollowConfig.formatSessionLimit(999))
    }

    @Test
    fun openFollowingListJs_supportsTabletDesktopLayoutsAndDialogLookup() {
        val openScript = InstagramDomScripts.openFollowingListJs("DestinationToSun")
        assertTrue(openScript.contains("\"destinationtosun\""))
        assertTrue(openScript.contains("header a[href*=\"/following\"]"))
        assertTrue(openScript.contains("div[role=\"link\"]"))
        assertTrue(openScript.contains("closest('nav')"))
        assertTrue(openScript.contains("raw.indexOf('followers') !== -1"))

        val statusScript = InstagramDomScripts.detectPageStatusJs("DestinationToSun")
        assertTrue(statusScript.contains("function findFollowingDialog()"))
        assertTrue(statusScript.contains("followingDialogOpen"))
        assertTrue(statusScript.contains("dialogs.length - 1"))
    }
}

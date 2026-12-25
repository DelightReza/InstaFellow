package com.insta.fellow.unfollow

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import java.net.URI

/**
 * Passively checks Instagram login cookie state, builds a device-matched Chrome User-Agent,
 * validates allowed HTTPS navigation hosts, and handles full session sign-out.
 */
object InstagramAuthHelper {

    private val COOKIE_URLS = listOf(
        "https://www.instagram.com/",
        "https://instagram.com/",
        "https://i.instagram.com/",
    )

    private val ALLOWED_EXACT_OR_SUFFIX_HOSTS = listOf(
        "instagram.com",
        "cdninstagram.com",
        "facebook.com",
        "fbcdn.net",
        "fbsbx.com",
        "meta.com",
        "threads.net",
        "threads.com",
    )

    private val CHECKPOINT_PATH_FRAGMENTS = listOf(
        "/challenge/",
        "/checkpoint/",
        "/accounts/suspended",
        "/accounts/disabled",
        "/consent/",
    )

    /**
     * Derives a mobile Chrome User-Agent directly from the device's real WebView UA by
     * stripping the `; wv` marker and `Version/X.X` token. Keeping the real Chromium
     * version aligned with Sec-CH-UA headers prevents Instagram from rejecting login cookies.
     */
    fun getDeviceChromeUserAgent(context: Context): String {
        val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        val chromeUa = buildChromeUserAgent(defaultUa.orEmpty())
        DebugLogger.setActiveUserAgent(chromeUa)
        return chromeUa
    }

    internal fun buildChromeUserAgent(defaultUa: String): String {
        if (defaultUa.isBlank()) {
            return "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
        return defaultUa
            .replace("; wv)", ")")
            .replace("; wv;", ";")
            .replace(Regex("""Version/\d+(\.\d+)*\s*"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    /**
     * Checks whether the profile cookie store currently contains a non-empty Instagram
     * `sessionid` cookie across primary Instagram subdomains without exposing its value.
     */
    fun isLoggedIn(cookieManager: CookieManager = CookieManager.getInstance()): Boolean {
        return runCatching {
            COOKIE_URLS.any { url ->
                hasActiveSessionCookie(cookieManager.getCookie(url).orEmpty())
            }
        }.getOrDefault(false)
    }

    /**
     * Returns only cookie key names (never values) for safe diagnostic inspection.
     */
    fun getCookieKeyNames(cookieManager: CookieManager = CookieManager.getInstance()): List<String> {
        return runCatching {
            val keys = linkedSetOf<String>()
            COOKIE_URLS.forEach { url ->
                val header = cookieManager.getCookie(url).orEmpty()
                header.split(";").forEach { part ->
                    val name = part.substringBefore("=", "").trim()
                    if (name.isNotEmpty()) keys.add(name)
                }
            }
            keys.toList().sorted()
        }.getOrDefault(emptyList())
    }

    internal fun hasActiveSessionCookie(cookieHeader: String): Boolean {
        if (cookieHeader.isBlank()) return false
        return cookieHeader.split(";").any { part ->
            val trimmed = part.trim()
            if (!trimmed.startsWith("sessionid=")) return@any false
            val value = trimmed.removePrefix("sessionid=").trim()
            value.isNotEmpty() && !value.equals("deleted", ignoreCase = true) && value != "\"\""
        }
    }

    /**
     * Restricts WebView navigation to HTTPS on approved Instagram and Meta auth domains
     * (plus `about:blank` for internal browser frames). Blocks insecure HTTP, `javascript:`,
     * `data:`, `file:`, and unrelated external hosts.
     */
    fun isAllowedUrl(urlString: String): Boolean {
        val trimmed = urlString.trim()
        if (trimmed.equals("about:blank", ignoreCase = true)) return true
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return ALLOWED_EXACT_OR_SUFFIX_HOSTS.any { allowed ->
            host == allowed || host.endsWith(".$allowed")
        }
    }

    fun isCheckpointOrChallengeUrl(urlString: String): Boolean {
        val lower = urlString.lowercase()
        return CHECKPOINT_PATH_FRAGMENTS.any { it in lower }
    }

    fun buildProfileUrl(username: String): String? {
        val clean = username.trim().removePrefix("@")
        if (!com.insta.fellow.logic.FollowsLogic.isValidUsername(clean)) return null
        val url = "https://www.instagram.com/$clean/"
        return url.takeIf { isAllowedUrl(it) }
    }

    fun buildFollowingUrl(username: String): String? {
        val clean = username.trim().removePrefix("@")
        if (!com.insta.fellow.logic.FollowsLogic.isValidUsername(clean)) return null
        val url = "https://www.instagram.com/$clean/following/"
        return url.takeIf { isAllowedUrl(it) }
    }

    fun formatDisplayUrl(urlString: String): String {
        val uri = runCatching { URI(urlString) }.getOrNull() ?: return "instagram.com"
        val host = uri.host?.removePrefix("www.") ?: "instagram.com"
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return if (path.isEmpty()) host else "$host$path"
    }

    /**
     * Clears Instagram cookies, WebStorage, and WebView cache/history for the given profile
     * (without wiping other isolated WebView profiles).
     */
    fun clearSession(
        webView: WebView?,
        cookieManager: CookieManager = CookieManager.getInstance(),
        webStorage: WebStorage = WebStorage.getInstance(),
        onComplete: () -> Unit = {},
    ) {
        DebugLogger.log(DebugTag.AUTH, "Clearing session cookies and WebView storage")
        runCatching {
            cookieManager.removeAllCookies {
                cookieManager.flush()
                runCatching { webStorage.deleteAllData() }
                webView?.apply {
                    clearCache(true)
                    clearHistory()
                    clearFormData()
                }
                DebugLogger.log(DebugTag.AUTH, "Session cleared")
                onComplete()
            }
        }.onFailure { err ->
            DebugLogger.log(DebugTag.ERROR, "Failed to clear session: ${err.message}")
            onComplete()
        }
    }
}

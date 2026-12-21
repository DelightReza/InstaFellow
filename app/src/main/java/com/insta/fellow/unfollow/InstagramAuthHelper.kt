package com.insta.fellow.unfollow

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import java.net.URI

/**
 * Passively checks Instagram login cookie state, validates allowed HTTPS navigation
 * hosts, and handles full session sign-out inside the embedded WebView.
 */
object InstagramAuthHelper {

    const val CHROME_MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"

    private val ALLOWED_EXACT_OR_SUFFIX_HOSTS = listOf(
        "instagram.com",
        "cdninstagram.com",
        "facebook.com",
        "fbcdn.net",
        "meta.com",
    )

    private val CHECKPOINT_PATH_FRAGMENTS = listOf(
        "/challenge/",
        "/checkpoint/",
        "/accounts/suspended",
        "/accounts/disabled",
        "/consent/",
    )

    /**
     * Checks whether the WebView cookie store currently contains a non-empty Instagram
     * `sessionid` cookie without reading, storing, or transmitting its value.
     */
    fun isLoggedIn(): Boolean {
        return runCatching {
            val cookieHeader = CookieManager.getInstance()
                .getCookie(UnfollowConfig.INSTAGRAM_HOME_URL)
                .orEmpty()
            hasActiveSessionCookie(cookieHeader)
        }.getOrDefault(false)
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
     * Restricts WebView navigation to HTTPS on approved Instagram and Meta auth domains.
     * Blocks insecure HTTP, `javascript:`, `data:`, `file:`, and unrelated external hosts.
     */
    fun isAllowedUrl(urlString: String): Boolean {
        val uri = runCatching { URI(urlString.trim()) }.getOrNull() ?: return false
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

    fun formatDisplayUrl(urlString: String): String {
        val uri = runCatching { URI(urlString) }.getOrNull() ?: return "instagram.com"
        val host = uri.host?.removePrefix("www.") ?: "instagram.com"
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return if (path.isEmpty()) host else "$host$path"
    }

    /**
     * Clears Instagram cookies, WebStorage, and WebView cache/history for a clean logout.
     */
    fun clearSession(webView: WebView?, onComplete: () -> Unit = {}) {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies {
                cookieManager.flush()
                runCatching { WebStorage.getInstance().deleteAllData() }
                webView?.apply {
                    clearCache(true)
                    clearHistory()
                    clearFormData()
                }
                onComplete()
            }
        }.onFailure {
            onComplete()
        }
    }
}

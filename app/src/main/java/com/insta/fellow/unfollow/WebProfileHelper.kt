package com.insta.fellow.unfollow

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.insta.fellow.data.AccountProfile
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag

/**
 * Wraps AndroidX WebKit MULTI_PROFILE (`ProfileStore` + `WebViewCompat.setProfile`)
 * with safe fallbacks to the default shared `CookieManager` on older WebViews.
 */
object WebProfileHelper {

    fun isMultiProfileSupported(): Boolean {
        return runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)
    }

    private fun isIsolatedProfileName(webProfileName: String): Boolean {
        return webProfileName.isNotBlank() &&
            webProfileName != AccountProfile.DEFAULT_WEB_PROFILE_NAME &&
            webProfileName != Profile.DEFAULT_PROFILE_NAME
    }

    /**
     * Binds [webView] to an isolated [Profile] before any navigation or cookie access occurs.
     * Falls back silently to the default WebView profile when MULTI_PROFILE is unavailable.
     */
    fun applyProfileToWebView(webView: WebView, webProfileName: String): Boolean {
        if (!isIsolatedProfileName(webProfileName) || !isMultiProfileSupported()) {
            return false
        }
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(webProfileName)
            WebViewCompat.setProfile(webView, webProfileName)
            DebugLogger.log(DebugTag.AUTH, "Bound WebView to isolated profile: $webProfileName")
            true
        }.onFailure { err ->
            DebugLogger.log(DebugTag.ERROR, "Failed to bind WebView profile $webProfileName: ${err.message}")
        }.getOrDefault(false)
    }

    /**
     * Returns the isolated [CookieManager] for [webProfileName] when MULTI_PROFILE is supported,
     * otherwise falls back to the process-default [CookieManager.getInstance].
     */
    fun getCookieManager(webProfileName: String): CookieManager {
        if (!isIsolatedProfileName(webProfileName) || !isMultiProfileSupported()) {
            return CookieManager.getInstance()
        }
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(webProfileName).cookieManager
        }.getOrDefault(CookieManager.getInstance())
    }

    /**
     * Returns the isolated [WebStorage] for [webProfileName] when MULTI_PROFILE is supported,
     * otherwise falls back to the default [WebStorage.getInstance].
     */
    fun getWebStorage(webProfileName: String): WebStorage {
        if (!isIsolatedProfileName(webProfileName) || !isMultiProfileSupported()) {
            return WebStorage.getInstance()
        }
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(webProfileName).webStorage
        }.getOrDefault(WebStorage.getInstance())
    }

    /**
     * Deletes an isolated WebView profile from [ProfileStore]. Never touches the Default profile.
     * Should only be called when no live WebView is attached to [webProfileName].
     */
    fun deleteProfileData(webProfileName: String): Boolean {
        if (!isIsolatedProfileName(webProfileName) || !isMultiProfileSupported()) {
            return false
        }
        return runCatching {
            ProfileStore.getInstance().deleteProfile(webProfileName)
        }.onFailure { err ->
            DebugLogger.log(DebugTag.ERROR, "Could not delete WebView profile $webProfileName: ${err.message}")
        }.getOrDefault(false)
    }
}

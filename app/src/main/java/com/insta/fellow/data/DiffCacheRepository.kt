package com.insta.fellow.data

import android.content.Context
import androidx.core.content.edit
import com.insta.fellow.unfollow.UnfollowLogEntry
import com.insta.fellow.unfollow.UnfollowOutcome
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Local-only persistence mirroring the original web app's localStorage cache
 * (`igfollowers_cached_diff`), extended with a local unfollow/skip activity log.
 */
class DiffCacheRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadDiff(): List<String>? {
        val raw = prefs.getString(KEY_CACHED_DIFF, null) ?: return null
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element is JsonArray && element.all { it is JsonPrimitive && it.isString }) {
                element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun saveDiff(diff: List<String>) {
        val array = JsonArray(diff.map { JsonPrimitive(it) })
        prefs.edit { putString(KEY_CACHED_DIFF, Json.encodeToString(array)) }
    }

    fun clearDiff() {
        prefs.edit { remove(KEY_CACHED_DIFF) }
    }

    fun loadActivityLog(): List<UnfollowLogEntry> {
        val raw = prefs.getString(KEY_ACTIVITY_LOG, null) ?: return emptyList()
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element !is JsonArray) return emptyList()
            element.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val username = (obj["username"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val outcomeName = (obj["outcome"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val outcome = runCatching { UnfollowOutcome.valueOf(outcomeName) }.getOrNull()
                    ?: return@mapNotNull null
                val reason = (obj["reason"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val timestamp = (obj["timestampMs"] as? JsonPrimitive)?.longOrNull ?: 0L
                UnfollowLogEntry(username, outcome, reason, timestamp)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveActivityLog(entries: List<UnfollowLogEntry>) {
        val capped = entries.take(MAX_LOG_ENTRIES)
        val array = JsonArray(
            capped.map { entry ->
                buildJsonObject {
                    put("username", entry.username)
                    put("outcome", entry.outcome.name)
                    put("reason", entry.reason)
                    put("timestampMs", entry.timestampMs)
                }
            },
        )
        prefs.edit { putString(KEY_ACTIVITY_LOG, Json.encodeToString(array)) }
    }

    fun clearActivityLog() {
        prefs.edit { remove(KEY_ACTIVITY_LOG) }
    }

    fun loadDisabledAccounts(): List<String> {
        val raw = prefs.getString(KEY_DISABLED_ACCOUNTS, null) ?: return emptyList()
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element is JsonArray && element.all { it is JsonPrimitive && it.isString }) {
                element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .distinctBy { it.lowercase() }
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDisabledAccounts(usernames: List<String>) {
        val unique = usernames
            .map { it.trim().removePrefix("@") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        val array = JsonArray(unique.map { JsonPrimitive(it) })
        prefs.edit { putString(KEY_DISABLED_ACCOUNTS, Json.encodeToString(array)) }
    }

    fun clearDisabledAccounts() {
        prefs.edit { remove(KEY_DISABLED_ACCOUNTS) }
    }

    fun loadExceptionList(): List<String> {
        val raw = prefs.getString(KEY_EXCEPTION_LIST, null) ?: return emptyList()
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element is JsonArray && element.all { it is JsonPrimitive && it.isString }) {
                element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .distinctBy { it.lowercase() }
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveExceptionList(usernames: List<String>) {
        val unique = usernames
            .map { it.trim().removePrefix("@") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        val array = JsonArray(unique.map { JsonPrimitive(it) })
        prefs.edit { putString(KEY_EXCEPTION_LIST, Json.encodeToString(array)) }
    }

    fun clearExceptionList() {
        prefs.edit { remove(KEY_EXCEPTION_LIST) }
    }

    fun loadPendingFollowRequests(): List<String> = loadUsernameList(KEY_PENDING_REQUESTS)

    fun savePendingFollowRequests(usernames: List<String>) = saveUsernameList(KEY_PENDING_REQUESTS, usernames)

    fun clearPendingFollowRequests() {
        prefs.edit { remove(KEY_PENDING_REQUESTS) }
    }

    fun loadRecentFollowRequests(): List<String> = loadUsernameList(KEY_RECENT_REQUESTS)

    fun saveRecentFollowRequests(usernames: List<String>) = saveUsernameList(KEY_RECENT_REQUESTS, usernames)

    fun clearRecentFollowRequests() {
        prefs.edit { remove(KEY_RECENT_REQUESTS) }
    }

    fun loadRecentlyUnfollowed(): List<String> = loadUsernameList(KEY_RECENTLY_UNFOLLOWED)

    fun saveRecentlyUnfollowed(usernames: List<String>) = saveUsernameList(KEY_RECENTLY_UNFOLLOWED, usernames)

    fun clearRecentlyUnfollowed() {
        prefs.edit { remove(KEY_RECENTLY_UNFOLLOWED) }
    }

    private fun loadUsernameList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val element = Json.parseToJsonElement(raw)
            if (element is JsonArray && element.all { it is JsonPrimitive && it.isString }) {
                element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .distinctBy { it.lowercase() }
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveUsernameList(key: String, usernames: List<String>) {
        val unique = usernames
            .map { it.trim().removePrefix("@") }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        val array = JsonArray(unique.map { JsonPrimitive(it) })
        prefs.edit { putString(key, Json.encodeToString(array)) }
    }

    fun loadCooldownBaseSec(): Int {
        val stored = prefs.getInt(
            KEY_COOLDOWN_BASE_SEC,
            com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_DEFAULT_BASE_SEC,
        )
        return stored.coerceIn(
            com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_BASE_MIN_SEC,
            com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_BASE_MAX_SEC,
        )
    }

    fun saveCooldownBaseSec(seconds: Int) {
        val clamped = seconds.coerceIn(
            com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_BASE_MIN_SEC,
            com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_BASE_MAX_SEC,
        )
        prefs.edit { putInt(KEY_COOLDOWN_BASE_SEC, clamped) }
    }

    fun loadMaxPerSession(): Int {
        val stored = prefs.getInt(
            KEY_MAX_PER_SESSION,
            com.insta.fellow.unfollow.UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
        )
        return com.insta.fellow.unfollow.UnfollowConfig.normalizeSessionLimit(stored)
    }

    fun saveMaxPerSession(limit: Int) {
        val normalized = com.insta.fellow.unfollow.UnfollowConfig.normalizeSessionLimit(limit)
        prefs.edit { putInt(KEY_MAX_PER_SESSION, normalized) }
    }

    fun exportBackup(): AppBackupData {
        return AppBackupData(
            version = AppBackupCodec.CURRENT_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            nonFollowers = loadDiff().orEmpty(),
            exceptionList = loadExceptionList(),
            disabledAccounts = loadDisabledAccounts(),
            pendingFollowRequests = loadPendingFollowRequests(),
            recentFollowRequests = loadRecentFollowRequests(),
            recentlyUnfollowed = loadRecentlyUnfollowed(),
            activityLog = loadActivityLog(),
            cooldownBaseSeconds = loadCooldownBaseSec(),
            maxPerSession = loadMaxPerSession(),
        )
    }

    fun applyBackup(incoming: AppBackupData, replace: Boolean) {
        val target = if (replace) {
            incoming
        } else {
            AppBackupCodec.merge(existing = exportBackup(), incoming = incoming)
        }
        if (target.nonFollowers.isEmpty() && replace) {
            clearDiff()
        } else {
            saveDiff(target.nonFollowers)
        }
        saveExceptionList(target.exceptionList)
        saveDisabledAccounts(target.disabledAccounts)
        savePendingFollowRequests(target.pendingFollowRequests)
        saveRecentFollowRequests(target.recentFollowRequests)
        saveRecentlyUnfollowed(target.recentlyUnfollowed)
        saveActivityLog(target.activityLog)
        saveCooldownBaseSec(target.cooldownBaseSeconds)
        saveMaxPerSession(target.maxPerSession)
    }

    companion object {
        private const val PREFS_NAME = "igfollowers_prefs"
        private const val KEY_CACHED_DIFF = "igfollowers_cached_diff"
        private const val KEY_ACTIVITY_LOG = "igfollowers_activity_log"
        private const val KEY_DISABLED_ACCOUNTS = "igfollowers_disabled_accounts"
        private const val KEY_EXCEPTION_LIST = "igfollowers_exception_list"
        private const val KEY_PENDING_REQUESTS = "igfollowers_pending_requests"
        private const val KEY_RECENT_REQUESTS = "igfollowers_recent_requests"
        private const val KEY_RECENTLY_UNFOLLOWED = "igfollowers_recently_unfollowed"
        private const val KEY_COOLDOWN_BASE_SEC = "igfollowers_cooldown_base_sec"
        private const val KEY_MAX_PER_SESSION = "igfollowers_max_per_session"
        private const val MAX_LOG_ENTRIES = 250
    }
}

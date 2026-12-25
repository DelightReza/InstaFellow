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

    private fun activeKey(baseKey: String): String =
        AccountProfile.scopedKey(getActiveProfileId(), baseKey)

    fun loadProfiles(): List<AccountProfile> {
        val decoded = AccountProfile.decodeList(prefs.getString(KEY_PROFILES, null))
        if (decoded.isEmpty()) {
            val initial = listOf(AccountProfile.defaultProfile())
            saveProfiles(initial)
            return initial
        }
        return decoded
    }

    private fun saveProfiles(profiles: List<AccountProfile>) {
        prefs.edit { putString(KEY_PROFILES, AccountProfile.encodeList(profiles)) }
    }

    fun getActiveProfileId(): String {
        val stored = prefs.getString(KEY_ACTIVE_PROFILE_ID, null)
        return stored?.takeIf { it.isNotBlank() } ?: AccountProfile.DEFAULT_PROFILE_ID
    }

    fun getActiveProfile(): AccountProfile {
        val profiles = loadProfiles()
        val activeId = getActiveProfileId()
        return profiles.firstOrNull { it.id == activeId } ?: profiles.first().also { fallback ->
            prefs.edit { putString(KEY_ACTIVE_PROFILE_ID, fallback.id) }
        }
    }

    fun setActiveProfile(profileId: String): AccountProfile {
        val profiles = loadProfiles()
        val target = profiles.firstOrNull { it.id == profileId } ?: profiles.first()
        prefs.edit { putString(KEY_ACTIVE_PROFILE_ID, target.id) }
        return target
    }

    fun createProfile(displayName: String, handle: String = ""): AccountProfile {
        val profiles = loadProfiles()
        val cleanHandle = AccountProfile.normalizeHandle(handle)
        val cleanName = displayName.trim().ifEmpty {
            if (cleanHandle.isNotEmpty()) "@$cleanHandle" else "Account ${profiles.size + 1}"
        }
        val id = AccountProfile.generateProfileId()
        val profile = AccountProfile(
            id = id,
            displayName = cleanName,
            handle = cleanHandle,
            webProfileName = "${AccountProfile.WEB_PROFILE_PREFIX}$id",
            createdAtMs = System.currentTimeMillis(),
        )
        saveProfiles(profiles + profile)
        prefs.edit { putString(KEY_ACTIVE_PROFILE_ID, profile.id) }
        return profile
    }

    fun updateProfile(profileId: String, displayName: String, handle: String): AccountProfile? {
        val profiles = loadProfiles()
        val cleanHandle = AccountProfile.normalizeHandle(handle)
        var updated: AccountProfile? = null
        val next = profiles.map { profile ->
            if (profile.id == profileId) {
                val cleanName = displayName.trim().ifEmpty {
                    if (cleanHandle.isNotEmpty()) "@$cleanHandle" else profile.displayName
                }
                profile.copy(displayName = cleanName, handle = cleanHandle).also { updated = it }
            } else {
                profile
            }
        }
        if (updated != null) {
            saveProfiles(next)
        }
        return updated
    }

    /**
     * Saves an auto-detected Instagram handle ONLY when the profile does not already
     * have a handle set, so an explicit expected @username used for the mismatch guard
     * is never silently overwritten.
     */
    fun saveDetectedHandleIfUnset(profileId: String, handle: String): AccountProfile? {
        val cleanHandle = AccountProfile.normalizeHandle(handle)
        if (cleanHandle.isEmpty()) return null
        val profiles = loadProfiles()
        var updated: AccountProfile? = null
        val next = profiles.map { profile ->
            if (profile.id == profileId && profile.handle.isBlank()) {
                profile.copy(handle = cleanHandle).also { updated = it }
            } else {
                profile
            }
        }
        if (updated != null) {
            saveProfiles(next)
        }
        return updated
    }

    /**
     * Deletes a non-default profile and all of its scoped local data.
     * Never deletes the last remaining profile or the default profile.
     * Returns the deleted profile's `webProfileName` (if any) and the new active profile.
     */
    fun deleteProfile(profileId: String): Pair<AccountProfile?, AccountProfile> {
        val profiles = loadProfiles()
        if (profiles.size <= 1 || profileId == AccountProfile.DEFAULT_PROFILE_ID) {
            return null to getActiveProfile()
        }
        val toRemove = profiles.firstOrNull { it.id == profileId }
            ?: return null to getActiveProfile()
        val remaining = profiles.filterNot { it.id == profileId }
        saveProfiles(remaining)

        prefs.edit {
            ALL_SCOPED_BASE_KEYS.forEach { baseKey ->
                remove(AccountProfile.scopedKey(profileId, baseKey))
            }
            if (getActiveProfileId() == profileId) {
                putString(KEY_ACTIVE_PROFILE_ID, remaining.first().id)
            }
        }
        return toRemove to getActiveProfile()
    }

    fun loadDiff(): List<String>? {
        val raw = prefs.getString(activeKey(KEY_CACHED_DIFF), null) ?: return null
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
        prefs.edit { putString(activeKey(KEY_CACHED_DIFF), Json.encodeToString(array)) }
    }

    fun clearDiff() {
        prefs.edit { remove(activeKey(KEY_CACHED_DIFF)) }
    }

    fun loadActivityLog(): List<UnfollowLogEntry> {
        val raw = prefs.getString(activeKey(KEY_ACTIVITY_LOG), null) ?: return emptyList()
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
        prefs.edit { putString(activeKey(KEY_ACTIVITY_LOG), Json.encodeToString(array)) }
    }

    fun clearActivityLog() {
        prefs.edit { remove(activeKey(KEY_ACTIVITY_LOG)) }
    }

    fun loadDisabledAccounts(): List<String> = loadUsernameList(activeKey(KEY_DISABLED_ACCOUNTS))

    fun saveDisabledAccounts(usernames: List<String>) = saveUsernameList(activeKey(KEY_DISABLED_ACCOUNTS), usernames)

    fun clearDisabledAccounts() {
        prefs.edit { remove(activeKey(KEY_DISABLED_ACCOUNTS)) }
    }

    fun loadExceptionList(): List<String> = loadUsernameList(activeKey(KEY_EXCEPTION_LIST))

    fun saveExceptionList(usernames: List<String>) = saveUsernameList(activeKey(KEY_EXCEPTION_LIST), usernames)

    fun clearExceptionList() {
        prefs.edit { remove(activeKey(KEY_EXCEPTION_LIST)) }
    }

    fun loadPendingFollowRequests(): List<String> = loadUsernameList(activeKey(KEY_PENDING_REQUESTS))

    fun savePendingFollowRequests(usernames: List<String>) = saveUsernameList(activeKey(KEY_PENDING_REQUESTS), usernames)

    fun clearPendingFollowRequests() {
        prefs.edit { remove(activeKey(KEY_PENDING_REQUESTS)) }
    }

    fun loadRecentFollowRequests(): List<String> = loadUsernameList(activeKey(KEY_RECENT_REQUESTS))

    fun saveRecentFollowRequests(usernames: List<String>) = saveUsernameList(activeKey(KEY_RECENT_REQUESTS), usernames)

    fun clearRecentFollowRequests() {
        prefs.edit { remove(activeKey(KEY_RECENT_REQUESTS)) }
    }

    fun loadRecentlyUnfollowed(): List<String> = loadUsernameList(activeKey(KEY_RECENTLY_UNFOLLOWED))

    fun saveRecentlyUnfollowed(usernames: List<String>) = saveUsernameList(activeKey(KEY_RECENTLY_UNFOLLOWED), usernames)

    fun clearRecentlyUnfollowed() {
        prefs.edit { remove(activeKey(KEY_RECENTLY_UNFOLLOWED)) }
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
            activeKey(KEY_COOLDOWN_BASE_SEC),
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
        prefs.edit { putInt(activeKey(KEY_COOLDOWN_BASE_SEC), clamped) }
    }

    fun loadMaxPerSession(): Int {
        val stored = prefs.getInt(
            activeKey(KEY_MAX_PER_SESSION),
            com.insta.fellow.unfollow.UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
        )
        return com.insta.fellow.unfollow.UnfollowConfig.normalizeSessionLimit(stored)
    }

    fun saveMaxPerSession(limit: Int) {
        val normalized = com.insta.fellow.unfollow.UnfollowConfig.normalizeSessionLimit(limit)
        prefs.edit { putInt(activeKey(KEY_MAX_PER_SESSION), normalized) }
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
        private const val KEY_PROFILES = "instafellow_profiles"
        private const val KEY_ACTIVE_PROFILE_ID = "instafellow_active_profile_id"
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

        private val ALL_SCOPED_BASE_KEYS = listOf(
            KEY_CACHED_DIFF,
            KEY_ACTIVITY_LOG,
            KEY_DISABLED_ACCOUNTS,
            KEY_EXCEPTION_LIST,
            KEY_PENDING_REQUESTS,
            KEY_RECENT_REQUESTS,
            KEY_RECENTLY_UNFOLLOWED,
            KEY_COOLDOWN_BASE_SEC,
            KEY_MAX_PER_SESSION,
        )
    }
}

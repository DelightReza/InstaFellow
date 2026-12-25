package com.insta.fellow.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Represents a locally managed Instagram account profile.
 * Each profile owns isolated cached results, exceptions, deleted accounts, logs,
 * queue settings, and (when WebView MULTI_PROFILE is supported) its own WebView session.
 */
data class AccountProfile(
    val id: String,
    val displayName: String,
    val handle: String = "",
    val webProfileName: String = if (id == DEFAULT_PROFILE_ID) DEFAULT_WEB_PROFILE_NAME else "$WEB_PROFILE_PREFIX$id",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val isDefault: Boolean get() = id == DEFAULT_PROFILE_ID

    val hasCustomDisplayName: Boolean
        get() {
            val trimmed = displayName.trim()
            if (trimmed.isEmpty()) return false
            if (handle.isNotBlank() && trimmed.equals("@$handle", ignoreCase = true)) return false
            if (trimmed.equals(DEFAULT_DISPLAY_NAME, ignoreCase = true)) return false
            if (trimmed.equals("Main Account", ignoreCase = true)) return false
            if (trimmed.equals("Account", ignoreCase = true)) return false
            if (GENERIC_NAME_REGEX.matches(trimmed)) return false
            return true
        }

    val labelWithHandle: String
        get() = when {
            handle.isNotBlank() && !hasCustomDisplayName -> "@$handle"
            displayName.isNotBlank() -> displayName
            handle.isNotBlank() -> "@$handle"
            else -> DEFAULT_DISPLAY_NAME
        }

    companion object {
        const val DEFAULT_PROFILE_ID = "default"
        const val DEFAULT_DISPLAY_NAME = "Account 1"
        const val DEFAULT_WEB_PROFILE_NAME = "Default"
        const val WEB_PROFILE_PREFIX = "instafellow_"
        private val GENERIC_NAME_REGEX = Regex("^Account\\s+\\d+$", RegexOption.IGNORE_CASE)

        fun defaultProfile(): AccountProfile = AccountProfile(
            id = DEFAULT_PROFILE_ID,
            displayName = DEFAULT_DISPLAY_NAME,
            handle = "",
            webProfileName = DEFAULT_WEB_PROFILE_NAME,
            createdAtMs = 0L,
        )

        fun normalizeHandle(raw: String): String =
            raw.trim().removePrefix("@").lowercase()

        fun generateProfileId(): String =
            UUID.randomUUID().toString().replace("-", "").take(12)

        /**
         * Keeps the original unprefixed SharedPreferences keys for [DEFAULT_PROFILE_ID]
         * so upgrading users keep all existing lists, logs, and settings untouched.
         */
        fun scopedKey(profileId: String, baseKey: String): String =
            if (profileId == DEFAULT_PROFILE_ID) baseKey else "p_${profileId}_$baseKey"

        fun encodeList(profiles: List<AccountProfile>): String {
            val array = JsonArray(
                profiles.map { profile ->
                    buildJsonObject {
                        put("id", profile.id)
                        put("displayName", profile.displayName)
                        put("handle", profile.handle)
                        put("webProfileName", profile.webProfileName)
                        put("createdAtMs", profile.createdAtMs)
                    }
                },
            )
            return Json.encodeToString(array)
        }

        fun decodeList(raw: String?): List<AccountProfile> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val element = Json.parseToJsonElement(raw)
                if (element !is JsonArray) return emptyList()
                element.mapNotNull { item ->
                    val obj = item as? JsonObject ?: return@mapNotNull null
                    val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val rawDisplayName = (obj["displayName"] as? JsonPrimitive)?.contentOrNull?.trim()
                        .orEmpty()
                    val displayName = when {
                        rawDisplayName.isEmpty() -> if (id == DEFAULT_PROFILE_ID) DEFAULT_DISPLAY_NAME else "Account"
                        id == DEFAULT_PROFILE_ID && rawDisplayName == "Main Account" -> DEFAULT_DISPLAY_NAME
                        else -> rawDisplayName
                    }
                    val handle = normalizeHandle((obj["handle"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                    val webProfileName = (obj["webProfileName"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: if (id == DEFAULT_PROFILE_ID) DEFAULT_WEB_PROFILE_NAME else "$WEB_PROFILE_PREFIX$id"
                    val createdAtMs = (obj["createdAtMs"] as? JsonPrimitive)?.longOrNull ?: 0L
                    AccountProfile(
                        id = id,
                        displayName = displayName,
                        handle = handle,
                        webProfileName = webProfileName,
                        createdAtMs = createdAtMs,
                    )
                }.distinctBy { it.id }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

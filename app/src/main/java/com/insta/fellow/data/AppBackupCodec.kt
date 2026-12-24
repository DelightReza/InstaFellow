package com.insta.fellow.data

import com.insta.fellow.logic.FollowsLogic
import com.insta.fellow.unfollow.UnfollowConfig
import com.insta.fellow.unfollow.UnfollowLogEntry
import com.insta.fellow.unfollow.UnfollowOutcome
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class AppBackupData(
    val version: Int = AppBackupCodec.CURRENT_VERSION,
    val exportedAtMs: Long = 0L,
    val nonFollowers: List<String> = emptyList(),
    val exceptionList: List<String> = emptyList(),
    val disabledAccounts: List<String> = emptyList(),
    val pendingFollowRequests: List<String> = emptyList(),
    val recentFollowRequests: List<String> = emptyList(),
    val recentlyUnfollowed: List<String> = emptyList(),
    val activityLog: List<UnfollowLogEntry> = emptyList(),
    val cooldownBaseSeconds: Int = UnfollowConfig.COOLDOWN_DEFAULT_BASE_SEC,
    val maxPerSession: Int = UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
)

/**
 * Pure JSON encoder, validator, decoder, and merger for full local InstaFellow backups.
 * Includes non-followers, exceptions, deleted/unavailable accounts, activity log
 * (unfollowed, skipped, timed out, manual), and session tuning settings.
 */
object AppBackupCodec {

    const val CURRENT_VERSION = 1
    const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    const val MAX_LOG_ENTRIES = 250

    private val prettyJson = Json { prettyPrint = true }

    private val RECOGNIZED_KEYS = setOf(
        "nonFollowers",
        "exceptionList",
        "disabledAccounts",
        "pendingFollowRequests",
        "recentFollowRequests",
        "recentlyUnfollowed",
        "activityLog",
        "cooldownBaseSeconds",
        "maxPerSession",
    )

    fun encode(data: AppBackupData): String {
        val root = buildJsonObject {
            put("version", CURRENT_VERSION)
            put("exportedAtMs", if (data.exportedAtMs > 0L) data.exportedAtMs else System.currentTimeMillis())
            put("nonFollowers", JsonArray(cleanUsernames(data.nonFollowers).map { JsonPrimitive(it) }))
            put("exceptionList", JsonArray(cleanUsernames(data.exceptionList).map { JsonPrimitive(it) }))
            put("disabledAccounts", JsonArray(cleanUsernames(data.disabledAccounts).map { JsonPrimitive(it) }))
            put("pendingFollowRequests", JsonArray(cleanUsernames(data.pendingFollowRequests).map { JsonPrimitive(it) }))
            put("recentFollowRequests", JsonArray(cleanUsernames(data.recentFollowRequests).map { JsonPrimitive(it) }))
            put("recentlyUnfollowed", JsonArray(cleanUsernames(data.recentlyUnfollowed).map { JsonPrimitive(it) }))
            put(
                "activityLog",
                JsonArray(
                    data.activityLog.take(MAX_LOG_ENTRIES).map { entry ->
                        buildJsonObject {
                            put("username", entry.username.trim().removePrefix("@"))
                            put("outcome", entry.outcome.name)
                            put("reason", entry.reason)
                            put("timestampMs", entry.timestampMs)
                        }
                    },
                ),
            )
            put(
                "cooldownBaseSeconds",
                data.cooldownBaseSeconds.coerceIn(
                    UnfollowConfig.COOLDOWN_BASE_MIN_SEC,
                    UnfollowConfig.COOLDOWN_BASE_MAX_SEC,
                ),
            )
            put(
                "maxPerSession",
                UnfollowConfig.normalizeSessionLimit(data.maxPerSession),
            )
        }
        return prettyJson.encodeToString(root)
    }

    fun decode(rawJson: String): AppBackupData {
        if (rawJson.isBlank()) {
            throw IllegalArgumentException("Backup file is empty")
        }
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            throw IllegalArgumentException("Backup file is too large")
        }

        val element = Json.parseToJsonElement(rawJson)
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("Backup root must be a JSON object")

        if (obj.keys.none { it in RECOGNIZED_KEYS }) {
            throw IllegalArgumentException("Not a valid InstaFellow backup file")
        }

        val version = (obj["version"] as? JsonPrimitive)?.intOrNull ?: CURRENT_VERSION
        if (version < 1 || version > CURRENT_VERSION) {
            throw IllegalArgumentException("Unsupported backup version: $version")
        }

        val exportedAtMs = (obj["exportedAtMs"] as? JsonPrimitive)?.longOrNull ?: 0L
        val nonFollowers = readUsernameArray(obj["nonFollowers"])
        val exceptionList = readUsernameArray(obj["exceptionList"])
        val disabledAccounts = readUsernameArray(obj["disabledAccounts"])
        val pendingFollowRequests = readUsernameArray(obj["pendingFollowRequests"])
        val recentFollowRequests = readUsernameArray(obj["recentFollowRequests"])
        val recentlyUnfollowed = readUsernameArray(obj["recentlyUnfollowed"])
        val activityLog = readActivityLog(obj["activityLog"])

        val cooldown = ((obj["cooldownBaseSeconds"] as? JsonPrimitive)?.intOrNull
            ?: UnfollowConfig.COOLDOWN_DEFAULT_BASE_SEC)
            .coerceIn(UnfollowConfig.COOLDOWN_BASE_MIN_SEC, UnfollowConfig.COOLDOWN_BASE_MAX_SEC)

        val maxPerSession = UnfollowConfig.normalizeSessionLimit(
            (obj["maxPerSession"] as? JsonPrimitive)?.intOrNull
                ?: UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
        )

        return AppBackupData(
            version = version,
            exportedAtMs = exportedAtMs,
            nonFollowers = nonFollowers,
            exceptionList = exceptionList,
            disabledAccounts = disabledAccounts,
            pendingFollowRequests = pendingFollowRequests,
            recentFollowRequests = recentFollowRequests,
            recentlyUnfollowed = recentlyUnfollowed,
            activityLog = activityLog,
            cooldownBaseSeconds = cooldown,
            maxPerSession = maxPerSession,
        )
    }

    fun merge(existing: AppBackupData, incoming: AppBackupData): AppBackupData {
        val mergedExceptions = cleanUsernames(incoming.exceptionList + existing.exceptionList)
        val mergedDisabled = cleanUsernames(incoming.disabledAccounts + existing.disabledAccounts)
        val excludedLower = (mergedExceptions + mergedDisabled).mapTo(HashSet()) { it.lowercase() }
        val mergedNonFollowers = cleanUsernames(existing.nonFollowers + incoming.nonFollowers)
            .filterNot { it.lowercase() in excludedLower }
        val mergedPending = cleanUsernames(existing.pendingFollowRequests + incoming.pendingFollowRequests)
            .filterNot { it.lowercase() in mergedDisabled.mapTo(HashSet()) { d -> d.lowercase() } }
        val mergedRecent = cleanUsernames(incoming.recentFollowRequests + existing.recentFollowRequests)
        val mergedRecentlyUnfollowed = cleanUsernames(incoming.recentlyUnfollowed + existing.recentlyUnfollowed)

        val mergedLog = (incoming.activityLog + existing.activityLog)
            .distinctBy { "${it.username.lowercase()}|${it.outcome.name}|${it.timestampMs}" }
            .sortedByDescending { it.timestampMs }
            .take(MAX_LOG_ENTRIES)

        return AppBackupData(
            version = CURRENT_VERSION,
            exportedAtMs = maxOf(existing.exportedAtMs, incoming.exportedAtMs),
            nonFollowers = mergedNonFollowers,
            exceptionList = mergedExceptions,
            disabledAccounts = mergedDisabled,
            pendingFollowRequests = mergedPending,
            recentFollowRequests = mergedRecent,
            recentlyUnfollowed = mergedRecentlyUnfollowed,
            activityLog = mergedLog,
            cooldownBaseSeconds = incoming.cooldownBaseSeconds.coerceIn(
                UnfollowConfig.COOLDOWN_BASE_MIN_SEC,
                UnfollowConfig.COOLDOWN_BASE_MAX_SEC,
            ),
            maxPerSession = UnfollowConfig.normalizeSessionLimit(incoming.maxPerSession),
        )
    }

    private fun readUsernameArray(element: kotlinx.serialization.json.JsonElement?): List<String> {
        val array = element as? JsonArray ?: return emptyList()
        val raw = array.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }
        return cleanUsernames(raw)
    }

    private fun readActivityLog(element: kotlinx.serialization.json.JsonElement?): List<UnfollowLogEntry> {
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val username = (obj["username"] as? JsonPrimitive)?.contentOrNull
                ?.trim()?.removePrefix("@").orEmpty()
            if (!FollowsLogic.isValidUsername(username)) return@mapNotNull null
            val outcomeName = (obj["outcome"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val outcome = runCatching { UnfollowOutcome.valueOf(outcomeName) }.getOrNull()
                ?: return@mapNotNull null
            val reason = (obj["reason"] as? JsonPrimitive)?.contentOrNull.orEmpty().take(240)
            val timestampMs = (obj["timestampMs"] as? JsonPrimitive)?.longOrNull ?: 0L
            UnfollowLogEntry(
                username = username,
                outcome = outcome,
                reason = reason,
                timestampMs = timestampMs,
            )
        }.take(MAX_LOG_ENTRIES)
    }

    private fun cleanUsernames(list: List<String>): List<String> {
        return list.mapNotNull { raw ->
            val clean = raw.trim().removePrefix("@")
            clean.takeIf { FollowsLogic.isValidUsername(it) }
        }.distinctBy { it.lowercase() }
    }
}

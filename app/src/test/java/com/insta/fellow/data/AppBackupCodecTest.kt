package com.insta.fellow.data

import com.insta.fellow.unfollow.UnfollowConfig
import com.insta.fellow.unfollow.UnfollowLogEntry
import com.insta.fellow.unfollow.UnfollowOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBackupCodecTest {

    @Test
    fun encodeAndDecode_roundTripsAllListsAndSettings() {
        val original = AppBackupData(
            version = 1,
            exportedAtMs = 1_700_000_000_000L,
            nonFollowers = listOf("alpha_user", "beta.user"),
            exceptionList = listOf("best_friend"),
            disabledAccounts = listOf("deleted_acct"),
            activityLog = listOf(
                UnfollowLogEntry("alpha_user", UnfollowOutcome.UNFOLLOWED, "Done", 200L),
                UnfollowLogEntry("blocked_acct", UnfollowOutcome.SKIPPED_TIMEOUT, "Timed out", 100L),
                UnfollowLogEntry("manual_skip", UnfollowOutcome.SKIPPED_MANUAL, "Skipped", 50L),
            ),
            cooldownBaseSeconds = 12,
            maxPerSession = 35,
        )

        val json = AppBackupCodec.encode(original)
        val decoded = AppBackupCodec.decode(json)

        assertEquals(original.nonFollowers, decoded.nonFollowers)
        assertEquals(original.exceptionList, decoded.exceptionList)
        assertEquals(original.disabledAccounts, decoded.disabledAccounts)
        assertEquals(original.activityLog, decoded.activityLog)
        assertEquals(12, decoded.cooldownBaseSeconds)
        assertEquals(35, decoded.maxPerSession)
    }

    @Test
    fun decode_clampsOutOfRangeSettingsAndFiltersInvalidUsernames() {
        val raw = """
            {
              "version": 1,
              "nonFollowers": ["@Valid_User", "valid_user", "bad user!", "../evil"],
              "exceptionList": ["Friend.One", "@friend.one"],
              "cooldownBaseSeconds": 999,
              "maxPerSession": 1
            }
        """.trimIndent()

        val decoded = AppBackupCodec.decode(raw)
        assertEquals(listOf("Valid_User"), decoded.nonFollowers)
        assertEquals(listOf("Friend.One"), decoded.exceptionList)
        assertEquals(UnfollowConfig.COOLDOWN_BASE_MAX_SEC, decoded.cooldownBaseSeconds)
        assertEquals(UnfollowConfig.SESSION_LIMIT_MIN, decoded.maxPerSession)
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_rejectsUnrecognizedJsonObject() {
        AppBackupCodec.decode("""{"foo": "bar"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_rejectsFutureVersion() {
        AppBackupCodec.decode("""{"version": 99, "nonFollowers": ["alice"]}""")
    }

    @Test
    fun merge_combinesListsDeduplicatesAndRemovesExcludedFromQueue() {
        val existing = AppBackupData(
            nonFollowers = listOf("alice", "bob", "charlie"),
            exceptionList = listOf("friend_a"),
            disabledAccounts = listOf("dead_a"),
            activityLog = listOf(
                UnfollowLogEntry("old_u", UnfollowOutcome.UNFOLLOWED, "ok", 100L),
            ),
            cooldownBaseSeconds = 8,
            maxPerSession = 20,
        )
        val incoming = AppBackupData(
            nonFollowers = listOf("BOB", "dave"),
            exceptionList = listOf("charlie", "friend_a"),
            disabledAccounts = listOf("alice"),
            activityLog = listOf(
                UnfollowLogEntry("new_u", UnfollowOutcome.SKIPPED_MANUAL, "skip", 300L),
                UnfollowLogEntry("old_u", UnfollowOutcome.UNFOLLOWED, "ok", 100L),
            ),
            cooldownBaseSeconds = 14,
            maxPerSession = 40,
        )

        val merged = AppBackupCodec.merge(existing, incoming)
        assertEquals(listOf("bob", "dave"), merged.nonFollowers)
        assertFalse(merged.nonFollowers.contains("charlie"))
        assertFalse(merged.nonFollowers.contains("alice"))
        assertEquals(2, merged.activityLog.size)
        assertTrue(merged.activityLog.first().username == "new_u")
        assertEquals(14, merged.cooldownBaseSeconds)
        assertEquals(40, merged.maxPerSession)
    }

    @Test
    fun encodeDecodeAndMerge_preservesUnlimitedSessionLimit() {
        val original = AppBackupData(
            nonFollowers = listOf("alice"),
            cooldownBaseSeconds = 8,
            maxPerSession = UnfollowConfig.SESSION_LIMIT_UNLIMITED,
        )

        val json = AppBackupCodec.encode(original)
        val decoded = AppBackupCodec.decode(json)
        assertEquals(UnfollowConfig.SESSION_LIMIT_UNLIMITED, decoded.maxPerSession)
        assertTrue(UnfollowConfig.isUnlimitedSession(decoded.maxPerSession))

        val merged = AppBackupCodec.merge(
            existing = AppBackupData(nonFollowers = listOf("bob"), maxPerSession = 25),
            incoming = decoded,
        )
        assertEquals(UnfollowConfig.SESSION_LIMIT_UNLIMITED, merged.maxPerSession)

        val custom = AppBackupCodec.decode(AppBackupCodec.encode(AppBackupData(maxPerSession = 120)))
        assertEquals(120, custom.maxPerSession)
    }
}

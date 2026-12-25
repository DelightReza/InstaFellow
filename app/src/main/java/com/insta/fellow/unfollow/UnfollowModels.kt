package com.insta.fellow.unfollow

object UnfollowConfig {
    const val INSTAGRAM_HOME_URL = "https://www.instagram.com/"
    const val INSTAGRAM_LOGIN_URL = "https://www.instagram.com/accounts/login/"
    const val INSTAGRAM_EXPORT_URL = "https://www.instagram.com/download/request/"
    const val MAX_UNFOLLOWS_PER_SESSION = 25
    const val SESSION_LIMIT_MIN = 5
    const val SESSION_LIMIT_MAX = 50
    const val SESSION_LIMIT_MAX_CUSTOM = 10_000
    const val COOLDOWN_BASE_MIN_SEC = 3
    const val COOLDOWN_BASE_MAX_SEC = 25
    const val COOLDOWN_DEFAULT_BASE_SEC = 8
    const val COOLDOWN_JITTER_SEC = 2
    const val SHORT_PAUSE_MIN_MS = 2_200L
    const val SHORT_PAUSE_MAX_MS = 4_200L
    const val MICRO_DELAY_MIN_MS = 800L
    const val MICRO_DELAY_MAX_MS = 2_400L
    const val KEYSTROKE_MIN_MS = 65L
    const val KEYSTROKE_MAX_MS = 175L
    const val SEARCH_SETTLE_MIN_MS = 2_000L
    const val SEARCH_SETTLE_MAX_MS = 3_600L

    fun normalizeSessionLimit(limit: Int): Int =
        limit.coerceIn(SESSION_LIMIT_MIN, SESSION_LIMIT_MAX_CUSTOM)

    fun cooldownRangeSec(baseSeconds: Int): IntRange {
        val clamped = baseSeconds.coerceIn(COOLDOWN_BASE_MIN_SEC, COOLDOWN_BASE_MAX_SEC)
        val minSec = (clamped - COOLDOWN_JITTER_SEC).coerceAtLeast(1)
        val maxSec = clamped + COOLDOWN_JITTER_SEC
        return minSec..maxSec
    }
}

enum class UnfollowStep {
    IDLE,
    LOGIN_REQUIRED,
    OPENING_INSTAGRAM,
    OPENING_PROFILE,
    OPENING_FOLLOWING,
    SEARCHING_USER,
    OPENING_USER_PROFILE,
    CLICKING_FOLLOWING,
    CONFIRMING_UNFOLLOW,
    RETURNING_TO_LIST,
    WAITING_COOLDOWN,
    PAUSED,
    ACTION_BLOCKED,
    SESSION_LIMIT_REACHED,
    COMPLETED,
}

enum class QueueMode {
    UNFOLLOW,
    CANCEL_REQUESTS,
}

enum class UnfollowOutcome {
    UNFOLLOWED,
    SKIPPED_NOT_FOUND,
    SKIPPED_ALREADY_UNFOLLOWED,
    SKIPPED_TIMEOUT,
    SKIPPED_MANUAL,
}

data class UnfollowLogEntry(
    val username: String,
    val outcome: UnfollowOutcome,
    val reason: String,
    val timestampMs: Long,
)

data class AccountMismatch(
    val expectedHandle: String,
    val detectedHandle: String,
)

data class UnfollowUiState(
    val isLoggedIn: Boolean = false,
    val currentUrl: String = UnfollowConfig.INSTAGRAM_HOME_URL,
    val pageTitle: String = "",
    val loadProgress: Int = 0,
    val isPageLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val step: UnfollowStep = UnfollowStep.LOGIN_REQUIRED,
    val currentUsername: String? = null,
    val remainingQueue: List<String> = emptyList(),
    val unfollowedCount: Int = 0,
    val skippedCount: Int = 0,
    val cooldownBaseSeconds: Int = UnfollowConfig.COOLDOWN_DEFAULT_BASE_SEC,
    val cooldownTotalSeconds: Int = 0,
    val cooldownSecondsLeft: Int = 0,
    val statusDetail: String? = null,
    val activityLog: List<UnfollowLogEntry> = emptyList(),
    val showActivityLog: Boolean = false,
    val maxPerSession: Int = UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
    val queueMode: QueueMode = QueueMode.UNFOLLOW,
    val activeProfileId: String = com.insta.fellow.data.AccountProfile.DEFAULT_PROFILE_ID,
    val activeProfileName: String = com.insta.fellow.data.AccountProfile.DEFAULT_DISPLAY_NAME,
    val expectedProfileHandle: String = "",
    val webProfileName: String = com.insta.fellow.data.AccountProfile.DEFAULT_WEB_PROFILE_NAME,
    val detectedOwnUsername: String? = null,
    val accountMismatch: AccountMismatch? = null,
) {
    val isRunning: Boolean
        get() = step in setOf(
            UnfollowStep.OPENING_INSTAGRAM,
            UnfollowStep.OPENING_PROFILE,
            UnfollowStep.OPENING_FOLLOWING,
            UnfollowStep.SEARCHING_USER,
            UnfollowStep.OPENING_USER_PROFILE,
            UnfollowStep.CLICKING_FOLLOWING,
            UnfollowStep.CONFIRMING_UNFOLLOW,
            UnfollowStep.RETURNING_TO_LIST,
            UnfollowStep.WAITING_COOLDOWN,
        )

    val isPausedOrInterrupted: Boolean
        get() = step == UnfollowStep.PAUSED || step == UnfollowStep.ACTION_BLOCKED
}

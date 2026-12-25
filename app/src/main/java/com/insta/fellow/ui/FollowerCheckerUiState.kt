package com.insta.fellow.ui

import com.insta.fellow.data.AccountProfile

/**
 * Represents the upload status and parsed usernames for either Followers or Following.
 */
data class UploadSlotState(
    val usernames: List<String>? = null,
    val displayName: String? = null,
    val error: String? = null,
    val isLoading: Boolean = false,
) {
    val isLoaded: Boolean get() = usernames != null && displayName != null
}

data class FollowerCheckerUiState(
    val profiles: List<AccountProfile> = listOf(AccountProfile.defaultProfile()),
    val activeProfile: AccountProfile = AccountProfile.defaultProfile(),
    val followers: UploadSlotState = UploadSlotState(),
    val following: UploadSlotState = UploadSlotState(),
    val diff: List<String>? = null,
    val disabledAccounts: List<String> = emptyList(),
    val excludedFromLastCompare: Int = 0,
    val exceptionList: List<String> = emptyList(),
    val exceptionsExcludedFromLastCompare: Int = 0,
    val pendingFollowRequests: List<String> = emptyList(),
    val recentFollowRequests: List<String> = emptyList(),
    val recentlyUnfollowed: List<String> = emptyList(),
    val isImportingZip: Boolean = false,
    val isImportingRequests: Boolean = false,
    val compareError: String? = null,
    val copiedUsername: String? = null,
) {
    val canClear: Boolean
        get() = diff != null ||
            followers.usernames != null ||
            following.usernames != null ||
            followers.error != null ||
            following.error != null ||
            !compareError.isNullOrEmpty()
}

enum class UploadSlotType {
    FOLLOWERS,
    FOLLOWING,
}

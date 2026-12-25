package com.insta.fellow.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.insta.fellow.R
import com.insta.fellow.data.AccountProfile
import com.insta.fellow.data.AppBackupCodec
import com.insta.fellow.data.AppBackupData
import com.insta.fellow.data.DiffCacheRepository
import com.insta.fellow.logic.FollowsLogic
import com.insta.fellow.logic.InstagramZipImporter
import com.insta.fellow.unfollow.WebProfileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

sealed interface UiMessage {
    data class Text(val message: String) : UiMessage
}

class FollowerCheckerViewModel(application: Application) : AndroidViewModel(application) {

    private val cacheRepository = DiffCacheRepository(application)

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<FollowerCheckerUiState> = _uiState.asStateFlow()

    private fun buildInitialState(): FollowerCheckerUiState {
        val profiles = cacheRepository.loadProfiles()
        val active = cacheRepository.getActiveProfile()
        return FollowerCheckerUiState(
            profiles = profiles,
            activeProfile = active,
            diff = cacheRepository.loadDiff(),
            disabledAccounts = cacheRepository.loadDisabledAccounts(),
            exceptionList = cacheRepository.loadExceptionList(),
            pendingFollowRequests = cacheRepository.loadPendingFollowRequests(),
            recentFollowRequests = cacheRepository.loadRecentFollowRequests(),
            recentlyUnfollowed = cacheRepository.loadRecentlyUnfollowed(),
        )
    }

    fun reloadProfiles() {
        _uiState.update { state ->
            state.copy(
                profiles = cacheRepository.loadProfiles(),
                activeProfile = cacheRepository.getActiveProfile(),
            )
        }
    }

    fun switchProfile(profileId: String): AccountProfile {
        val nextActive = cacheRepository.setActiveProfile(profileId)
        copyResetJob?.cancel()
        _uiState.value = buildInitialState()
        val app = getApplication<Application>()
        viewModelScope.launch {
            _messages.emit(UiMessage.Text(app.getString(R.string.msg_account_switched, nextActive.labelWithHandle)))
        }
        return nextActive
    }

    fun createProfile(displayName: String, handle: String): Pair<AccountProfile?, String?> {
        val app = getApplication<Application>()
        val cleanHandle = AccountProfile.normalizeHandle(handle)
        if (cleanHandle.isNotEmpty() && !FollowsLogic.isValidUsername(cleanHandle)) {
            return null to app.getString(R.string.error_account_invalid_handle)
        }
        val created = cacheRepository.createProfile(displayName, cleanHandle)
        copyResetJob?.cancel()
        _uiState.value = buildInitialState()
        viewModelScope.launch {
            _messages.emit(UiMessage.Text(app.getString(R.string.msg_account_created, created.labelWithHandle)))
        }
        return created to null
    }

    fun updateProfile(profileId: String, displayName: String, handle: String): Pair<AccountProfile?, String?> {
        val app = getApplication<Application>()
        val cleanHandle = AccountProfile.normalizeHandle(handle)
        if (cleanHandle.isNotEmpty() && !FollowsLogic.isValidUsername(cleanHandle)) {
            return null to app.getString(R.string.error_account_invalid_handle)
        }
        val updated = cacheRepository.updateProfile(profileId, displayName, cleanHandle)
        _uiState.update { state ->
            state.copy(
                profiles = cacheRepository.loadProfiles(),
                activeProfile = cacheRepository.getActiveProfile(),
            )
        }
        return updated to null
    }

    fun deleteProfile(profileId: String): AccountProfile {
        val (removed, nextActive) = cacheRepository.deleteProfile(profileId)
        if (removed != null) {
            WebProfileHelper.deleteProfileData(removed.webProfileName)
            copyResetJob?.cancel()
            _uiState.value = buildInitialState()
            val app = getApplication<Application>()
            viewModelScope.launch {
                _messages.emit(UiMessage.Text(app.getString(R.string.msg_account_deleted, removed.labelWithHandle)))
            }
        }
        return nextActive
    }

    private val _messages = MutableSharedFlow<UiMessage>()
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private var copyResetJob: Job? = null

    fun onFilesSelected(slot: UploadSlotType, uris: List<Uri>) {
        if (uris.isEmpty()) return

        updateSlot(slot) { it.copy(isLoading = true, error = null) }

        val resolver = getApplication<Application>().contentResolver
        val invalidFileError = getApplication<Application>().getString(R.string.error_invalid_file)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val filePairs = uris.map { uri ->
                        val name = queryDisplayName(resolver, uri) ?: uri.lastPathSegment.orEmpty()
                        val content = readText(resolver, uri)
                        name to content
                    }
                    val merged = FollowsLogic.parseExportFiles(filePairs)
                    val displayName = if (filePairs.size == 1) {
                        filePairs.first().first.ifBlank { "file" }
                    } else {
                        getApplication<Application>().getString(
                            R.string.files_selected_count,
                            filePairs.size,
                        )
                    }
                    merged to displayName
                }
            }

            result.onSuccess { (merged, displayName) ->
                updateSlot(slot) {
                    UploadSlotState(
                        usernames = merged,
                        displayName = displayName,
                        error = null,
                        isLoading = false,
                    )
                }
            }.onFailure {
                updateSlot(slot) {
                    UploadSlotState(
                        usernames = null,
                        displayName = null,
                        error = invalidFileError,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun clearSlot(slot: UploadSlotType) {
        updateSlot(slot) { UploadSlotState() }
    }

    fun onZipSelected(uri: Uri) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        _uiState.update { it.copy(isImportingZip = true, compareError = null) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val zipName = queryDisplayName(resolver, uri)?.ifBlank { "export.zip" } ?: "export.zip"
                    val input = resolver.openInputStream(uri)
                        ?: throw IllegalStateException("Unable to open zip file")
                    val parsed = input.use { stream -> InstagramZipImporter.parseZip(stream) }
                    zipName to parsed
                }
            }

            result.onSuccess { (zipName, parsed) ->
                if (parsed.pendingFollowRequests.isNotEmpty()) {
                    cacheRepository.savePendingFollowRequests(parsed.pendingFollowRequests)
                }
                if (parsed.recentFollowRequests.isNotEmpty()) {
                    cacheRepository.saveRecentFollowRequests(parsed.recentFollowRequests)
                }
                if (parsed.recentlyUnfollowed.isNotEmpty()) {
                    cacheRepository.saveRecentlyUnfollowed(parsed.recentlyUnfollowed)
                }

                _uiState.update { state ->
                    state.copy(
                        followers = if (parsed.hasFollowersFile) {
                            UploadSlotState(
                                usernames = parsed.followers,
                                displayName = zipName,
                                error = null,
                                isLoading = false,
                            )
                        } else {
                            state.followers
                        },
                        following = if (parsed.hasFollowingFile) {
                            UploadSlotState(
                                usernames = parsed.following,
                                displayName = zipName,
                                error = null,
                                isLoading = false,
                            )
                        } else {
                            state.following
                        },
                        pendingFollowRequests = if (parsed.pendingFollowRequests.isNotEmpty()) {
                            parsed.pendingFollowRequests
                        } else {
                            state.pendingFollowRequests
                        },
                        recentFollowRequests = if (parsed.recentFollowRequests.isNotEmpty()) {
                            parsed.recentFollowRequests
                        } else {
                            state.recentFollowRequests
                        },
                        recentlyUnfollowed = if (parsed.recentlyUnfollowed.isNotEmpty()) {
                            parsed.recentlyUnfollowed
                        } else {
                            state.recentlyUnfollowed
                        },
                        isImportingZip = false,
                    )
                }

                if (parsed.hasFollowersFile && parsed.hasFollowingFile) {
                    compare()
                }

                val parts = buildList {
                    if (parsed.hasFollowersFile) {
                        add(app.getString(R.string.zip_part_followers, parsed.followers.size))
                    }
                    if (parsed.hasFollowingFile) {
                        add(app.getString(R.string.zip_part_following, parsed.following.size))
                    }
                }
                if (parts.isNotEmpty()) {
                    _messages.emit(
                        UiMessage.Text(
                            app.getString(
                                R.string.zip_imported_summary,
                                zipName,
                                parts.joinToString(", "),
                            ),
                        ),
                    )
                } else {
                    _messages.emit(UiMessage.Text(app.getString(R.string.error_zip_import)))
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isImportingZip = false) }
                val messageRes = when {
                    err is com.insta.fellow.logic.InvalidZipFormatException && err.isHtml ->
                        R.string.error_zip_corrupt_html
                    err is com.insta.fellow.logic.InvalidZipFormatException ->
                        R.string.error_zip_corrupt
                    err is java.util.zip.ZipException ->
                        R.string.error_zip_corrupt
                    else -> R.string.error_zip_import
                }
                _messages.emit(UiMessage.Text(app.getString(messageRes)))
            }
        }
    }

    fun onFollowRequestFilesSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        _uiState.update { it.copy(isImportingRequests = true) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val pending = LinkedHashSet<String>()
                    val recent = LinkedHashSet<String>()
                    val unfollowed = LinkedHashSet<String>()
                    var sawPending = false
                    var sawRecent = false
                    var sawUnfollowed = false

                    val fileNames = mutableListOf<String>()
                    uris.forEach { uri ->
                        val name = queryDisplayName(resolver, uri) ?: uri.lastPathSegment.orEmpty()
                        val content = readText(resolver, uri)
                        val parsed = FollowsLogic.parseExportFile(name, content)
                        fileNames.add(name.ifBlank { "file" })

                        when (InstagramZipImporter.classifyEntryName(name)) {
                            InstagramZipImporter.ExportKind.RECENT_FOLLOW_REQUESTS -> {
                                sawRecent = true
                                recent.addAll(parsed)
                            }
                            InstagramZipImporter.ExportKind.RECENTLY_UNFOLLOWED -> {
                                sawUnfollowed = true
                                unfollowed.addAll(parsed)
                            }
                            InstagramZipImporter.ExportKind.FOLLOWERS,
                            InstagramZipImporter.ExportKind.FOLLOWING,
                            -> {
                                throw IllegalStateException("WRONG_FILE_TYPE")
                            }
                            InstagramZipImporter.ExportKind.PENDING_FOLLOW_REQUESTS,
                            null,
                            -> {
                                sawPending = true
                                pending.addAll(parsed)
                            }
                        }
                    }

                    val displayName = if (fileNames.size == 1) {
                        fileNames.first()
                    } else {
                        app.getString(R.string.files_selected_count, fileNames.size)
                    }

                    Triple(
                        displayName,
                        Triple(
                            pending.toList().takeIf { sawPending },
                            recent.toList().takeIf { sawRecent },
                            unfollowed.toList().takeIf { sawUnfollowed },
                        ),
                        pending.size + recent.size + unfollowed.size,
                    )
                }
            }

            result.onSuccess { (displayName, parsedLists, totalCount) ->
                val (pendingList, recentList, unfollowedList) = parsedLists
                if (totalCount == 0) {
                    _uiState.update { it.copy(isImportingRequests = false) }
                    _messages.emit(UiMessage.Text(app.getString(R.string.error_requests_no_accounts)))
                    return@onSuccess
                }

                if (!pendingList.isNullOrEmpty()) {
                    cacheRepository.savePendingFollowRequests(pendingList)
                }
                if (!recentList.isNullOrEmpty()) {
                    cacheRepository.saveRecentFollowRequests(recentList)
                }
                if (!unfollowedList.isNullOrEmpty()) {
                    cacheRepository.saveRecentlyUnfollowed(unfollowedList)
                }

                _uiState.update { state ->
                    state.copy(
                        pendingFollowRequests = if (!pendingList.isNullOrEmpty()) {
                            pendingList
                        } else {
                            state.pendingFollowRequests
                        },
                        recentFollowRequests = if (!recentList.isNullOrEmpty()) {
                            recentList
                        } else {
                            state.recentFollowRequests
                        },
                        recentlyUnfollowed = if (!unfollowedList.isNullOrEmpty()) {
                            unfollowedList
                        } else {
                            state.recentlyUnfollowed
                        },
                        isImportingRequests = false,
                    )
                }

                val parts = buildList {
                    if (!pendingList.isNullOrEmpty()) {
                        add(app.getString(R.string.zip_part_pending, pendingList.size))
                    }
                    if (!recentList.isNullOrEmpty()) {
                        add(app.getString(R.string.zip_part_recent, recentList.size))
                    }
                    if (!unfollowedList.isNullOrEmpty()) {
                        add(app.getString(R.string.zip_part_unfollowed, unfollowedList.size))
                    }
                }
                _messages.emit(
                    UiMessage.Text(
                        app.getString(
                            R.string.requests_imported_summary,
                            displayName,
                            parts.joinToString(", "),
                        ),
                    ),
                )
            }.onFailure { err ->
                _uiState.update { it.copy(isImportingRequests = false) }
                val messageRes = if (err.message == "WRONG_FILE_TYPE") {
                    R.string.error_wrong_request_file
                } else {
                    R.string.error_invalid_file
                }
                _messages.emit(UiMessage.Text(app.getString(messageRes)))
            }
        }
    }

    fun compare() {
        val current = _uiState.value
        val followers = current.followers.usernames
        val following = current.following.usernames
        val app = getApplication<Application>()

        if (followers == null || following == null) {
            _uiState.update {
                it.copy(compareError = app.getString(R.string.error_upload_both))
            }
            return
        }

        try {
            val rawResult = FollowsLogic.compareFollows(followers, following)
            val withoutDisabled = FollowsLogic.compareFollows(
                followers,
                following,
                current.disabledAccounts.toSet(),
            )
            val result = FollowsLogic.compareFollows(
                followers,
                withoutDisabled,
                current.exceptionList.toSet(),
            )
            val disabledExcludedCount = (rawResult.size - withoutDisabled.size).coerceAtLeast(0)
            val exceptionsExcludedCount = (withoutDisabled.size - result.size).coerceAtLeast(0)
            cacheRepository.saveDiff(result)
            _uiState.update {
                it.copy(
                    diff = result,
                    excludedFromLastCompare = disabledExcludedCount,
                    exceptionsExcludedFromLastCompare = exceptionsExcludedCount,
                    compareError = null,
                )
            }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    diff = emptyList(),
                    excludedFromLastCompare = 0,
                    exceptionsExcludedFromLastCompare = 0,
                    compareError = app.getString(R.string.error_parse_files),
                )
            }
        }
    }

    fun clearAll() {
        copyResetJob?.cancel()
        cacheRepository.clearDiff()
        _uiState.update { state ->
            FollowerCheckerUiState(
                profiles = state.profiles,
                activeProfile = state.activeProfile,
                disabledAccounts = state.disabledAccounts,
                exceptionList = state.exceptionList,
                pendingFollowRequests = state.pendingFollowRequests,
                recentFollowRequests = state.recentFollowRequests,
                recentlyUnfollowed = state.recentlyUnfollowed,
            )
        }
    }

    fun removeAccount(index: Int) {
        _uiState.update { state ->
            val currentDiff = state.diff ?: return@update state
            if (index !in currentDiff.indices) return@update state
            val next = currentDiff.filterIndexed { i, _ -> i != index }
            cacheRepository.saveDiff(next)
            state.copy(diff = next)
        }
    }

    fun removeAccountByUsername(username: String) {
        _uiState.update { state ->
            val currentDiff = state.diff ?: return@update state
            val next = currentDiff.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == currentDiff.size) return@update state
            cacheRepository.saveDiff(next)
            state.copy(diff = next)
        }
    }

    fun markDisabledAccount(username: String) {
        val clean = username.trim().removePrefix("@")
        if (clean.isEmpty()) return
        _uiState.update { state ->
            if (state.disabledAccounts.any { it.equals(clean, ignoreCase = true) }) {
                return@update state
            }
            val next = (listOf(clean) + state.disabledAccounts).distinctBy { it.lowercase() }
            cacheRepository.saveDisabledAccounts(next)
            state.copy(disabledAccounts = next)
        }
    }

    fun restoreDisabledAccount(username: String) {
        _uiState.update { state ->
            val next = state.disabledAccounts.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == state.disabledAccounts.size) return@update state
            cacheRepository.saveDisabledAccounts(next)
            state.copy(disabledAccounts = next)
        }
    }

    fun clearDisabledAccounts() {
        cacheRepository.clearDisabledAccounts()
        _uiState.update { it.copy(disabledAccounts = emptyList(), excludedFromLastCompare = 0) }
    }

    /**
     * Parses and saves one or more comma/space/newline-separated usernames into the Exception List,
     * immediately removing them from the current results/queue. Returns an error string on failure,
     * or `null` when at least one new username was added.
     */
    fun addExceptionsFromInput(rawInput: String): String? {
        val app = getApplication<Application>()
        val (valid, invalid) = FollowsLogic.parseUsernameListInput(rawInput)
        if (invalid.isNotEmpty()) {
            return app.getString(R.string.error_exception_invalid, invalid.first())
        }
        if (valid.isEmpty()) {
            return app.getString(R.string.error_exception_empty)
        }

        val current = _uiState.value
        val existingLower = current.exceptionList.mapTo(HashSet()) { it.lowercase() }
        val newlyAdded = valid.filter { existingLower.add(it.lowercase()) }
        if (newlyAdded.isEmpty()) {
            return app.getString(R.string.error_exception_duplicate)
        }

        val newlyAddedLower = newlyAdded.mapTo(HashSet()) { it.lowercase() }
        val nextExceptions = (newlyAdded + current.exceptionList).distinctBy { it.lowercase() }
        cacheRepository.saveExceptionList(nextExceptions)

        val currentDiff = current.diff
        val nextDiff = currentDiff?.filterNot { it.lowercase() in newlyAddedLower }
        if (nextDiff != null && nextDiff.size != currentDiff.size) {
            cacheRepository.saveDiff(nextDiff)
        }

        _uiState.update { state ->
            state.copy(
                exceptionList = nextExceptions,
                diff = nextDiff ?: state.diff,
            )
        }

        val msg = if (newlyAdded.size == 1) {
            app.getString(R.string.msg_added_exception, newlyAdded.first())
        } else {
            app.getString(R.string.msg_added_exceptions_many, newlyAdded.size)
        }
        viewModelScope.launch {
            _messages.emit(UiMessage.Text(msg))
        }
        return null
    }

    fun addExceptionAccount(username: String) {
        addExceptionsFromInput(username)
    }

    fun removeExceptionAccount(username: String) {
        _uiState.update { state ->
            val next = state.exceptionList.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == state.exceptionList.size) return@update state
            cacheRepository.saveExceptionList(next)
            state.copy(exceptionList = next)
        }
    }

    fun clearExceptionList() {
        cacheRepository.clearExceptionList()
        _uiState.update {
            it.copy(exceptionList = emptyList(), exceptionsExcludedFromLastCompare = 0)
        }
    }

    fun removePendingRequestByUsername(username: String) {
        _uiState.update { state ->
            val next = state.pendingFollowRequests.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == state.pendingFollowRequests.size) return@update state
            cacheRepository.savePendingFollowRequests(next)
            state.copy(pendingFollowRequests = next)
        }
    }

    fun removeRecentRequestByUsername(username: String) {
        _uiState.update { state ->
            val next = state.recentFollowRequests.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == state.recentFollowRequests.size) return@update state
            cacheRepository.saveRecentFollowRequests(next)
            state.copy(recentFollowRequests = next)
        }
    }

    fun removeRecentlyUnfollowedByUsername(username: String) {
        _uiState.update { state ->
            val next = state.recentlyUnfollowed.filterNot { it.equals(username, ignoreCase = true) }
            if (next.size == state.recentlyUnfollowed.size) return@update state
            cacheRepository.saveRecentlyUnfollowed(next)
            state.copy(recentlyUnfollowed = next)
        }
    }

    fun clearPendingFollowRequests() {
        cacheRepository.clearPendingFollowRequests()
        _uiState.update { it.copy(pendingFollowRequests = emptyList()) }
    }

    fun clearRecentFollowRequests() {
        cacheRepository.clearRecentFollowRequests()
        _uiState.update { it.copy(recentFollowRequests = emptyList()) }
    }

    fun clearRecentlyUnfollowed() {
        cacheRepository.clearRecentlyUnfollowed()
        _uiState.update { it.copy(recentlyUnfollowed = emptyList()) }
    }

    fun onUsernameCopied(username: String) {
        _uiState.update { it.copy(copiedUsername = username) }
        copyResetJob?.cancel()
        copyResetJob = viewModelScope.launch {
            delay(COPY_CONFIRMATION_MS)
            _uiState.update { state ->
                if (state.copiedUsername == username) {
                    state.copy(copiedUsername = null)
                } else {
                    state
                }
            }
        }
    }

    fun saveDiffToUri(uri: Uri) {
        val currentDiff = _uiState.value.diff ?: return
        saveUserListToUri(
            uri = uri,
            usernames = currentDiff,
            fallbackName = getApplication<Application>().getString(R.string.default_export_filename),
        )
    }

    fun saveUserListToUri(uri: Uri, usernames: List<String>, fallbackName: String) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openOutputStream(uri)?.use { stream ->
                        stream.write(usernames.joinToString("\n").toByteArray(StandardCharsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream unavailable")
                    queryDisplayName(resolver, uri) ?: fallbackName
                }
            }

            result.onSuccess { savedName ->
                _messages.emit(UiMessage.Text(app.getString(R.string.msg_saved_file, savedName)))
            }.onFailure {
                _messages.emit(UiMessage.Text(app.getString(R.string.error_save_file)))
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val backup = cacheRepository.exportBackup()
                    val json = AppBackupCodec.encode(backup)
                    resolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(StandardCharsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream unavailable")
                    queryDisplayName(resolver, uri) ?: app.getString(R.string.backup_default_filename)
                }
            }

            result.onSuccess { savedName ->
                _messages.emit(UiMessage.Text(app.getString(R.string.backup_exported_msg, savedName)))
            }.onFailure {
                _messages.emit(UiMessage.Text(app.getString(R.string.error_backup_export)))
            }
        }
    }

    fun parseBackupFromUri(uri: Uri, onParsed: (AppBackupData) -> Unit) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = readText(resolver, uri)
                    AppBackupCodec.decode(raw)
                }
            }

            result.onSuccess { backup ->
                onParsed(backup)
            }.onFailure {
                _messages.emit(UiMessage.Text(app.getString(R.string.error_backup_import)))
            }
        }
    }

    fun importBackup(data: AppBackupData, replace: Boolean, onApplied: () -> Unit) {
        val app = getApplication<Application>()
        cacheRepository.applyBackup(data, replace = replace)
        _uiState.update { state ->
            state.copy(
                diff = cacheRepository.loadDiff(),
                disabledAccounts = cacheRepository.loadDisabledAccounts(),
                exceptionList = cacheRepository.loadExceptionList(),
                pendingFollowRequests = cacheRepository.loadPendingFollowRequests(),
                recentFollowRequests = cacheRepository.loadRecentFollowRequests(),
                recentlyUnfollowed = cacheRepository.loadRecentlyUnfollowed(),
                excludedFromLastCompare = 0,
                exceptionsExcludedFromLastCompare = 0,
                compareError = null,
            )
        }
        onApplied()
        val msgRes = if (replace) R.string.backup_imported_replaced else R.string.backup_imported_merged
        viewModelScope.launch {
            _messages.emit(UiMessage.Text(app.getString(msgRes)))
        }
    }

    private fun updateSlot(slot: UploadSlotType, transform: (UploadSlotState) -> UploadSlotState) {
        _uiState.update { state ->
            when (slot) {
                UploadSlotType.FOLLOWERS -> state.copy(followers = transform(state.followers))
                UploadSlotType.FOLLOWING -> state.copy(following = transform(state.following))
            }
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun readText(resolver: ContentResolver, uri: Uri): String {
        val inputStream = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected file")
        return inputStream.use { stream ->
            BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                reader.readText()
            }
        }
    }

    companion object {
        private const val COPY_CONFIRMATION_MS = 1500L
    }
}

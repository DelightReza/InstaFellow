package com.insta.fellow.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.insta.fellow.R
import com.insta.fellow.data.DiffCacheRepository
import com.insta.fellow.logic.FollowsLogic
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

    private val _uiState = MutableStateFlow(
        FollowerCheckerUiState(
            diff = cacheRepository.loadDiff(),
            disabledAccounts = cacheRepository.loadDisabledAccounts(),
        ),
    )
    val uiState: StateFlow<FollowerCheckerUiState> = _uiState.asStateFlow()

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
            val excludedSet = current.disabledAccounts.toSet()
            val result = FollowsLogic.compareFollows(followers, following, excludedSet)
            val excludedCount = (rawResult.size - result.size).coerceAtLeast(0)
            cacheRepository.saveDiff(result)
            _uiState.update {
                it.copy(
                    diff = result,
                    excludedFromLastCompare = excludedCount,
                    compareError = null,
                )
            }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    diff = emptyList(),
                    excludedFromLastCompare = 0,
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
                disabledAccounts = state.disabledAccounts,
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
        val app = getApplication<Application>()
        val resolver = app.contentResolver

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openOutputStream(uri)?.use { stream ->
                        stream.write(currentDiff.joinToString("\n").toByteArray(StandardCharsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream unavailable")
                    queryDisplayName(resolver, uri) ?: app.getString(R.string.default_export_filename)
                }
            }

            result.onSuccess { savedName ->
                _messages.emit(UiMessage.Text(app.getString(R.string.msg_saved_file, savedName)))
            }.onFailure {
                _messages.emit(UiMessage.Text(app.getString(R.string.error_save_file)))
            }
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

package com.insta.fellow.unfollow

import android.app.Application
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.insta.fellow.R
import com.insta.fellow.data.DiffCacheRepository
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.lang.ref.WeakReference
import kotlin.coroutines.resume
import kotlin.random.Random

class UnfollowViewModel(application: Application) : AndroidViewModel(application) {

    private val cacheRepository = DiffCacheRepository(application)
    private val initialProfile = cacheRepository.getActiveProfile()
    private val initialLoggedIn = InstagramAuthHelper.isLoggedIn(
        WebProfileHelper.getCookieManager(initialProfile.webProfileName),
    )

    private val _uiState = MutableStateFlow(
        UnfollowUiState(
            isLoggedIn = initialLoggedIn,
            step = if (initialLoggedIn) UnfollowStep.IDLE else UnfollowStep.LOGIN_REQUIRED,
            cooldownBaseSeconds = cacheRepository.loadCooldownBaseSec(),
            maxPerSession = cacheRepository.loadMaxPerSession(),
            activityLog = cacheRepository.loadActivityLog(),
            activeProfileId = initialProfile.id,
            activeProfileName = initialProfile.labelWithHandle,
            expectedProfileHandle = initialProfile.handle,
            webProfileName = initialProfile.webProfileName,
        ),
    )
    val uiState: StateFlow<UnfollowUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var webViewRef: WeakReference<WebView>? = null
    private var loopJob: Job? = null
    private var onRemoveFromMainDiff: ((String) -> Unit)? = null
    private var onSaveDisabledAccount: ((String) -> Unit)? = null
    private var queueServiceStarted = false
    private var ownUsername: String? = null
    private var detectHandleJob: Job? = null
    private var useDirectProfileFallback = false
    private var mismatchBypassedForSession = false

    private fun activeCookieManager(): android.webkit.CookieManager =
        WebProfileHelper.getCookieManager(_uiState.value.webProfileName)

    private fun isActiveProfileLoggedIn(): Boolean =
        InstagramAuthHelper.isLoggedIn(activeCookieManager())

    init {
        viewModelScope.launch {
            UnfollowQueueController.commands.collect { command ->
                when (command) {
                    QueueCommand.PAUSE -> pauseQueue()
                    QueueCommand.RESUME -> startOrResumeQueue()
                    QueueCommand.STOP -> stopQueue()
                }
            }
        }
        viewModelScope.launch {
            _uiState.collect { state ->
                syncNotificationService(state)
            }
        }
    }

    fun attachWebView(
        webView: WebView,
        onRemoveFromDiff: (String) -> Unit,
        onSaveDisabled: (String) -> Unit = {},
    ) {
        webViewRef = WeakReference(webView)
        onRemoveFromMainDiff = onRemoveFromDiff
        onSaveDisabledAccount = onSaveDisabled
        refreshAuthState()
    }

    fun detachWebView() {
        webViewRef = null
        onRemoveFromMainDiff = null
        onSaveDisabledAccount = null
    }

    fun setQueueMode(mode: QueueMode) {
        _uiState.update { state ->
            if (state.isRunning || state.queueMode == mode) {
                state
            } else {
                state.copy(
                    queueMode = mode,
                    unfollowedCount = 0,
                    skippedCount = 0,
                    currentUsername = null,
                    statusDetail = null,
                    step = if (!isActiveProfileLoggedIn()) UnfollowStep.LOGIN_REQUIRED else UnfollowStep.IDLE,
                )
            }
        }
    }

    fun applyActiveProfile(profile: com.insta.fellow.data.AccountProfile) {
        loopJob?.cancel()
        loopJob = null
        detectHandleJob?.cancel()
        detectHandleJob = null
        ownUsername = null
        useDirectProfileFallback = false
        mismatchBypassedForSession = false
        val profileCookieManager = WebProfileHelper.getCookieManager(profile.webProfileName)
        val loggedIn = InstagramAuthHelper.isLoggedIn(profileCookieManager)
        _uiState.update {
            UnfollowUiState(
                isLoggedIn = loggedIn,
                currentUrl = UnfollowConfig.INSTAGRAM_HOME_URL,
                step = if (loggedIn) UnfollowStep.IDLE else UnfollowStep.LOGIN_REQUIRED,
                cooldownBaseSeconds = cacheRepository.loadCooldownBaseSec(),
                maxPerSession = cacheRepository.loadMaxPerSession(),
                activityLog = cacheRepository.loadActivityLog(),
                activeProfileId = profile.id,
                activeProfileName = profile.labelWithHandle,
                expectedProfileHandle = profile.handle,
                webProfileName = profile.webProfileName,
                detectedOwnUsername = null,
                accountMismatch = null,
            )
        }
        DebugLogger.log(
            DebugTag.AUTH,
            "Switched active profile to '${profile.labelWithHandle}' (webProfile=${profile.webProfileName}, loggedIn=$loggedIn)",
        )
    }

    fun syncQueue(usernames: List<String>) {
        val loggedIn = isActiveProfileLoggedIn()
        _uiState.update { state ->
            if (state.isRunning) {
                state
            } else {
                state.copy(
                    remainingQueue = usernames,
                    isLoggedIn = loggedIn,
                    step = when {
                        !loggedIn -> UnfollowStep.LOGIN_REQUIRED
                        state.step == UnfollowStep.LOGIN_REQUIRED -> UnfollowStep.IDLE
                        else -> state.step
                    },
                )
            }
        }
    }

    fun refreshAuthState() {
        val cm = activeCookieManager()
        val loggedIn = InstagramAuthHelper.isLoggedIn(cm)
        val prevLoggedIn = _uiState.value.isLoggedIn
        if (loggedIn != prevLoggedIn) {
            DebugLogger.log(
                DebugTag.AUTH,
                "Auth state changed: $prevLoggedIn -> $loggedIn, keys=${InstagramAuthHelper.getCookieKeyNames(cm)}",
            )
        }
        _uiState.update { state ->
            val nextStep = when {
                !loggedIn && !state.isRunning -> UnfollowStep.LOGIN_REQUIRED
                loggedIn && state.step == UnfollowStep.LOGIN_REQUIRED -> UnfollowStep.IDLE
                else -> state.step
            }
            state.copy(isLoggedIn = loggedIn, step = nextStep)
        }
    }

    fun onPageStarted(url: String) {
        DebugLogger.log(DebugTag.WEB, "onPageStarted: $url")
        val wv = webViewRef?.get()
        _uiState.update {
            it.copy(
                currentUrl = url,
                isPageLoading = true,
                loadProgress = 15,
                canGoBack = wv?.canGoBack() ?: it.canGoBack,
                canGoForward = wv?.canGoForward() ?: it.canGoForward,
            )
        }
    }

    fun onVisitedHistoryUpdated(url: String) {
        val loggedIn = isActiveProfileLoggedIn()
        DebugLogger.log(DebugTag.WEB, "SPA history updated: $url (loggedIn=$loggedIn)")
        val wv = webViewRef?.get()
        _uiState.update { state ->
            val nextStep = when {
                !loggedIn && !state.isRunning -> UnfollowStep.LOGIN_REQUIRED
                loggedIn && state.step == UnfollowStep.LOGIN_REQUIRED -> UnfollowStep.IDLE
                else -> state.step
            }
            state.copy(
                currentUrl = url,
                isLoggedIn = loggedIn,
                canGoBack = wv?.canGoBack() ?: state.canGoBack,
                canGoForward = wv?.canGoForward() ?: state.canGoForward,
                step = nextStep,
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update {
            it.copy(
                loadProgress = progress,
                isPageLoading = progress in 1..99,
            )
        }
    }

    fun onPageTitleChanged(title: String) {
        _uiState.update { it.copy(pageTitle = title) }
    }

    fun onPageFinished(url: String) {
        val wv = webViewRef?.get()
        val cm = activeCookieManager()
        val loggedIn = InstagramAuthHelper.isLoggedIn(cm)
        val keys = InstagramAuthHelper.getCookieKeyNames(cm)
        DebugLogger.log(DebugTag.WEB, "onPageFinished: $url (loggedIn=$loggedIn, keys=$keys)")
        _uiState.update { state ->
            val nextStep = when {
                !loggedIn && !state.isRunning -> UnfollowStep.LOGIN_REQUIRED
                loggedIn && state.step == UnfollowStep.LOGIN_REQUIRED -> UnfollowStep.IDLE
                else -> state.step
            }
            state.copy(
                currentUrl = url,
                isLoggedIn = loggedIn,
                isPageLoading = false,
                loadProgress = 100,
                canGoBack = wv?.canGoBack() ?: false,
                canGoForward = wv?.canGoForward() ?: false,
                step = nextStep,
            )
        }

        if (_uiState.value.isRunning && InstagramAuthHelper.isCheckpointOrChallengeUrl(url)) {
            triggerActionBlocked(getString(R.string.action_blocked_desc))
        } else if (
            loggedIn &&
            ownUsername.isNullOrBlank() &&
            InstagramAuthHelper.isAllowedUrl(url) &&
            !InstagramAuthHelper.isCheckpointOrChallengeUrl(url) &&
            detectHandleJob?.isActive != true
        ) {
            detectHandleJob = viewModelScope.launch {
                delay(500)
                captureOwnUsernameIfMissing()
            }
        }
    }

    fun emitBlockedUrlMessage(blockedUrl: String? = null) {
        if (!blockedUrl.isNullOrBlank()) {
            DebugLogger.log(DebugTag.ERROR, "Blocked navigation URL: $blockedUrl")
        }
        viewModelScope.launch { _messages.emit(getString(R.string.msg_blocked_url)) }
    }

    fun emitSslErrorMessage(detail: String? = null) {
        if (!detail.isNullOrBlank()) {
            DebugLogger.log(DebugTag.ERROR, "SSL error: $detail")
        }
        viewModelScope.launch { _messages.emit(getString(R.string.msg_ssl_error)) }
    }

    fun toggleActivityLog(show: Boolean? = null) {
        _uiState.update { it.copy(showActivityLog = show ?: !it.showActivityLog) }
    }

    fun clearActivityLog() {
        cacheRepository.clearActivityLog()
        _uiState.update { it.copy(activityLog = emptyList()) }
    }

    fun setCooldownBaseSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            UnfollowConfig.COOLDOWN_BASE_MIN_SEC,
            UnfollowConfig.COOLDOWN_BASE_MAX_SEC,
        )
        cacheRepository.saveCooldownBaseSec(clamped)
        _uiState.update { it.copy(cooldownBaseSeconds = clamped) }
    }

    fun setMaxPerSession(limit: Int) {
        val normalized = UnfollowConfig.normalizeSessionLimit(limit)
        cacheRepository.saveMaxPerSession(normalized)
        _uiState.update { it.copy(maxPerSession = normalized) }
    }

    fun reloadPersistedState() {
        _uiState.update { state ->
            state.copy(
                cooldownBaseSeconds = cacheRepository.loadCooldownBaseSec(),
                maxPerSession = cacheRepository.loadMaxPerSession(),
                activityLog = cacheRepository.loadActivityLog(),
            )
        }
    }

    fun browserGoBack() {
        val wv = webViewRef?.get() ?: return
        if (wv.canGoBack()) wv.goBack()
    }

    fun browserGoForward() {
        val wv = webViewRef?.get() ?: return
        if (wv.canGoForward()) wv.goForward()
    }

    fun browserReload() {
        webViewRef?.get()?.reload()
    }

    fun browserGoHome() {
        webViewRef?.get()?.loadUrl(UnfollowConfig.INSTAGRAM_HOME_URL)
    }

    fun logout() {
        detectHandleJob?.cancel()
        detectHandleJob = null
        ownUsername = null
        useDirectProfileFallback = false
        mismatchBypassedForSession = false
        stopQueueInternal(resetToLogin = true)
        val wv = webViewRef?.get()
        val profileName = _uiState.value.webProfileName
        InstagramAuthHelper.clearSession(
            webView = wv,
            cookieManager = WebProfileHelper.getCookieManager(profileName),
            webStorage = WebProfileHelper.getWebStorage(profileName),
        ) {
            _uiState.update {
                it.copy(
                    isLoggedIn = false,
                    step = UnfollowStep.LOGIN_REQUIRED,
                    currentUsername = null,
                    detectedOwnUsername = null,
                    accountMismatch = null,
                    cooldownSecondsLeft = 0,
                    cooldownTotalSeconds = 0,
                    statusDetail = null,
                )
            }
            wv?.post {
                wv.loadUrl(UnfollowConfig.INSTAGRAM_LOGIN_URL)
            }
            viewModelScope.launch { _messages.emit(getString(R.string.msg_logged_out)) }
        }
    }

    fun dismissAccountMismatch() {
        _uiState.update { it.copy(accountMismatch = null) }
    }

    fun bypassAccountMismatchAndStart() {
        mismatchBypassedForSession = true
        _uiState.update { it.copy(accountMismatch = null) }
        startOrResumeQueue()
    }

    fun startOrResumeQueue() {
        val current = _uiState.value
        val loggedIn = isActiveProfileLoggedIn()
        if (!loggedIn) {
            _uiState.update { it.copy(isLoggedIn = false, step = UnfollowStep.LOGIN_REQUIRED) }
            webViewRef?.get()?.loadUrl(UnfollowConfig.INSTAGRAM_LOGIN_URL)
            return
        }
        if (current.remainingQueue.isEmpty()) {
            _uiState.update { it.copy(step = UnfollowStep.COMPLETED, currentUsername = null) }
            return
        }
        if (current.isRunning) return

        val resuming = current.step == UnfollowStep.PAUSED || current.step == UnfollowStep.ACTION_BLOCKED
        val expected = current.expectedProfileHandle
        if (!resuming && expected.isNotBlank() && !mismatchBypassedForSession) {
            viewModelScope.launch {
                captureOwnUsernameIfMissing()
                val detected = ownUsername
                if (!detected.isNullOrBlank() && !detected.equals(expected, ignoreCase = true)) {
                    DebugLogger.log(
                        DebugTag.AUTH,
                        "Account mismatch blocked start: expected=@$expected, detected=@$detected",
                    )
                    _uiState.update {
                        it.copy(accountMismatch = AccountMismatch(expectedHandle = expected, detectedHandle = detected))
                    }
                    return@launch
                }
                proceedStartingQueue(resuming = false)
            }
            return
        }

        proceedStartingQueue(resuming = resuming)
    }

    private fun proceedStartingQueue(resuming: Boolean) {
        val current = _uiState.value
        DebugLogger.log(
            DebugTag.QUEUE,
            "${if (resuming) "Resuming" else "Starting"} unfollow queue (${current.remainingQueue.size} queued)",
        )
        if (!resuming) {
            _uiState.update {
                it.copy(
                    unfollowedCount = 0,
                    skippedCount = 0,
                    statusDetail = null,
                    accountMismatch = null,
                )
            }
        } else {
            _uiState.update { it.copy(statusDetail = null, accountMismatch = null) }
        }

        launchLoop()
    }

    fun pauseQueue() {
        loopJob?.cancel()
        loopJob = null
        _uiState.update { state ->
            if (state.isRunning) {
                state.copy(
                    step = UnfollowStep.PAUSED,
                    cooldownSecondsLeft = 0,
                    cooldownTotalSeconds = 0,
                )
            } else {
                state
            }
        }
    }

    fun stopQueue() {
        stopQueueInternal(resetToLogin = false)
    }

    fun skipCurrentAccount() {
        val currentTarget = _uiState.value.currentUsername ?: return
        val wasRunning = _uiState.value.isRunning
        loopJob?.cancel()
        loopJob = null

        recordOutcome(
            username = currentTarget,
            outcome = UnfollowOutcome.SKIPPED_MANUAL,
            reason = getString(R.string.reason_manual),
            removeFromSavedDiff = false,
        )

        if (wasRunning && _uiState.value.remainingQueue.isNotEmpty()) {
            launchLoop()
        } else if (_uiState.value.remainingQueue.isEmpty()) {
            _uiState.update { it.copy(step = UnfollowStep.COMPLETED, currentUsername = null) }
        } else {
            _uiState.update { it.copy(currentUsername = it.remainingQueue.firstOrNull()) }
        }
    }

    private fun stopQueueInternal(resetToLogin: Boolean) {
        loopJob?.cancel()
        loopJob = null
        _uiState.update { state ->
            state.copy(
                step = if (resetToLogin || !isActiveProfileLoggedIn()) {
                    UnfollowStep.LOGIN_REQUIRED
                } else {
                    UnfollowStep.IDLE
                },
                currentUsername = null,
                cooldownSecondsLeft = 0,
                cooldownTotalSeconds = 0,
                statusDetail = null,
            )
        }
    }

    private fun launchLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            try {
                runQueueLoop()
            } catch (_: CancellationException) {
                // Cooperative cancellation from pause / stop / skip / logout
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        step = UnfollowStep.PAUSED,
                        statusDetail = e.message ?: getString(R.string.error_unknown),
                    )
                }
            }
        }
    }

    private suspend fun runQueueLoop() {
        while (true) {
            val state = _uiState.value
            if (state.unfollowedCount >= state.maxPerSession) {
                _uiState.update {
                    it.copy(
                        step = UnfollowStep.SESSION_LIMIT_REACHED,
                        currentUsername = null,
                        cooldownSecondsLeft = 0,
                    )
                }
                return
            }

            val target = state.remainingQueue.firstOrNull()
            if (target == null) {
                _uiState.update {
                    it.copy(
                        step = UnfollowStep.COMPLETED,
                        currentUsername = null,
                        cooldownSecondsLeft = 0,
                    )
                }
                return
            }

            if (!isActiveProfileLoggedIn()) {
                _uiState.update {
                    it.copy(isLoggedIn = false, step = UnfollowStep.LOGIN_REQUIRED, currentUsername = null)
                }
                return
            }

            _uiState.update { it.copy(currentUsername = target, cooldownSecondsLeft = 0) }
            val isCancelRequestsMode = state.queueMode == QueueMode.CANCEL_REQUESTS

            if (isCancelRequestsMode || useDirectProfileFallback) {
                val profileUrl = InstagramAuthHelper.buildProfileUrl(target)
                if (profileUrl == null) {
                    recordOutcome(
                        username = target,
                        outcome = UnfollowOutcome.SKIPPED_NOT_FOUND,
                        reason = getString(R.string.reason_not_found),
                        removeFromSavedDiff = true,
                        markDisabled = false,
                    )
                    humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                    continue
                }
                DebugLogger.log(
                    DebugTag.QUEUE,
                    if (isCancelRequestsMode) {
                        "Cancel request mode: opening $profileUrl"
                    } else {
                        "Direct profile mode (tablet/desktop): opening $profileUrl"
                    },
                )
                _uiState.update { it.copy(step = UnfollowStep.OPENING_USER_PROFILE) }
                withContext(Dispatchers.Main.immediate) {
                    webViewRef?.get()?.loadUrl(profileUrl)
                }
                humanDelay(2_100L, 3_600L)
            } else {
                val listState = ensureFollowingListOpen()
                if (listState == FollowingListState.ABORT) {
                    // ensureFollowingListOpen already transitioned state (blocked / login / paused)
                    return
                }

                if (listState == FollowingListState.FALLBACK_DIRECT_PROFILE) {
                    useDirectProfileFallback = true
                    val profileUrl = InstagramAuthHelper.buildProfileUrl(target)
                    if (profileUrl == null) {
                        recordOutcome(
                            username = target,
                            outcome = UnfollowOutcome.SKIPPED_NOT_FOUND,
                            reason = getString(R.string.reason_not_found),
                            removeFromSavedDiff = true,
                            markDisabled = false,
                        )
                        humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                        continue
                    }
                    DebugLogger.log(
                        DebugTag.QUEUE,
                        "Following dialog unavailable — switching to direct profile mode for $profileUrl",
                    )
                    _uiState.update { it.copy(step = UnfollowStep.OPENING_USER_PROFILE) }
                    withContext(Dispatchers.Main.immediate) {
                        webViewRef?.get()?.loadUrl(profileUrl)
                    }
                    humanDelay(2_100L, 3_600L)
                } else {
                    // Step: Search username character by character with human jitter
                    _uiState.update { it.copy(step = UnfollowStep.SEARCHING_USER) }
                    evaluateJs(InstagramDomScripts.setSearchTextJs(""))
                    humanDelay(UnfollowConfig.MICRO_DELAY_MIN_MS, UnfollowConfig.MICRO_DELAY_MAX_MS)

                    typeUsernameHumanly(target)
                    humanDelay(UnfollowConfig.SEARCH_SETTLE_MIN_MS, UnfollowConfig.SEARCH_SETTLE_MAX_MS)

                    val matchResult = pollSearchMatch(target)
                    if (matchResult == "BLOCKED") {
                        triggerActionBlocked(getString(R.string.action_blocked_desc))
                        return
                    }

                    if (matchResult == "NOT_FOUND") {
                        val profileUrl = InstagramAuthHelper.buildProfileUrl(target)
                        if (profileUrl == null) {
                            recordOutcome(
                                username = target,
                                outcome = UnfollowOutcome.SKIPPED_NOT_FOUND,
                                reason = getString(R.string.reason_not_found),
                                removeFromSavedDiff = true,
                                markDisabled = false,
                            )
                            evaluateJs(InstagramDomScripts.setSearchTextJs(""))
                            humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                            continue
                        }
                        DebugLogger.log(
                            DebugTag.QUEUE,
                            "@$target not found in Following search — opening $profileUrl to verify",
                        )
                        _uiState.update { it.copy(step = UnfollowStep.OPENING_USER_PROFILE) }
                        withContext(Dispatchers.Main.immediate) {
                            webViewRef?.get()?.loadUrl(profileUrl)
                        }
                        humanDelay(2_000L, 3_600L)
                    } else if (matchResult != "FOUND") {
                        recordOutcome(
                            username = target,
                            outcome = UnfollowOutcome.SKIPPED_TIMEOUT,
                            reason = getString(R.string.reason_timeout),
                            removeFromSavedDiff = false,
                        )
                        evaluateJs(InstagramDomScripts.setSearchTextJs(""))
                        humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                        continue
                    } else {
                        // Small human-like scroll nudge before tapping match
                        evaluateJs(InstagramDomScripts.scrollSlightlyJs(Random.nextInt(12, 65)))
                        humanDelay(450L, 1_100L)

                        // Step: Open matched profile
                        _uiState.update { it.copy(step = UnfollowStep.OPENING_USER_PROFILE) }
                        val clickedMatch = evaluateJs(InstagramDomScripts.clickSearchMatchJs(target))
                        if (clickedMatch != "CLICKED") {
                            recordOutcome(
                                username = target,
                                outcome = UnfollowOutcome.SKIPPED_TIMEOUT,
                                reason = getString(R.string.reason_timeout),
                                removeFromSavedDiff = false,
                            )
                            humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                            continue
                        }

                        humanDelay(1_900L, 3_400L)
                    }
                }
            }

            val profileState = pollProfileAction()
            when (profileState) {
                "BLOCKED" -> {
                    triggerActionBlocked(getString(R.string.action_blocked_desc))
                    return
                }
                "UNAVAILABLE" -> {
                    recordOutcome(
                        username = target,
                        outcome = UnfollowOutcome.SKIPPED_NOT_FOUND,
                        reason = getString(R.string.reason_not_found_saved),
                        removeFromSavedDiff = true,
                        markDisabled = true,
                    )
                    if (!isCancelRequestsMode) returnToFollowingList()
                    humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                    continue
                }
                "NOT_FOLLOWING" -> {
                    recordOutcome(
                        username = target,
                        outcome = UnfollowOutcome.SKIPPED_ALREADY_UNFOLLOWED,
                        reason = if (isCancelRequestsMode) {
                            getString(R.string.reason_request_already_cancelled)
                        } else {
                            getString(R.string.reason_already_unfollowed)
                        },
                        removeFromSavedDiff = true,
                    )
                    if (!isCancelRequestsMode) returnToFollowingList()
                    humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                    continue
                }
                "FOLLOWING" -> {
                    if (isCancelRequestsMode) {
                        recordOutcome(
                            username = target,
                            outcome = UnfollowOutcome.SKIPPED_ALREADY_UNFOLLOWED,
                            reason = getString(R.string.reason_request_already_accepted),
                            removeFromSavedDiff = true,
                        )
                        humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                        continue
                    }
                }
                "REQUESTED" -> {
                    // Proceed to unfollow / cancel request
                }
                else -> {
                    recordOutcome(
                        username = target,
                        outcome = UnfollowOutcome.SKIPPED_TIMEOUT,
                        reason = getString(R.string.reason_timeout),
                        removeFromSavedDiff = false,
                    )
                    if (!isCancelRequestsMode) returnToFollowingList()
                    humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                    continue
                }
            }

            // Step: Tap Following / Requested button
            _uiState.update { it.copy(step = UnfollowStep.CLICKING_FOLLOWING) }
            humanDelay(UnfollowConfig.MICRO_DELAY_MIN_MS, UnfollowConfig.MICRO_DELAY_MAX_MS)
            val clickedFollowing = evaluateJs(InstagramDomScripts.clickFollowingButtonJs())
            if (clickedFollowing != "CLICKED") {
                recordOutcome(
                    username = target,
                    outcome = UnfollowOutcome.SKIPPED_TIMEOUT,
                    reason = getString(R.string.reason_timeout),
                    removeFromSavedDiff = false,
                )
                if (!isCancelRequestsMode) returnToFollowingList()
                humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                continue
            }

            // Step: Confirm Unfollow (handles both 1-step sheets and 2-step private profile popups)
            _uiState.update { it.copy(step = UnfollowStep.CONFIRMING_UNFOLLOW) }
            humanDelay(1_000L, 1_900L)
            val confirmOutcome = confirmUnfollowAndVerify()
            when (confirmOutcome) {
                "BLOCKED" -> {
                    triggerActionBlocked(getString(R.string.action_blocked_desc))
                    return
                }
                "CONFIRMED" -> {
                    // Verified Follow state on profile page
                }
                else -> {
                    if (checkStatusForBlockOrLogin()) return
                    recordOutcome(
                        username = target,
                        outcome = UnfollowOutcome.SKIPPED_TIMEOUT,
                        reason = getString(R.string.reason_timeout),
                        removeFromSavedDiff = false,
                    )
                    if (!isCancelRequestsMode) returnToFollowingList()
                    humanDelay(UnfollowConfig.SHORT_PAUSE_MIN_MS, UnfollowConfig.SHORT_PAUSE_MAX_MS)
                    continue
                }
            }

            humanDelay(800L, 1_500L)
            if (checkStatusForBlockOrLogin()) return

            // Record successful unfollow / cancelled request and remove from saved list
            recordOutcome(
                username = target,
                outcome = UnfollowOutcome.UNFOLLOWED,
                reason = if (isCancelRequestsMode) {
                    getString(R.string.reason_request_cancelled)
                } else {
                    getString(R.string.reason_unfollowed)
                },
                removeFromSavedDiff = true,
            )

            // Step: Return back to Following list (not needed when directly visiting pending requests)
            if (!isCancelRequestsMode) {
                returnToFollowingList()
            }

            val updated = _uiState.value
            if (updated.unfollowedCount >= updated.maxPerSession) {
                _uiState.update {
                    it.copy(
                        step = UnfollowStep.SESSION_LIMIT_REACHED,
                        currentUsername = null,
                        cooldownSecondsLeft = 0,
                    )
                }
                return
            }

            if (updated.remainingQueue.isEmpty()) {
                _uiState.update {
                    it.copy(
                        step = UnfollowStep.COMPLETED,
                        currentUsername = null,
                        cooldownSecondsLeft = 0,
                    )
                }
                return
            }

            // Step: Randomized 8–20s human cooldown before next account
            runCooldownCountdown()
        }
    }

    private suspend fun ensureFollowingListOpen(): FollowingListState {
        var sawOwnProfile = false
        for (attempt in 0 until 4) {
            captureOwnUsernameIfMissing()
            val status = readPageStatus()
            if (status.blocked || InstagramAuthHelper.isCheckpointOrChallengeUrl(_uiState.value.currentUrl)) {
                triggerActionBlocked(getString(R.string.action_blocked_desc))
                return FollowingListState.ABORT
            }
            if (status.loginWall || !isActiveProfileLoggedIn()) {
                _uiState.update {
                    it.copy(isLoggedIn = false, step = UnfollowStep.LOGIN_REQUIRED, currentUsername = null)
                }
                return FollowingListState.ABORT
            }

            evaluateJs(InstagramDomScripts.dismissPopupsJs())

            if (status.followingOpen) {
                return FollowingListState.OPEN
            }
            if (status.onProfile) {
                sawOwnProfile = true
            }

            if (status.onOtherUser) {
                DebugLogger.log(
                    DebugTag.QUEUE,
                    "Detected another user's page (${_uiState.value.currentUrl}) — navigating back to own profile",
                )
            }

            if (!status.onProfile && attempt == 0) {
                _uiState.update { it.copy(step = UnfollowStep.OPENING_INSTAGRAM) }
                val currentUrl = _uiState.value.currentUrl
                if (!InstagramAuthHelper.isAllowedUrl(currentUrl)) {
                    withContext(Dispatchers.Main.immediate) {
                        webViewRef?.get()?.loadUrl(UnfollowConfig.INSTAGRAM_HOME_URL)
                    }
                    humanDelay(2_400L, 3_600L)
                }
            }

            if (!status.onProfile) {
                val ownUrl = ownUsername?.let { InstagramAuthHelper.buildProfileUrl(it) }
                _uiState.update { it.copy(step = UnfollowStep.OPENING_PROFILE) }
                if (ownUrl != null) {
                    DebugLogger.log(DebugTag.QUEUE, "Opening own profile: $ownUrl")
                    withContext(Dispatchers.Main.immediate) {
                        webViewRef?.get()?.loadUrl(ownUrl)
                    }
                    humanDelay(2_200L, 3_500L)
                } else {
                    val profileClick = evaluateJs(InstagramDomScripts.openProfileTabJs())
                    if (profileClick == "CLICKED") {
                        humanDelay(2_200L, 3_500L)
                    } else {
                        withContext(Dispatchers.Main.immediate) {
                            webViewRef?.get()?.loadUrl(UnfollowConfig.INSTAGRAM_HOME_URL)
                        }
                        humanDelay(2_400L, 3_500L)
                        continue
                    }
                }
                captureOwnUsernameIfMissing()
                val postNavStatus = readPageStatus()
                if (postNavStatus.followingOpen) return FollowingListState.OPEN
                if (postNavStatus.onProfile) {
                    sawOwnProfile = true
                } else {
                    continue
                }
            }

            _uiState.update { it.copy(step = UnfollowStep.OPENING_FOLLOWING) }
            val followingClick = evaluateJs(InstagramDomScripts.openFollowingListJs(ownUsername))
            DebugLogger.log(DebugTag.QUEUE, "openFollowingListJs -> $followingClick (attempt ${attempt + 1})")
            if (followingClick == "CLICKED") {
                repeat(5) {
                    humanDelay(800L, 1_150L)
                    captureOwnUsernameIfMissing()
                    val afterStatus = readPageStatus()
                    if (afterStatus.blocked || InstagramAuthHelper.isCheckpointOrChallengeUrl(_uiState.value.currentUrl)) {
                        triggerActionBlocked(getString(R.string.action_blocked_desc))
                        return FollowingListState.ABORT
                    }
                    if (afterStatus.loginWall || !isActiveProfileLoggedIn()) {
                        _uiState.update {
                            it.copy(isLoggedIn = false, step = UnfollowStep.LOGIN_REQUIRED, currentUsername = null)
                        }
                        return FollowingListState.ABORT
                    }
                    if (afterStatus.followingOpen) {
                        DebugLogger.log(DebugTag.QUEUE, "Following dialog ready with search input")
                        return FollowingListState.OPEN
                    }
                }
                DebugLogger.log(DebugTag.QUEUE, "Clicked Following stat, but search input did not appear")
            } else {
                humanDelay(1_400L, 2_200L)
            }
        }

        if (sawOwnProfile && isActiveProfileLoggedIn()) {
            DebugLogger.log(
                DebugTag.QUEUE,
                "Could not open Following dialog on own profile — falling back to direct profile URLs",
            )
            return FollowingListState.FALLBACK_DIRECT_PROFILE
        }

        _uiState.update {
            it.copy(
                step = UnfollowStep.PAUSED,
                statusDetail = getString(R.string.reason_timeout),
            )
        }
        return FollowingListState.ABORT
    }

    private suspend fun typeUsernameHumanly(username: String) {
        val builder = StringBuilder()
        for (ch in username) {
            builder.append(ch)
            evaluateJs(InstagramDomScripts.setSearchTextJs(builder.toString()))
            humanDelay(UnfollowConfig.KEYSTROKE_MIN_MS, UnfollowConfig.KEYSTROKE_MAX_MS)
        }
    }

    private suspend fun pollSearchMatch(username: String): String {
        var sawList = false
        repeat(5) {
            if (readPageStatus().blocked) return "BLOCKED"
            when (evaluateJs(InstagramDomScripts.findSearchMatchJs(username))) {
                "FOUND" -> return "FOUND"
                "NOT_FOUND" -> return "NOT_FOUND"
                "LOADING" -> {
                    sawList = true
                    humanDelay(900L, 1_300L)
                }
                else -> humanDelay(800L, 1_200L)
            }
        }
        return if (sawList) "NOT_FOUND" else "TIMEOUT"
    }

    private suspend fun pollProfileAction(): String {
        repeat(6) {
            val result = evaluateJs(InstagramDomScripts.inspectProfileActionJs())
            when (result) {
                "BLOCKED", "UNAVAILABLE", "FOLLOWING", "REQUESTED", "NOT_FOLLOWING" -> return result
                else -> humanDelay(950L, 1_450L)
            }
        }
        return "TIMEOUT"
    }

    /**
     * Handles both single-step action sheets and two-step private-profile confirmation popups
     * ("Unfollow @user? If you change your mind, you'll have to request to follow again.").
     * Only returns CONFIRMED after the profile button flips to Follow / NOT_FOLLOWING.
     */
    private suspend fun confirmUnfollowAndVerify(): String {
        var clickedCount = 0
        repeat(6) {
            val profileBefore = evaluateJs(InstagramDomScripts.inspectProfileActionJs())
            if (profileBefore == "BLOCKED") return "BLOCKED"
            if (profileBefore == "NOT_FOLLOWING" && clickedCount > 0) return "CONFIRMED"

            if (clickedCount < 2) {
                val clickResult = evaluateJs(InstagramDomScripts.clickConfirmUnfollowJs())
                if (clickResult == "CLICKED") {
                    clickedCount++
                    humanDelay(1_100L, 1_900L)
                    val afterClick = evaluateJs(InstagramDomScripts.inspectProfileActionJs())
                    if (afterClick == "BLOCKED") return "BLOCKED"
                    if (afterClick == "NOT_FOLLOWING") return "CONFIRMED"
                    return@repeat
                }
            }

            humanDelay(800L, 1_300L)
        }
        return if (clickedCount > 0) {
            when (evaluateJs(InstagramDomScripts.inspectProfileActionJs())) {
                "BLOCKED" -> "BLOCKED"
                "NOT_FOLLOWING" -> "CONFIRMED"
                else -> "TIMEOUT"
            }
        } else {
            "TIMEOUT"
        }
    }

    private suspend fun returnToFollowingList() {
        if (useDirectProfileFallback) {
            return
        }
        _uiState.update { it.copy(step = UnfollowStep.RETURNING_TO_LIST) }
        val jsBackResult = evaluateJs(
            """
            (function() {
              try {
                if (window.history && window.history.length > 1) {
                  window.history.back();
                  return 'OK';
                }
                return 'EMPTY';
              } catch (e) {
                return 'ERROR';
              }
            })();
            """.trimIndent(),
        )
        val wentBack = if (jsBackResult == "OK") {
            DebugLogger.log(DebugTag.QUEUE, "Navigating back via history.back() from profile")
            true
        } else {
            withContext(Dispatchers.Main.immediate) {
                val wv = webViewRef?.get()
                if (wv?.canGoBack() == true) {
                    DebugLogger.log(DebugTag.QUEUE, "Navigating back via WebView.goBack() (js=$jsBackResult)")
                    wv.goBack()
                    true
                } else {
                    false
                }
            }
        }
        if (wentBack) {
            humanDelay(1_400L, 2_200L)
            val status = readPageStatus()
            DebugLogger.log(
                DebugTag.QUEUE,
                "Returned to ${_uiState.value.currentUrl} (followingOpen=${status.followingOpen}, onProfile=${status.onProfile})",
            )
            if (status.followingOpen) {
                evaluateJs(InstagramDomScripts.setSearchTextJs(""))
            }
            return
        }
        val ownProfileUrl = ownUsername?.let { InstagramAuthHelper.buildProfileUrl(it) }
        if (ownProfileUrl != null) {
            DebugLogger.log(DebugTag.QUEUE, "No back history — opening own profile: $ownProfileUrl")
            withContext(Dispatchers.Main.immediate) {
                webViewRef?.get()?.loadUrl(ownProfileUrl)
            }
            humanDelay(1_800L, 2_800L)
        }
    }

    private suspend fun runCooldownCountdown() {
        val range = UnfollowConfig.cooldownRangeSec(_uiState.value.cooldownBaseSeconds)
        val totalSec = Random.nextInt(range.first, range.last + 1).coerceAtLeast(1)
        DebugLogger.log(
            DebugTag.QUEUE,
            "Cooldown ${totalSec}s (target ${_uiState.value.cooldownBaseSeconds}s, range ${range.first}-${range.last}s)",
        )
        _uiState.update {
            it.copy(
                step = UnfollowStep.WAITING_COOLDOWN,
                cooldownTotalSeconds = totalSec,
                cooldownSecondsLeft = totalSec,
            )
        }
        for (secLeft in totalSec downTo 1) {
            _uiState.update { it.copy(cooldownSecondsLeft = secLeft) }
            delay(1_000L)
        }
        _uiState.update { it.copy(cooldownSecondsLeft = 0) }
    }

    private suspend fun checkStatusForBlockOrLogin(): Boolean {
        val status = readPageStatus()
        if (status.blocked || InstagramAuthHelper.isCheckpointOrChallengeUrl(_uiState.value.currentUrl)) {
            triggerActionBlocked(getString(R.string.action_blocked_desc))
            return true
        }
        if (status.loginWall || !isActiveProfileLoggedIn()) {
            _uiState.update {
                it.copy(isLoggedIn = false, step = UnfollowStep.LOGIN_REQUIRED, currentUsername = null)
            }
            return true
        }
        return false
    }

    private fun triggerActionBlocked(detail: String) {
        DebugLogger.log(DebugTag.ERROR, "Action blocked / checkpoint detected: $detail")
        loopJob?.cancel()
        loopJob = null
        _uiState.update {
            it.copy(
                step = UnfollowStep.ACTION_BLOCKED,
                statusDetail = detail,
                cooldownSecondsLeft = 0,
            )
        }
    }

    private fun recordOutcome(
        username: String,
        outcome: UnfollowOutcome,
        reason: String,
        removeFromSavedDiff: Boolean,
        markDisabled: Boolean = false,
    ) {
        DebugLogger.log(DebugTag.QUEUE, "@$username -> ${outcome.name} ($reason)")
        val entry = UnfollowLogEntry(
            username = username,
            outcome = outcome,
            reason = reason,
            timestampMs = System.currentTimeMillis(),
        )
        if (removeFromSavedDiff) {
            onRemoveFromMainDiff?.invoke(username)
        }
        if (markDisabled) {
            onSaveDisabledAccount?.invoke(username)
        }
        _uiState.update { state ->
            val updatedLog = listOf(entry) + state.activityLog
            cacheRepository.saveActivityLog(updatedLog)
            val nextQueue = state.remainingQueue.filterNot { it.equals(username, ignoreCase = true) }
            state.copy(
                remainingQueue = nextQueue,
                unfollowedCount = if (outcome == UnfollowOutcome.UNFOLLOWED) {
                    state.unfollowedCount + 1
                } else {
                    state.unfollowedCount
                },
                skippedCount = if (outcome != UnfollowOutcome.UNFOLLOWED) {
                    state.skippedCount + 1
                } else {
                    state.skippedCount
                },
                activityLog = updatedLog,
            )
        }
    }

    private suspend fun captureOwnUsernameIfMissing() {
        if (!ownUsername.isNullOrBlank()) return
        val targetProfileId = _uiState.value.activeProfileId
        val detected = evaluateJs(InstagramDomScripts.detectOwnUsernameJs())?.trim().orEmpty()
        if (targetProfileId != _uiState.value.activeProfileId) return
        if (com.insta.fellow.logic.FollowsLogic.isValidUsername(detected)) {
            val normalized = detected.lowercase()
            ownUsername = normalized
            val autoSaved = cacheRepository.saveDetectedHandleIfUnset(targetProfileId, normalized)
            _uiState.update { state ->
                if (state.activeProfileId != targetProfileId) {
                    state
                } else {
                    state.copy(
                        detectedOwnUsername = normalized,
                        activeProfileName = autoSaved?.labelWithHandle ?: state.activeProfileName,
                        expectedProfileHandle = autoSaved?.handle ?: state.expectedProfileHandle,
                    )
                }
            }
            DebugLogger.log(
                DebugTag.AUTH,
                "Detected own profile handle: @$normalized${if (autoSaved != null) " (saved to profile)" else ""}",
            )
        }
    }

    private suspend fun readPageStatus(): PageStatus {
        val raw = evaluateJs(InstagramDomScripts.detectPageStatusJs(ownUsername)) ?: return PageStatus()
        return runCatching {
            val obj = Json.parseToJsonElement(raw) as? JsonObject ?: return PageStatus()
            PageStatus(
                blocked = (obj["blocked"] as? JsonPrimitive)?.booleanOrNull ?: false,
                loginWall = (obj["loginWall"] as? JsonPrimitive)?.booleanOrNull ?: false,
                unavailable = (obj["unavailable"] as? JsonPrimitive)?.booleanOrNull ?: false,
                followingOpen = (obj["followingOpen"] as? JsonPrimitive)?.booleanOrNull ?: false,
                onProfile = (obj["onProfile"] as? JsonPrimitive)?.booleanOrNull ?: false,
                onOtherUser = (obj["onOtherUser"] as? JsonPrimitive)?.booleanOrNull ?: false,
            )
        }.getOrDefault(PageStatus())
    }

    private suspend fun evaluateJs(script: String): String? = withContext(Dispatchers.Main.immediate) {
        val wv = webViewRef?.get() ?: return@withContext null
        suspendCancellableCoroutine { cont ->
            wv.evaluateJavascript(script) { rawResult ->
                if (!cont.isActive) return@evaluateJavascript
                val decoded = decodeJsResult(rawResult)
                cont.resume(decoded)
            }
        }
    }

    private fun decodeJsResult(raw: String?): String? {
        if (raw == null || raw == "null") return null
        return runCatching {
            val parsed = Json.parseToJsonElement(raw)
            (parsed as? JsonPrimitive)?.contentOrNull ?: raw
        }.getOrDefault(raw)
    }

    private suspend fun humanDelay(minMs: Long, maxMs: Long) {
        val delayMs = if (maxMs <= minMs) minMs else Random.nextLong(minMs, maxMs + 1L)
        delay(delayMs)
    }

    private fun syncNotificationService(state: UnfollowUiState) {
        val active = state.isRunning || state.isPausedOrInterrupted
        val app = getApplication<Application>()
        if (!active) {
            UnfollowQueueController.clear()
            if (queueServiceStarted) {
                queueServiceStarted = false
                UnfollowQueueService.stop(app)
            }
            return
        }

        val target = state.currentUsername.orEmpty()
        val statusText = when (state.step) {
            UnfollowStep.OPENING_INSTAGRAM -> getString(R.string.step_opening_instagram)
            UnfollowStep.OPENING_PROFILE -> getString(R.string.step_opening_profile)
            UnfollowStep.OPENING_FOLLOWING -> getString(R.string.step_opening_following)
            UnfollowStep.SEARCHING_USER -> getString(R.string.step_searching_user, target)
            UnfollowStep.OPENING_USER_PROFILE -> getString(R.string.step_opening_user_profile, target)
            UnfollowStep.CLICKING_FOLLOWING -> getString(R.string.step_clicking_following)
            UnfollowStep.CONFIRMING_UNFOLLOW -> getString(R.string.step_confirming_unfollow)
            UnfollowStep.RETURNING_TO_LIST -> getString(R.string.step_returning_to_list)
            UnfollowStep.WAITING_COOLDOWN -> getString(R.string.step_waiting_cooldown, state.cooldownSecondsLeft)
            UnfollowStep.PAUSED -> state.statusDetail ?: getString(R.string.step_paused)
            UnfollowStep.ACTION_BLOCKED -> getString(R.string.step_action_blocked)
            else -> ""
        }

        UnfollowQueueController.updateSnapshot(
            QueueNotificationSnapshot(
                active = true,
                isRunning = state.isRunning,
                isPaused = state.step == UnfollowStep.PAUSED,
                isActionBlocked = state.step == UnfollowStep.ACTION_BLOCKED,
                currentUsername = state.currentUsername,
                statusText = statusText,
                unfollowedCount = state.unfollowedCount,
                maxPerSession = state.maxPerSession,
                skippedCount = state.skippedCount,
                remainingCount = state.remainingQueue.size,
                cooldownSecondsLeft = state.cooldownSecondsLeft,
                cooldownTotalSeconds = state.cooldownTotalSeconds,
            ),
        )

        if (!queueServiceStarted && state.isRunning) {
            queueServiceStarted = true
            UnfollowQueueService.start(app)
        }
    }

    private fun getString(resId: Int, vararg formatArgs: Any): String {
        val app = getApplication<Application>()
        return if (formatArgs.isEmpty()) app.getString(resId) else app.getString(resId, *formatArgs)
    }

    override fun onCleared() {
        loopJob?.cancel()
        UnfollowQueueController.clear()
        if (queueServiceStarted) {
            queueServiceStarted = false
            UnfollowQueueService.stop(getApplication())
        }
        webViewRef = null
        super.onCleared()
    }

    private enum class FollowingListState {
        OPEN,
        FALLBACK_DIRECT_PROFILE,
        ABORT,
    }

    private data class PageStatus(
        val blocked: Boolean = false,
        val loginWall: Boolean = false,
        val unavailable: Boolean = false,
        val followingOpen: Boolean = false,
        val onProfile: Boolean = false,
        val onOtherUser: Boolean = false,
    )
}

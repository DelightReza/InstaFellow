package com.insta.fellow.ui.unfollow

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import androidx.core.net.toUri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.insta.fellow.R
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import com.insta.fellow.ui.debug.DebugLogSheet
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.unfollow.ExportDownloadHelper
import com.insta.fellow.unfollow.ExportDownloadResult
import com.insta.fellow.unfollow.InstagramAuthHelper
import com.insta.fellow.unfollow.QueueMode
import com.insta.fellow.unfollow.UnfollowConfig
import com.insta.fellow.unfollow.UnfollowStep
import com.insta.fellow.unfollow.UnfollowViewModel
import com.insta.fellow.unfollow.WebProfileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnfollowBrowserScreen(
    viewModel: UnfollowViewModel,
    queue: List<String>,
    queueMode: QueueMode = QueueMode.UNFOLLOW,
    standaloneWebMode: Boolean,
    requestExportMode: Boolean = false,
    isInPipMode: Boolean = false,
    canEnterPip: Boolean = false,
    onEnterPip: () -> Unit = {},
    onWebViewSizeChanged: (Int, Int) -> Unit = { _, _ -> },
    onRemoveAccountFromDiff: (String) -> Unit,
    onMarkDisabledAccount: (String) -> Unit = {},
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = MaterialTheme.colorScheme

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Always start/resume the queue even if notification permission is denied
        viewModel.startOrResumeQueue()
    }

    val startOrResumeWithNotificationPermission: () -> Unit = {
        val needsPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPrompt) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOrResumeQueue()
        }
    }

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showDebugSheet by remember { mutableStateOf(false) }
    var showQueuePanel by remember(standaloneWebMode, queue.isNotEmpty()) {
        mutableStateOf(!standaloneWebMode && queue.isNotEmpty())
    }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var activePopupDialog by remember { mutableStateOf<Dialog?>(null) }
    var activePopupWebView by remember { mutableStateOf<WebView?>(null) }
    var normalWebWidthPx by remember { mutableIntStateOf(0) }
    var normalWebHeightPx by remember { mutableIntStateOf(0) }
    var pipBoxWidthPx by remember { mutableIntStateOf(0) }
    var pipBoxHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val uiScope = rememberCoroutineScope()
    val closePopupCd = stringResource(R.string.cd_close_popup)

    val openInExternalBrowser: (String) -> Unit = { targetUrl ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, targetUrl.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val startSafeDownload: (String, String, String, String, String?) -> Unit =
        { url, userAgent, contentDisposition, mimetype, referer ->
            DebugLogger.log(
                DebugTag.WEB,
                "Download requested: ${InstagramAuthHelper.formatDisplayUrl(url)} (mime=$mimetype)",
            )
            val appContext = context.applicationContext
            val webProfileName = state.webProfileName
            uiScope.launch {
                val safeLabel = ExportDownloadHelper.sanitizeDownloadFileName(
                    ExportDownloadHelper.extractFileNameFromDisposition(contentDisposition)
                        ?: url.substringBefore('?').substringAfterLast('/'),
                )
                snackbarHostState.showSnackbar(
                    message = appContext.getString(R.string.msg_download_started, safeLabel),
                    duration = SnackbarDuration.Short,
                )
                val outcome = withContext(Dispatchers.IO) {
                    ExportDownloadHelper.downloadExport(
                        context = appContext,
                        initialUrl = url,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        listenerMimeType = mimetype,
                        initialReferer = referer,
                        webProfileName = webProfileName,
                    )
                }
                when (outcome) {
                    is ExportDownloadResult.Success -> {
                        val msgRes = if (outcome.savedToPublicDownloads) {
                            R.string.msg_download_complete
                        } else {
                            R.string.msg_download_complete_app_dir
                        }
                        snackbarHostState.showSnackbar(
                            message = appContext.getString(msgRes, outcome.fileName),
                            duration = SnackbarDuration.Long,
                        )
                    }
                    is ExportDownloadResult.Blocked -> {
                        viewModel.emitBlockedUrlMessage(outcome.url)
                    }
                    is ExportDownloadResult.BlobUnsupported -> {
                        snackbarHostState.showSnackbar(
                            message = appContext.getString(R.string.msg_download_blob_unsupported),
                            duration = SnackbarDuration.Long,
                        )
                    }
                    is ExportDownloadResult.NotAZip -> {
                        val action = snackbarHostState.showSnackbar(
                            message = appContext.getString(R.string.msg_download_not_zip),
                            actionLabel = appContext.getString(R.string.action_open_in_browser),
                            duration = SnackbarDuration.Long,
                        )
                        if (action == SnackbarResult.ActionPerformed) {
                            openInExternalBrowser(outcome.urlForBrowser)
                        }
                    }
                    is ExportDownloadResult.Failed -> {
                        val action = snackbarHostState.showSnackbar(
                            message = appContext.getString(R.string.msg_download_failed_reason, outcome.detail),
                            actionLabel = appContext.getString(R.string.action_open_in_browser),
                            duration = SnackbarDuration.Long,
                        )
                        if (action == SnackbarResult.ActionPerformed) {
                            openInExternalBrowser(outcome.urlForBrowser)
                        }
                    }
                }
            }
        }

    LaunchedEffect(queueMode, queue) {
        viewModel.setQueueMode(queueMode)
        viewModel.syncQueue(queue)
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Keep screen awake while the automated unfollow loop is actively running
    DisposableEffect(state.isRunning, context) {
        val window = (context as? Activity)?.window
        if (state.isRunning) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val handleCloseRequested: () -> Unit = {
        if (state.isRunning) {
            showLeaveDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(onBack = handleCloseRequested)

    DisposableEffect(state.webProfileName) {
        onDispose {
            runCatching { WebProfileHelper.getCookieManager(state.webProfileName).flush() }
            runCatching { activePopupDialog?.dismiss() }
            activePopupDialog = null
            activePopupWebView?.apply {
                stopLoading()
                destroy()
            }
            activePopupWebView = null
            viewModel.detachWebView()
            webViewInstance?.apply {
                stopLoading()
                destroy()
            }
            webViewInstance = null
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = if (isInPipMode) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        snackbarHost = {
            if (!isInPipMode) {
                SnackbarHost(hostState = snackbarHostState)
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!isInPipMode) {
                // Chrome-style browser top toolbar (hold omnibox 3s for debug logs)
                ChromeBrowserToolbar(
                    displayUrl = InstagramAuthHelper.formatDisplayUrl(state.currentUrl),
                    isLoggedIn = state.isLoggedIn,
                    isLoading = state.isPageLoading,
                    loadProgress = state.loadProgress,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    hasQueue = state.remainingQueue.isNotEmpty() || state.isRunning,
                    showQueuePanel = showQueuePanel,
                    canEnterPip = canEnterPip,
                    onEnterPip = onEnterPip,
                    onToggleQueuePanel = { showQueuePanel = !showQueuePanel },
                    onClose = handleCloseRequested,
                    onBack = { viewModel.browserGoBack() },
                    onForward = { viewModel.browserGoForward() },
                    onReload = { viewModel.browserReload() },
                    onHome = { viewModel.browserGoHome() },
                    onLogoutClick = { showLogoutDialog = true },
                    onDebugHoldTriggered = { showDebugSheet = true },
                )
            }

            // Embedded Chrome-configured Instagram WebView (kept inside a stable Box so PiP never recreates it).
            // In PiP mode, keep the WebView's real phone-width layout size and scale it to fit inside the PiP box
            // so Instagram pages, dialogs, and buttons stay fully visible instead of cropping.
            val shouldScaleForPip = isInPipMode &&
                normalWebWidthPx > 0 &&
                normalWebHeightPx > 0 &&
                pipBoxWidthPx > 0 &&
                pipBoxHeightPx > 0
            val pipScale = if (shouldScaleForPip) {
                minOf(
                    pipBoxWidthPx.toFloat() / normalWebWidthPx.toFloat(),
                    pipBoxHeightPx.toFloat() / normalWebHeightPx.toFloat(),
                ).coerceIn(0.05f, 1f)
            } else {
                1f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .onSizeChanged { size ->
                        if (size.width <= 0 || size.height <= 0) return@onSizeChanged
                        if (isInPipMode) {
                            pipBoxWidthPx = size.width
                            pipBoxHeightPx = size.height
                        } else {
                            normalWebWidthPx = size.width
                            normalWebHeightPx = size.height
                            onWebViewSizeChanged(size.width, size.height)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val webViewModifier = if (shouldScaleForPip) {
                    with(density) {
                        Modifier
                            .requiredSize(
                                width = normalWebWidthPx.toDp(),
                                height = normalWebHeightPx.toDp(),
                            )
                            .testTag("instagram_webview")
                    }
                } else {
                    Modifier
                        .fillMaxSize()
                        .testTag("instagram_webview")
                }

                AndroidView(
                    modifier = webViewModifier,
                    update = { webView ->
                        if (shouldScaleForPip) {
                            webView.pivotX = normalWebWidthPx / 2f
                            webView.pivotY = normalWebHeightPx / 2f
                            webView.scaleX = pipScale
                            webView.scaleY = pipScale
                        } else {
                            webView.scaleX = 1f
                            webView.scaleY = 1f
                        }
                    },
                    factory = { ctx ->
                        val chromeUserAgent = InstagramAuthHelper.getDeviceChromeUserAgent(ctx)
                        DebugLogger.log(DebugTag.AUTH, "Initializing WebView (UA aligned with device Chromium)")

                        WebView(ctx).apply {
                            WebProfileHelper.applyProfileToWebView(this, state.webProfileName)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                @Suppress("DEPRECATION")
                                databaseEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                setSupportMultipleWindows(true)
                                javaScriptCanOpenWindowsAutomatically = true
                                mediaPlaybackRequiresUserGesture = false
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = chromeUserAgent
                            }

                            val cookieManager = WebProfileHelper.getCookieManager(state.webProfileName)
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            setDownloadListener(
                                DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                    startSafeDownload(url, userAgent, contentDisposition, mimetype, this.url)
                                },
                            )

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    viewModel.onProgressChanged(newProgress)
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    viewModel.onPageTitleChanged(title.orEmpty())
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    DebugLogger.log(
                                        DebugTag.WEB,
                                        "Popup window requested (isDialog=$isDialog, userGesture=$isUserGesture)",
                                    )

                                    runCatching { activePopupDialog?.dismiss() }
                                    activePopupWebView?.apply {
                                        stopLoading()
                                        destroy()
                                    }

                                    val popupDialog = Dialog(
                                        context,
                                        android.R.style.Theme_DeviceDefault_Light_NoActionBar,
                                    )
                                    val popupWebView = WebView(context).apply {
                                        WebProfileHelper.applyProfileToWebView(this, state.webProfileName)
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            @Suppress("DEPRECATION")
                                            databaseEnabled = true
                                            useWideViewPort = true
                                            loadWithOverviewMode = true
                                            setSupportMultipleWindows(false)
                                            javaScriptCanOpenWindowsAutomatically = true
                                            allowFileAccess = false
                                            allowContentAccess = false
                                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            userAgentString = chromeUserAgent
                                        }
                                        cookieManager.setAcceptThirdPartyCookies(this, true)
                                        setDownloadListener { url, ua, disposition, mime, _ ->
                                            val popupReferer = this.url ?: view?.url
                                            startSafeDownload(url, ua, disposition, mime, popupReferer)
                                            popupDialog.dismiss()
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onCloseWindow(window: WebView?) {
                                                DebugLogger.log(DebugTag.WEB, "Popup window closed by page")
                                                popupDialog.dismiss()
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                v: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean {
                                                val targetUrl = request?.url?.toString() ?: return true
                                                return if (InstagramAuthHelper.isAllowedUrl(targetUrl)) {
                                                    false
                                                } else {
                                                    viewModel.emitBlockedUrlMessage(targetUrl)
                                                    true
                                                }
                                            }

                                            override fun onPageFinished(v: WebView?, url: String?) {
                                                cookieManager.flush()
                                                if (!url.isNullOrBlank()) {
                                                    DebugLogger.log(
                                                        DebugTag.WEB,
                                                        "Popup onPageFinished: ${InstagramAuthHelper.formatDisplayUrl(url)}",
                                                    )
                                                }
                                            }

                                            override fun onReceivedSslError(
                                                v: WebView?,
                                                handler: SslErrorHandler?,
                                                error: SslError?,
                                            ) {
                                                handler?.cancel()
                                                viewModel.emitSslErrorMessage(
                                                    "popup primaryError=${error?.primaryError}, url=${error?.url}",
                                                )
                                            }
                                        }
                                    }

                                    val closeSizePx = with(density) { 48.dp.roundToPx() }
                                    val marginPx = with(density) { 8.dp.roundToPx() }
                                    val container = FrameLayout(context).apply {
                                        fitsSystemWindows = true
                                        addView(popupWebView)
                                        addView(
                                            ImageButton(context).apply {
                                                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                                                contentDescription = closePopupCd
                                                background = ColorDrawable(Color.argb(180, 255, 255, 255))
                                                setOnClickListener { popupDialog.dismiss() }
                                            },
                                            FrameLayout.LayoutParams(closeSizePx, closeSizePx).apply {
                                                gravity = Gravity.TOP or Gravity.END
                                                topMargin = marginPx
                                                marginEnd = marginPx
                                            },
                                        )
                                    }

                                    popupDialog.setContentView(container)
                                    popupDialog.setOnDismissListener {
                                        cookieManager.flush()
                                        if (activePopupWebView === popupWebView) {
                                            activePopupWebView = null
                                            activePopupDialog = null
                                        }
                                        popupWebView.apply {
                                            stopLoading()
                                            destroy()
                                        }
                                    }
                                    activePopupDialog = popupDialog
                                    activePopupWebView = popupWebView
                                    popupDialog.show()

                                    transport.webView = popupWebView
                                    resultMsg.sendToTarget()
                                    return true
                                }

                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    val msg = consoleMessage ?: return false
                                    val text = msg.message().orEmpty()
                                    if ((msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR ||
                                            msg.messageLevel() == ConsoleMessage.MessageLevel.WARNING) &&
                                        !DebugLogger.isHarmlessBrowserNoise(text)
                                    ) {
                                        DebugLogger.log(
                                            DebugTag.JS,
                                            "${msg.messageLevel().name}: $text",
                                        )
                                    }
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val targetUrl = request?.url?.toString() ?: return true
                                    return if (InstagramAuthHelper.isAllowedUrl(targetUrl)) {
                                        false
                                    } else {
                                        viewModel.emitBlockedUrlMessage(targetUrl)
                                        true
                                    }
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?,
                                ) {
                                    cookieManager.flush()
                                    if (!url.isNullOrBlank()) {
                                        viewModel.onPageStarted(url)
                                    }
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean,
                                ) {
                                    cookieManager.flush()
                                    if (!url.isNullOrBlank()) {
                                        viewModel.onVisitedHistoryUpdated(url)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    cookieManager.flush()
                                    if (!url.isNullOrBlank()) {
                                        viewModel.onPageFinished(url)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        DebugLogger.log(
                                            DebugTag.ERROR,
                                            "WebView main-frame error ${error?.errorCode}: ${error?.description} (${request.url})",
                                        )
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        DebugLogger.log(
                                            DebugTag.ERROR,
                                            "HTTP ${errorResponse?.statusCode} on ${request.url}",
                                        )
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?,
                                ) {
                                    // Never bypass TLS certificate errors on login pages
                                    handler?.cancel()
                                    viewModel.emitSslErrorMessage("primaryError=${error?.primaryError}, url=${error?.url}")
                                }
                            }

                            viewModel.attachWebView(this, onRemoveAccountFromDiff, onMarkDisabledAccount)
                            webViewInstance = this

                            val initialUrl = if (requestExportMode &&
                                InstagramAuthHelper.isAllowedUrl(UnfollowConfig.INSTAGRAM_EXPORT_URL)
                            ) {
                                UnfollowConfig.INSTAGRAM_EXPORT_URL
                            } else {
                                UnfollowConfig.INSTAGRAM_HOME_URL
                            }
                            DebugLogger.log(
                                DebugTag.WEB,
                                "Initial load: $initialUrl (standalone=$standaloneWebMode, requestExport=$requestExportMode)",
                            )
                            loadUrl(initialUrl)
                        }
                    },
                )
            }

            if (isInPipMode) {
                CompactPipStatusPill(
                    currentUsername = state.currentUsername,
                    unfollowedCount = state.unfollowedCount,
                    maxPerSession = state.maxPerSession,
                    remainingCount = state.remainingQueue.size,
                    cooldownSecondsLeft = state.cooldownSecondsLeft,
                    isRunning = state.isRunning,
                    isPaused = state.step == UnfollowStep.PAUSED || state.step == UnfollowStep.ACTION_BLOCKED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }

            // Bottom unfollow control panel (hidden in PiP or standalone Web mode unless expanded)
            if (!isInPipMode && (showQueuePanel || state.isRunning)) {
                UnfollowControlSheet(
                    state = state,
                    onStartOrResume = startOrResumeWithNotificationPermission,
                    onPause = { viewModel.pauseQueue() },
                    onSkip = { viewModel.skipCurrentAccount() },
                    onStop = { viewModel.stopQueue() },
                    onDone = onNavigateBack,
                    onOpenLog = { viewModel.toggleActivityLog(true) },
                    onCooldownChanged = { seconds -> viewModel.setCooldownBaseSeconds(seconds) },
                    onMaxPerSessionChanged = { limit -> viewModel.setMaxPerSession(limit) },
                )
            }
        }
    }

    if (!isInPipMode && state.showActivityLog) {
        ActivityLogSheet(
            entries = state.activityLog,
            onClearLog = { viewModel.clearActivityLog() },
            onDismiss = { viewModel.toggleActivityLog(false) },
        )
    }

    if (!isInPipMode && showDebugSheet) {
        DebugLogSheet(
            isLoggedIn = state.isLoggedIn,
            currentUrl = state.currentUrl,
            webProfileName = state.webProfileName,
            onRefreshAuth = { viewModel.refreshAuthState() },
            onDismiss = { showDebugSheet = false },
        )
    }

    if (!isInPipMode) {
        state.accountMismatch?.let { mismatch ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissAccountMismatch() },
                title = { Text(text = stringResource(R.string.dialog_mismatch_title)) },
                text = {
                    Text(
                        text = stringResource(
                            R.string.dialog_mismatch_body,
                            mismatch.detectedHandle,
                            mismatch.expectedHandle,
                        ),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.logout() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.error,
                            contentColor = colors.onError,
                        ),
                        modifier = Modifier.testTag("mismatch_logout_button"),
                    ) {
                        Text(stringResource(R.string.action_switch_login))
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { viewModel.dismissAccountMismatch() }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        TextButton(
                            onClick = { viewModel.bypassAccountMismatchAndStart() },
                            modifier = Modifier.testTag("mismatch_continue_button"),
                        ) {
                            Text(stringResource(R.string.action_continue_anyway))
                        }
                    }
                },
            )
        }
    }

    if (!isInPipMode && showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(text = stringResource(R.string.dialog_logout_title)) },
            text = { Text(text = stringResource(R.string.dialog_logout_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                    modifier = Modifier.testTag("confirm_logout_button"),
                ) {
                    Text(stringResource(R.string.action_logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (!isInPipMode && showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(text = stringResource(R.string.dialog_leave_title)) },
            text = { Text(text = stringResource(R.string.dialog_leave_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        viewModel.pauseQueue()
                        onNavigateBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                    modifier = Modifier.testTag("confirm_leave_button"),
                ) {
                    Text(stringResource(R.string.action_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChromeBrowserToolbar(
    displayUrl: String,
    isLoggedIn: Boolean,
    isLoading: Boolean,
    loadProgress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    hasQueue: Boolean,
    showQueuePanel: Boolean,
    canEnterPip: Boolean,
    onEnterPip: () -> Unit,
    onToggleQueuePanel: () -> Unit,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onLogoutClick: () -> Unit,
    onDebugHoldTriggered: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer),
    ) {
        // Row 1: Close + Chrome-style address omnibox (hold 3s for debug logs) + Logout
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("browser_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close_browser),
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            val holdJob = scope.launch {
                                delay(3_000L)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDebugHoldTriggered()
                            }
                            waitForUpOrCancellation()
                            holdJob.cancel()
                        }
                    },
                shape = CircleShape,
                color = colors.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_secure_site),
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = displayUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = AppMonoFontFamily,
                            fontSize = 12.sp,
                        ),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (isLoggedIn) colors.tertiary else colors.outline,
                                shape = CircleShape,
                            ),
                    )
                }
            }

            if (isLoggedIn) {
                IconButton(
                    onClick = onLogoutClick,
                    modifier = Modifier.testTag("browser_logout_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(R.string.cd_browser_logout),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Row 2: Compact Chrome nav strip (Back, Forward, Home, Reload + Queue toggle / status)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack,
                    modifier = Modifier.testTag("browser_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_browser_back),
                        tint = if (canGoBack) colors.onSurface else colors.onSurface.copy(alpha = 0.32f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onForward,
                    enabled = canGoForward,
                    modifier = Modifier.testTag("browser_forward_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.cd_browser_forward),
                        tint = if (canGoForward) colors.onSurface else colors.onSurface.copy(alpha = 0.32f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onHome,
                    modifier = Modifier.testTag("browser_home_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.cd_browser_home),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onReload,
                    modifier = Modifier.testTag("browser_reload_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_browser_reload),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (hasQueue) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canEnterPip) {
                        IconButton(
                            onClick = onEnterPip,
                            modifier = Modifier.testTag("enter_pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_enter_pip),
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    TextButton(
                        onClick = onToggleQueuePanel,
                        modifier = Modifier.testTag("toggle_queue_panel_button"),
                    ) {
                        Text(
                            text = if (showQueuePanel) {
                                stringResource(R.string.action_hide_queue)
                            } else {
                                stringResource(R.string.action_show_queue)
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Icon(
                            imageVector = if (showQueuePanel) {
                                Icons.Rounded.ExpandMore
                            } else {
                                Icons.Rounded.ExpandLess
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Text(
                    text = if (isLoggedIn) {
                        stringResource(R.string.status_signed_in_short)
                    } else {
                        stringResource(R.string.status_login_short)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLoggedIn) colors.tertiary else colors.onSurfaceVariant,
                    modifier = Modifier.padding(end = 14.dp),
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        }
    }
}

@Composable
private fun CompactPipStatusPill(
    currentUsername: String?,
    unfollowedCount: Int,
    maxPerSession: Int,
    remainingCount: Int,
    cooldownSecondsLeft: Int,
    isRunning: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = colors.surfaceContainer.copy(alpha = 0.94f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val primaryText = when {
                cooldownSecondsLeft > 0 -> stringResource(R.string.step_waiting_cooldown, cooldownSecondsLeft)
                isPaused -> stringResource(R.string.step_paused)
                !currentUsername.isNullOrBlank() -> "@$currentUsername"
                isRunning -> stringResource(R.string.notif_title_running)
                else -> stringResource(R.string.step_idle)
            }
            Text(
                text = primaryText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = AppMonoFontFamily,
                    fontSize = 10.sp,
                ),
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.pip_stats_short,
                    unfollowedCount,
                    maxPerSession,
                    remainingCount,
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = AppMonoFontFamily,
                    fontSize = 9.sp,
                ),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


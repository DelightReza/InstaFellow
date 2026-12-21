package com.insta.fellow.ui.unfollow

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.ui.theme.BgCanvas
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.ErrorRed
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.SurfaceHover
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletLight
import com.insta.fellow.ui.theme.VioletPrimary
import com.insta.fellow.unfollow.InstagramAuthHelper
import com.insta.fellow.unfollow.UnfollowConfig
import com.insta.fellow.unfollow.UnfollowViewModel

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnfollowBrowserScreen(
    viewModel: UnfollowViewModel,
    queue: List<String>,
    onRemoveAccountFromDiff: (String) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(queue) {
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

    DisposableEffect(Unit) {
        onDispose {
            viewModel.detachWebView()
            webViewInstance?.apply {
                stopLoading()
                destroy()
            }
            webViewInstance = null
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas),
        containerColor = BgCanvas,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Chrome-style browser top toolbar
            ChromeBrowserToolbar(
                displayUrl = InstagramAuthHelper.formatDisplayUrl(state.currentUrl),
                isLoggedIn = state.isLoggedIn,
                isLoading = state.isPageLoading,
                loadProgress = state.loadProgress,
                canGoBack = state.canGoBack,
                canGoForward = state.canGoForward,
                onClose = handleCloseRequested,
                onBack = { viewModel.browserGoBack() },
                onForward = { viewModel.browserGoForward() },
                onReload = { viewModel.browserReload() },
                onHome = { viewModel.browserGoHome() },
                onLogoutClick = { showLogoutDialog = true },
            )

            // Embedded Chrome-configured Instagram WebView
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("instagram_webview"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                            setSupportZoom(true)
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            cacheMode = WebSettings.LOAD_DEFAULT
                            userAgentString = InstagramAuthHelper.CHROME_MOBILE_USER_AGENT
                        }

                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                viewModel.onProgressChanged(newProgress)
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                viewModel.onPageTitleChanged(title.orEmpty())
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
                                    viewModel.emitBlockedUrlMessage()
                                    true
                                }
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?,
                            ) {
                                if (!url.isNullOrBlank()) {
                                    viewModel.onPageStarted(url)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                CookieManager.getInstance().flush()
                                if (!url.isNullOrBlank()) {
                                    viewModel.onPageFinished(url)
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?,
                            ) {
                                // Never bypass TLS certificate errors on login pages
                                handler?.cancel()
                                viewModel.emitSslErrorMessage()
                            }
                        }

                        viewModel.attachWebView(this, onRemoveAccountFromDiff)
                        webViewInstance = this

                        val startUrl = if (InstagramAuthHelper.isLoggedIn()) {
                            UnfollowConfig.INSTAGRAM_HOME_URL
                        } else {
                            UnfollowConfig.INSTAGRAM_LOGIN_URL
                        }
                        loadUrl(startUrl)
                    }
                },
            )

            // Bottom control panel for login status, queue progress, pause/skip/stop
            UnfollowControlSheet(
                state = state,
                onStartOrResume = { viewModel.startOrResumeQueue() },
                onPause = { viewModel.pauseQueue() },
                onSkip = { viewModel.skipCurrentAccount() },
                onStop = { viewModel.stopQueue() },
                onDone = onNavigateBack,
                onOpenLog = { viewModel.toggleActivityLog(true) },
            )
        }
    }

    if (state.showActivityLog) {
        ActivityLogSheet(
            entries = state.activityLog,
            onClearLog = { viewModel.clearActivityLog() },
            onDismiss = { viewModel.toggleActivityLog(false) },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = SurfaceCard,
            title = {
                Text(
                    text = stringResource(R.string.dialog_logout_title),
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_logout_body),
                    color = TextMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout()
                    },
                    modifier = Modifier.testTag("confirm_logout_button"),
                ) {
                    Text(stringResource(R.string.action_logout), color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = TextMuted)
                }
            },
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = SurfaceCard,
            title = {
                Text(
                    text = stringResource(R.string.dialog_leave_title),
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_leave_body),
                    color = TextMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        viewModel.pauseQueue()
                        onNavigateBack()
                    },
                    modifier = Modifier.testTag("confirm_leave_button"),
                ) {
                    Text(stringResource(R.string.action_leave), color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = TextMuted)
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
    onClose: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard),
    ) {
        // Row 1: Close + Chrome-style address omnibox + Login pill + Logout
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
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = SurfaceHover,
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
                        tint = VioletLight,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = displayUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = AppMonoFontFamily,
                            fontSize = 12.sp,
                        ),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (isLoggedIn) VioletLight else TextDim,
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
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Row 2: Compact Chrome nav strip (Back, Forward, Home, Reload + status label)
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
                        tint = if (canGoBack) TextSecondary else TextDim.copy(alpha = 0.4f),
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
                        tint = if (canGoForward) TextSecondary else TextDim.copy(alpha = 0.4f),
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
                        tint = TextMuted,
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
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Text(
                text = if (isLoggedIn) {
                    stringResource(R.string.status_signed_in_short)
                } else {
                    stringResource(R.string.status_login_short)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isLoggedIn) VioletLight else TextDim,
                modifier = Modifier.padding(end = 14.dp),
            )
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = VioletPrimary,
                trackColor = BorderSubtle,
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
        }
    }
}

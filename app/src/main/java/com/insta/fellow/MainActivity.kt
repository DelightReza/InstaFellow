package com.insta.fellow

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.insta.fellow.ui.FollowerCheckerScreen
import com.insta.fellow.ui.FollowerCheckerViewModel
import com.insta.fellow.ui.theme.FollowerCheckerTheme
import com.insta.fellow.ui.unfollow.UnfollowBrowserScreen
import com.insta.fellow.unfollow.QueueMode
import com.insta.fellow.unfollow.UnfollowViewModel

private enum class AppDestination {
    CHECKER,
    UNFOLLOW_BROWSER,
}

class MainActivity : ComponentActivity() {

    private var inPipModeState = mutableStateOf(false)
    private var shouldAutoEnterPip: Boolean = false
    private var pipAspectWidth: Int = 9
    private var pipAspectHeight: Int = 16

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FollowerCheckerTheme {
                val checkerViewModel: FollowerCheckerViewModel = viewModel()
                val unfollowViewModel: UnfollowViewModel = viewModel()

                val checkerState by checkerViewModel.uiState.collectAsStateWithLifecycle()
                val unfollowState by unfollowViewModel.uiState.collectAsStateWithLifecycle()

                var destination by rememberSaveable { mutableStateOf(AppDestination.CHECKER) }
                var standaloneWebMode by rememberSaveable { mutableStateOf(false) }
                var requestExportMode by rememberSaveable { mutableStateOf(false) }
                var queueMode by rememberSaveable { mutableStateOf(QueueMode.UNFOLLOW) }

                val pipSupported = canEnterPip()
                val autoPip = destination == AppDestination.UNFOLLOW_BROWSER && unfollowState.isRunning

                LaunchedEffect(autoPip) {
                    shouldAutoEnterPip = autoPip
                    if (pipSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            setPictureInPictureParams(buildPipParams(autoEnterEnabled = autoPip))
                        }
                    }
                }

                LaunchedEffect(destination) {
                    if (destination == AppDestination.CHECKER) {
                        unfollowViewModel.refreshAuthState()
                    }
                }

                Crossfade(
                    targetState = destination,
                    label = "app_destination",
                ) { target ->
                    when (target) {
                        AppDestination.CHECKER -> FollowerCheckerScreen(
                            viewModel = checkerViewModel,
                            isInstagramLoggedIn = unfollowState.isLoggedIn,
                            currentBrowserUrl = unfollowState.currentUrl,
                            activityLog = unfollowState.activityLog,
                            maxPerSession = unfollowState.maxPerSession,
                            cooldownBaseSeconds = unfollowState.cooldownBaseSeconds,
                            onOpenUnfollowBrowser = {
                                standaloneWebMode = false
                                requestExportMode = false
                                queueMode = QueueMode.UNFOLLOW
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onOpenCancelRequestsBrowser = {
                                standaloneWebMode = false
                                requestExportMode = false
                                queueMode = QueueMode.CANCEL_REQUESTS
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onOpenWebBrowser = {
                                standaloneWebMode = true
                                requestExportMode = false
                                queueMode = QueueMode.UNFOLLOW
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onOpenRequestExport = {
                                standaloneWebMode = true
                                requestExportMode = true
                                queueMode = QueueMode.UNFOLLOW
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onBackupRestored = { unfollowViewModel.reloadPersistedState() },
                            onRefreshAuth = { unfollowViewModel.refreshAuthState() },
                            onClearActivityLog = { unfollowViewModel.clearActivityLog() },
                        )
                        AppDestination.UNFOLLOW_BROWSER -> UnfollowBrowserScreen(
                            viewModel = unfollowViewModel,
                            queue = if (queueMode == QueueMode.CANCEL_REQUESTS) {
                                checkerState.pendingFollowRequests
                            } else {
                                checkerState.diff.orEmpty()
                            },
                            queueMode = queueMode,
                            standaloneWebMode = standaloneWebMode,
                            requestExportMode = requestExportMode,
                            isInPipMode = inPipModeState.value,
                            canEnterPip = pipSupported,
                            onEnterPip = { enterQueuePip() },
                            onWebViewSizeChanged = { widthPx, heightPx ->
                                updatePipAspectRatio(widthPx, heightPx)
                            },
                            onRemoveAccountFromDiff = { username ->
                                if (queueMode == QueueMode.CANCEL_REQUESTS) {
                                    checkerViewModel.removePendingRequestByUsername(username)
                                } else {
                                    checkerViewModel.removeAccountByUsername(username)
                                }
                            },
                            onMarkDisabledAccount = { username ->
                                checkerViewModel.markDisabledAccount(username)
                            },
                            onNavigateBack = {
                                destination = AppDestination.CHECKER
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canEnterPip() && shouldAutoEnterPip && !inPipModeState.value) {
            enterQueuePip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipModeState.value = isInPictureInPictureMode
    }

    private fun canEnterPip(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun updatePipAspectRatio(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0 || inPipModeState.value) return
        val newRatio = widthPx.toFloat() / heightPx.toFloat()
        val oldRatio = pipAspectWidth.toFloat() / pipAspectHeight.toFloat()
        if (kotlin.math.abs(newRatio - oldRatio) < 0.03f) return
        pipAspectWidth = widthPx
        pipAspectHeight = heightPx
        if (canEnterPip() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                setPictureInPictureParams(buildPipParams(autoEnterEnabled = shouldAutoEnterPip))
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(autoEnterEnabled: Boolean): PictureInPictureParams {
        val ratio = (pipAspectWidth.toFloat() / pipAspectHeight.toFloat()).coerceIn(0.42f, 2.38f)
        val safeRational = Rational((ratio * 1000f).toInt().coerceAtLeast(420), 1000)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(safeRational)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
        }
        return builder.build()
    }

    private fun enterQueuePip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canEnterPip()) return
        runCatching {
            enterPictureInPictureMode(buildPipParams(autoEnterEnabled = shouldAutoEnterPip))
        }
    }
}

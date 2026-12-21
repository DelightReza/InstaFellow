package com.insta.fellow

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
import com.insta.fellow.unfollow.UnfollowViewModel

private enum class AppDestination {
    CHECKER,
    UNFOLLOW_BROWSER,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            FollowerCheckerTheme {
                val checkerViewModel: FollowerCheckerViewModel = viewModel()
                val unfollowViewModel: UnfollowViewModel = viewModel()

                val checkerState by checkerViewModel.uiState.collectAsStateWithLifecycle()
                val unfollowState by unfollowViewModel.uiState.collectAsStateWithLifecycle()

                var destination by rememberSaveable { mutableStateOf(AppDestination.CHECKER) }
                var standaloneWebMode by rememberSaveable { mutableStateOf(false) }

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
                            onOpenUnfollowBrowser = {
                                standaloneWebMode = false
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onOpenWebBrowser = {
                                standaloneWebMode = true
                                unfollowViewModel.refreshAuthState()
                                destination = AppDestination.UNFOLLOW_BROWSER
                            },
                            onRefreshAuth = { unfollowViewModel.refreshAuthState() },
                            onClearActivityLog = { unfollowViewModel.clearActivityLog() },
                        )
                        AppDestination.UNFOLLOW_BROWSER -> UnfollowBrowserScreen(
                            viewModel = unfollowViewModel,
                            queue = checkerState.diff.orEmpty(),
                            standaloneWebMode = standaloneWebMode,
                            onRemoveAccountFromDiff = { username ->
                                checkerViewModel.removeAccountByUsername(username)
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
}

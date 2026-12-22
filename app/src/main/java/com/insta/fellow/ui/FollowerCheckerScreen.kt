package com.insta.fellow.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.insta.fellow.R
import com.insta.fellow.ui.components.AboutSection
import com.insta.fellow.ui.components.DisabledAccountsSheet
import com.insta.fellow.ui.components.ExceptionListSheet
import com.insta.fellow.ui.components.FileUploadCard
import com.insta.fellow.ui.components.FooterSection
import com.insta.fellow.ui.components.HowToUseSection
import com.insta.fellow.ui.components.OutputBox
import com.insta.fellow.ui.components.WebIconButton
import com.insta.fellow.ui.debug.DebugLogSheet
import com.insta.fellow.ui.theme.BorderMuted
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.TextBody
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
import com.insta.fellow.ui.theme.VioletLight
import com.insta.fellow.ui.theme.VioletPrimary
import com.insta.fellow.ui.unfollow.ActivityLogSheet
import com.insta.fellow.unfollow.UnfollowLogEntry
import kotlinx.coroutines.launch

private val SUPPORTED_MIME_TYPES = arrayOf(
    "application/json",
    "text/html",
    "text/plain",
    "*/*",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowerCheckerScreen(
    viewModel: FollowerCheckerViewModel = viewModel(),
    isInstagramLoggedIn: Boolean = false,
    currentBrowserUrl: String = "",
    activityLog: List<UnfollowLogEntry> = emptyList(),
    onOpenUnfollowBrowser: () -> Unit = {},
    onOpenWebBrowser: () -> Unit = {},
    onRefreshAuth: () -> Unit = {},
    onClearActivityLog: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showLogSheet by remember { mutableStateOf(false) }
    var showDisabledSheet by remember { mutableStateOf(false) }
    var showExceptionSheet by remember { mutableStateOf(false) }
    var showDebugSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(uiState.diff == null) {
        if (uiState.diff == null) {
            searchQuery = ""
        }
    }

    val openLinkErrorMsg = stringResource(R.string.error_open_link)
    val clipboardLabel = stringResource(R.string.clipboard_label)
    val defaultExportFilename = stringResource(R.string.default_export_filename)

    val followersPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesSelected(UploadSlotType.FOLLOWERS, uris)
        }
    }

    val followingPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesSelected(UploadSlotType.FOLLOWING, uris)
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            viewModel.saveDiffToUri(uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is UiMessage.Text -> snackbarHostState.showSnackbar(message.message)
            }
        }
    }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(openLinkErrorMsg)
            }
        }
    }

    val copyUsername: (String) -> Unit = { username ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(clipboardLabel, username))
        viewModel.onUsernameCopied(username)
    }

    val ambientGlowColor = VioletPrimary.copy(alpha = 0.09f)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(ambientGlowColor, Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 0.9f,
                    ),
                )
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Top utility row with Web icon (tap = Instagram Web, hold 3s = Debug logs)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WebIconButton(
                        isLoggedIn = isInstagramLoggedIn,
                        onTap = onOpenWebBrowser,
                        onLongPressDebug = { showDebugSheet = true },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Title Section
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Sign in / Open Instagram Web directly without needing to compare first
                Surface(
                    onClick = onOpenWebBrowser,
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sign_in_without_compare_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    color = if (isInstagramLoggedIn) VioletLight else TextDim,
                                    shape = CircleShape,
                                ),
                        )
                        Text(
                            text = if (isInstagramLoggedIn) {
                                stringResource(R.string.login_status_signed_in)
                            } else {
                                stringResource(R.string.action_sign_in_web)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isInstagramLoggedIn) VioletLight else TextBody,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Form Section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 384.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        FileUploadCard(
                            label = stringResource(R.string.label_followers),
                            state = uiState.followers,
                            onUploadClick = { followersPicker.launch(SUPPORTED_MIME_TYPES) },
                            onClearClick = { viewModel.clearSlot(UploadSlotType.FOLLOWERS) },
                            cardTestTag = "upload_followers_button",
                            clearTestTag = "clear_followers_button",
                            modifier = Modifier.weight(1f),
                        )
                        FileUploadCard(
                            label = stringResource(R.string.label_following),
                            state = uiState.following,
                            onUploadClick = { followingPicker.launch(SUPPORTED_MIME_TYPES) },
                            onClearClick = { viewModel.clearSlot(UploadSlotType.FOLLOWING) },
                            cardTestTag = "upload_following_button",
                            clearTestTag = "clear_following_button",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { viewModel.compare() },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = TextPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("compare_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_compare),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.canClear,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.clearAll() },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BorderMuted),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = TextBody,
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_all_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_clear),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }

                    if (!uiState.compareError.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = uiState.compareError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("compare_error_text"),
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    val diff = uiState.diff
                    val trimmedSearch = searchQuery.trim().removePrefix("@")
                    val filteredDiff = remember(diff, trimmedSearch) {
                        if (diff == null || trimmedSearch.isEmpty()) {
                            diff
                        } else {
                            diff.filter { it.contains(trimmedSearch, ignoreCase = true) }
                        }
                    }

                    if (!diff.isNullOrEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_compare_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.search_compare_label),
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.testTag("clear_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            tint = TextMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VioletLight,
                                unfocusedBorderColor = BorderSubtle,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = VioletLight,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compare_search_input"),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutputBox(
                        usernames = filteredDiff,
                        copiedUsername = uiState.copiedUsername,
                        onOpenProfile = { username ->
                            openUrl("https://www.instagram.com/$username/")
                        },
                        onCopyUsername = copyUsername,
                        onAddException = { username -> viewModel.addExceptionAccount(username) },
                        onRemoveAccount = { filteredIndex ->
                            filteredDiff?.getOrNull(filteredIndex)?.let { username ->
                                viewModel.removeAccountByUsername(username)
                            }
                        },
                        emptyMessage = if (trimmedSearch.isNotEmpty()) {
                            stringResource(R.string.results_no_match)
                        } else {
                            null
                        },
                    )

                    if (diff != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                trimmedSearch.isNotEmpty() && diff.isNotEmpty() -> stringResource(
                                    R.string.results_filtered_count,
                                    filteredDiff?.size ?: 0,
                                    diff.size,
                                )
                                diff.isEmpty() -> stringResource(R.string.results_none)
                                diff.size == 1 -> stringResource(R.string.results_count_one)
                                else -> stringResource(R.string.results_count_many, diff.size)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextDim,
                            modifier = Modifier.testTag("results_count_text"),
                        )
                        if (uiState.excludedFromLastCompare > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (uiState.excludedFromLastCompare == 1) {
                                    stringResource(R.string.excluded_from_compare_one)
                                } else {
                                    stringResource(
                                        R.string.excluded_from_compare_many,
                                        uiState.excludedFromLastCompare,
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                modifier = Modifier.testTag("excluded_count_text"),
                            )
                        }
                        if (uiState.exceptionsExcludedFromLastCompare > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (uiState.exceptionsExcludedFromLastCompare == 1) {
                                    stringResource(R.string.exceptions_excluded_one)
                                } else {
                                    stringResource(
                                        R.string.exceptions_excluded_many,
                                        uiState.exceptionsExcludedFromLastCompare,
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                modifier = Modifier.testTag("exceptions_excluded_count_text"),
                            )
                        }
                    }

                    if (!diff.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))

                        // Login status pill
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(
                                            color = if (isInstagramLoggedIn) VioletLight else TextDim,
                                            shape = CircleShape,
                                        ),
                                )
                                Text(
                                    text = if (isInstagramLoggedIn) {
                                        stringResource(R.string.login_status_signed_in)
                                    } else {
                                        stringResource(R.string.login_status_required)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isInstagramLoggedIn) VioletLight else TextMuted,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = onOpenUnfollowBrowser,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = TextPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_unfollow_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonRemove,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_unfollow_queue),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val downloadCd = stringResource(R.string.cd_download)
                        OutlinedButton(
                            onClick = { saveFileLauncher.launch(defaultExportFilename) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderMuted),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TextMuted,
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = downloadCd }
                                .testTag("download_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_download),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        TextButton(
                            onClick = { showExceptionSheet = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_exception_list_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = if (uiState.exceptionList.isNotEmpty()) VioletLight else TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.exceptionList.isEmpty()) {
                                    stringResource(R.string.action_exception_list)
                                } else {
                                    stringResource(
                                        R.string.action_exception_list_count,
                                        uiState.exceptionList.size,
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.exceptionList.isNotEmpty()) VioletLight else TextMuted,
                            )
                        }
                        if (activityLog.isNotEmpty()) {
                            TextButton(
                                onClick = { showLogSheet = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("home_activity_log_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_view_log, activityLog.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted,
                                )
                            }
                        }
                        if (uiState.disabledAccounts.isNotEmpty()) {
                            TextButton(
                                onClick = { showDisabledSheet = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("home_disabled_accounts_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonOff,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        R.string.action_disabled_accounts,
                                        uiState.disabledAccounts.size,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }

                SectionDivider()
                HowToUseSection(onOpenUrl = openUrl)
                SectionDivider()
                AboutSection()
                SectionDivider()
                FooterSection()
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showLogSheet) {
        ActivityLogSheet(
            entries = activityLog,
            onClearLog = onClearActivityLog,
            onDismiss = { showLogSheet = false },
        )
    }

    if (showDisabledSheet) {
        DisabledAccountsSheet(
            usernames = uiState.disabledAccounts,
            onRestoreAccount = { username -> viewModel.restoreDisabledAccount(username) },
            onClearAll = { viewModel.clearDisabledAccounts() },
            onDismiss = { showDisabledSheet = false },
        )
    }

    if (showExceptionSheet) {
        ExceptionListSheet(
            usernames = uiState.exceptionList,
            onAddUsernames = { raw -> viewModel.addExceptionsFromInput(raw) },
            onRemoveAccount = { username -> viewModel.removeExceptionAccount(username) },
            onClearAll = { viewModel.clearExceptionList() },
            onDismiss = { showExceptionSheet = false },
        )
    }

    if (showDebugSheet) {
        DebugLogSheet(
            isLoggedIn = isInstagramLoggedIn,
            currentUrl = currentBrowserUrl,
            onRefreshAuth = onRefreshAuth,
            onDismiss = { showDebugSheet = false },
        )
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        thickness = 1.dp,
        color = BorderSubtle,
    )
}

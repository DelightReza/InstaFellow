package com.insta.fellow.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.insta.fellow.R
import com.insta.fellow.data.AppBackupData
import com.insta.fellow.ui.components.BackupRestoreSheet
import com.insta.fellow.ui.components.DisabledAccountsSheet
import com.insta.fellow.ui.components.ExceptionListSheet
import com.insta.fellow.ui.components.FileUploadCard
import com.insta.fellow.ui.components.FollowRequestsSheet
import com.insta.fellow.ui.components.FollowRequestsTab
import com.insta.fellow.ui.components.GuidesSheet
import com.insta.fellow.ui.components.OutputBox
import com.insta.fellow.ui.components.WebIconButton
import com.insta.fellow.ui.debug.DebugLogSheet
import com.insta.fellow.ui.unfollow.ActivityLogSheet
import com.insta.fellow.unfollow.UnfollowLogEntry
import kotlinx.coroutines.launch

private val SUPPORTED_MIME_TYPES = arrayOf(
    "application/json",
    "text/html",
    "text/plain",
    "*/*",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowerCheckerScreen(
    viewModel: FollowerCheckerViewModel = viewModel(),
    isInstagramLoggedIn: Boolean = false,
    currentBrowserUrl: String = "",
    activityLog: List<UnfollowLogEntry> = emptyList(),
    maxPerSession: Int = com.insta.fellow.unfollow.UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
    cooldownBaseSeconds: Int = com.insta.fellow.unfollow.UnfollowConfig.COOLDOWN_DEFAULT_BASE_SEC,
    onOpenUnfollowBrowser: () -> Unit = {},
    onOpenCancelRequestsBrowser: () -> Unit = {},
    onOpenWebBrowser: () -> Unit = {},
    onOpenRequestExport: () -> Unit = {},
    onBackupRestored: () -> Unit = {},
    onRefreshAuth: () -> Unit = {},
    onClearActivityLog: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val colors = MaterialTheme.colorScheme

    var showLogSheet by remember { mutableStateOf(false) }
    var showDisabledSheet by remember { mutableStateOf(false) }
    var showExceptionSheet by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var pendingBackupImport by remember { mutableStateOf<AppBackupData?>(null) }
    var showGuidesSheet by remember { mutableStateOf(false) }
    var showDebugSheet by remember { mutableStateOf(false) }
    var showRequestsSheet by remember { mutableStateOf(false) }
    var pendingExportList by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingExportFilename by remember { mutableStateOf("list.txt") }
    var searchQuery by remember { mutableStateOf("") }
    var pendingSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(uiState.diff == null) {
        if (uiState.diff == null) {
            searchQuery = ""
        }
    }

    LaunchedEffect(uiState.pendingFollowRequests.isEmpty()) {
        if (uiState.pendingFollowRequests.isEmpty()) {
            pendingSearchQuery = ""
        }
    }

    val openLinkErrorMsg = stringResource(R.string.error_open_link)
    val clipboardLabel = stringResource(R.string.clipboard_label)
    val defaultExportFilename = stringResource(R.string.default_export_filename)
    val defaultBackupFilename = stringResource(R.string.backup_default_filename)
    val defaultPendingFilename = stringResource(R.string.default_pending_filename)
    val defaultRecentFilename = stringResource(R.string.default_recent_filename)
    val defaultRecentlyUnfollowedFilename = stringResource(R.string.default_recently_unfollowed_filename)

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

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.parseBackupFromUri(uri) { parsed ->
                pendingBackupImport = parsed
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onZipSelected(uri)
        }
    }

    val requestsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFollowRequestFilesSelected(uris)
        }
    }

    val requestListExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null && pendingExportList.isNotEmpty()) {
            viewModel.saveUserListToUri(uri, pendingExportList, pendingExportFilename)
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
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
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

    val primaryGlow = colors.primary.copy(alpha = 0.16f)
    val secondaryGlow = colors.secondary.copy(alpha = 0.15f)
    val tertiaryGlow = colors.tertiary.copy(alpha = 0.12f)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.12f, 0f),
                        radius = size.width * 0.95f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.95f, size.height * 0.18f),
                        radius = size.width * 0.85f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiaryGlow, Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.85f),
                        radius = size.width * 0.9f,
                    ),
                )
            }
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = colors.surfaceContainer.copy(alpha = 0.94f),
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(
                                    brush = Brush.linearGradient(
                                        listOf(colors.primary, colors.secondary),
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.hero_title),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.hero_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { showGuidesSheet = true },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("guides_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = stringResource(R.string.cd_open_guides),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Instagram Session & Quick Tools Card
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        WebIconButton(
                            isLoggedIn = isInstagramLoggedIn,
                            onTap = onOpenWebBrowser,
                            onLongPressDebug = { showDebugSheet = true },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)

                        val hasExceptions = uiState.exceptionList.isNotEmpty()
                        val quickTools = buildList {
                            add(
                                ToolGridItem(
                                    label = stringResource(R.string.action_request_export),
                                    icon = Icons.Rounded.CloudDownload,
                                    iconTint = colors.tertiary,
                                    testTag = "request_export_button",
                                    onClick = onOpenRequestExport,
                                ),
                            )
                            add(
                                ToolGridItem(
                                    label = if (hasExceptions) {
                                        stringResource(
                                            R.string.action_exception_list_count,
                                            uiState.exceptionList.size,
                                        )
                                    } else {
                                        stringResource(R.string.action_exception_list)
                                    },
                                    icon = Icons.Outlined.Shield,
                                    iconTint = if (hasExceptions) {
                                        colors.onSecondaryContainer
                                    } else {
                                        colors.secondary
                                    },
                                    selected = hasExceptions,
                                    testTag = "home_exception_list_button",
                                    onClick = { showExceptionSheet = true },
                                ),
                            )
                            if (uiState.disabledAccounts.isNotEmpty()) {
                                add(
                                    ToolGridItem(
                                        label = stringResource(
                                            R.string.action_deleted_short,
                                            uiState.disabledAccounts.size,
                                        ),
                                        icon = Icons.Rounded.PersonOff,
                                        iconTint = colors.secondary,
                                        testTag = "home_disabled_accounts_button",
                                        onClick = { showDisabledSheet = true },
                                    ),
                                )
                            }
                            if (activityLog.isNotEmpty()) {
                                add(
                                    ToolGridItem(
                                        label = stringResource(R.string.action_log_short, activityLog.size),
                                        icon = Icons.Rounded.History,
                                        iconTint = colors.secondary,
                                        testTag = "home_activity_log_button",
                                        onClick = { showLogSheet = true },
                                    ),
                                )
                            }
                            add(
                                ToolGridItem(
                                    label = stringResource(R.string.action_backup),
                                    icon = Icons.Rounded.ImportExport,
                                    iconTint = colors.primary,
                                    testTag = "home_backup_button",
                                    onClick = { showBackupSheet = true },
                                ),
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            quickTools.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { item ->
                                        ToolGridButton(
                                            item = item,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Import Exports Card (ZIP import only)
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_exports_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderZip,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.section_import_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                            )
                        }

                        Text(
                            text = stringResource(R.string.section_import_zip_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )

                        FilledTonalButton(
                            onClick = {
                                zipPicker.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                        "*/*",
                                    ),
                                )
                            },
                            enabled = !uiState.isImportingZip,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("import_zip_button"),
                        ) {
                            if (uiState.isImportingZip) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.FolderZip,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_import_zip),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                // Followers & Following Card (HTML / JSON manual file loading + Compare)
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("followers_following_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.section_manual_files_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                )
                            }

                            AnimatedVisibility(
                                visible = uiState.canClear,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                TextButton(
                                    onClick = { viewModel.clearAll() },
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

                        Text(
                            text = stringResource(R.string.section_manual_files_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FileUploadCard(
                                    label = stringResource(R.string.label_followers),
                                    state = uiState.followers,
                                    onUploadClick = { followersPicker.launch(SUPPORTED_MIME_TYPES) },
                                    onClearClick = { viewModel.clearSlot(UploadSlotType.FOLLOWERS) },
                                    cardTestTag = "upload_followers_button",
                                    clearTestTag = "clear_followers_button",
                                    accentColor = colors.primary,
                                    accentContainer = colors.primaryContainer,
                                    onAccentContainer = colors.onPrimaryContainer,
                                    showError = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                                FileUploadCard(
                                    label = stringResource(R.string.label_following),
                                    state = uiState.following,
                                    onUploadClick = { followingPicker.launch(SUPPORTED_MIME_TYPES) },
                                    onClearClick = { viewModel.clearSlot(UploadSlotType.FOLLOWING) },
                                    cardTestTag = "upload_following_button",
                                    clearTestTag = "clear_following_button",
                                    accentColor = colors.secondary,
                                    accentContainer = colors.secondaryContainer,
                                    onAccentContainer = colors.onSecondaryContainer,
                                    showError = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }

                            if (uiState.followers.error != null || uiState.following.error != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = uiState.followers.error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.error,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = uiState.following.error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.error,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.compare() },
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("compare_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_compare),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        if (!uiState.compareError.isNullOrEmpty()) {
                            Text(
                                text = uiState.compareError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("compare_error_text"),
                            )
                        }
                    }
                }

                // Follow Requests Card (placed directly before Non-Followers Results)
                val pendingReqCount = uiState.pendingFollowRequests.size
                val recentReqCount = uiState.recentFollowRequests.size
                val unfollowedReqCount = uiState.recentlyUnfollowed.size
                val hasAnyRequestData = pendingReqCount > 0 || recentReqCount > 0 || unfollowedReqCount > 0

                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("follow_requests_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAddAlt1,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.follow_requests_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                )
                            }

                            if (pendingReqCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.secondaryContainer,
                                ) {
                                    Text(
                                        text = if (pendingReqCount == 1) {
                                            stringResource(R.string.pending_requests_badge_one)
                                        } else {
                                            stringResource(R.string.pending_requests_badge_many, pendingReqCount)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (recentReqCount > 0 || unfollowedReqCount > 0) {
                                stringResource(
                                    R.string.follow_requests_secondary_stats,
                                    recentReqCount,
                                    unfollowedReqCount,
                                )
                            } else {
                                stringResource(R.string.follow_requests_empty_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )

                        OutlinedButton(
                            onClick = { requestsPicker.launch(SUPPORTED_MIME_TYPES) },
                            enabled = !uiState.isImportingRequests,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("upload_requests_button"),
                        ) {
                            if (uiState.isImportingRequests) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_upload_requests_file),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }

                        if (hasAnyRequestData) {
                            FilledTonalButton(
                                onClick = { showRequestsSheet = true },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("home_follow_requests_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAddAlt1,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_view_all_request_tabs),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // Separate Pending Follow Requests Results Card
                val trimmedPendingSearch = pendingSearchQuery.trim().removePrefix("@")
                val filteredPending = remember(uiState.pendingFollowRequests, trimmedPendingSearch) {
                    if (trimmedPendingSearch.isEmpty()) {
                        uiState.pendingFollowRequests
                    } else {
                        uiState.pendingFollowRequests.filter {
                            it.contains(trimmedPendingSearch, ignoreCase = true)
                        }
                    }
                }

                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_requests_results_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.section_pending_results_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )

                            if (pendingReqCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.secondaryContainer,
                                    ) {
                                        Text(
                                            text = when {
                                                trimmedPendingSearch.isNotEmpty() -> "${filteredPending.size}/$pendingReqCount"
                                                pendingReqCount == 1 -> stringResource(R.string.pending_requests_badge_one)
                                                else -> stringResource(R.string.pending_requests_badge_many, pendingReqCount)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onSecondaryContainer,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                .testTag("pending_results_count_text"),
                                        )
                                    }

                                    TextButton(
                                        onClick = { viewModel.clearPendingFollowRequests() },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("clear_pending_requests_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_clear),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }

                        if (pendingReqCount > 0) {
                            OutlinedTextField(
                                value = pendingSearchQuery,
                                onValueChange = { pendingSearchQuery = it },
                                placeholder = { Text(stringResource(R.string.search_pending_hint)) },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.search_compare_label),
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                                trailingIcon = {
                                    if (pendingSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { pendingSearchQuery = "" },
                                            modifier = Modifier.testTag("clear_pending_search_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.cd_clear_search),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pending_search_input"),
                            )
                        }

                        OutputBox(
                            usernames = filteredPending,
                            copiedUsername = uiState.copiedUsername,
                            onOpenProfile = { username ->
                                openUrl("https://www.instagram.com/$username/")
                            },
                            onCopyUsername = copyUsername,
                            onRemoveAccount = { filteredIndex ->
                                filteredPending.getOrNull(filteredIndex)?.let { username ->
                                    viewModel.removePendingRequestByUsername(username)
                                }
                            },
                            showExceptionAction = false,
                            emptyIcon = Icons.Rounded.PersonAddAlt1,
                            boxTestTag = "pending_results_output_box",
                            tagPrefix = "pending_",
                            emptyMessage = if (trimmedPendingSearch.isNotEmpty()) {
                                stringResource(R.string.results_no_match)
                            } else {
                                stringResource(R.string.pending_results_empty_hint)
                            },
                        )

                        if (pendingReqCount > 0) {
                            Button(
                                onClick = onOpenCancelRequestsBrowser,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("home_cancel_requests_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonRemove,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_cancel_pending_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingExportList = uiState.pendingFollowRequests
                                    pendingExportFilename = defaultPendingFilename
                                    requestListExportLauncher.launch(defaultPendingFilename)
                                },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("download_pending_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_download),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // Results Dashboard Card
                val diff = uiState.diff
                val trimmedSearch = searchQuery.trim().removePrefix("@")
                val filteredDiff = remember(diff, trimmedSearch) {
                    if (diff == null || trimmedSearch.isEmpty()) {
                        diff
                    } else {
                        diff.filter { it.contains(trimmedSearch, ignoreCase = true) }
                    }
                }

                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = colors.surfaceContainerLow,
                    ),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.section_results_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                            )

                            if (diff != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (diff.isNotEmpty()) {
                                        colors.tertiaryContainer
                                    } else {
                                        colors.surfaceContainerHighest
                                    },
                                ) {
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
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (diff.isNotEmpty()) {
                                            colors.onTertiaryContainer
                                        } else {
                                            colors.onSurfaceVariant
                                        },
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                            .testTag("results_count_text"),
                                    )
                                }
                            }
                        }

                        if (uiState.excludedFromLastCompare > 0 || uiState.exceptionsExcludedFromLastCompare > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (uiState.excludedFromLastCompare > 0) {
                                    MetaStatPill(
                                        text = if (uiState.excludedFromLastCompare == 1) {
                                            stringResource(R.string.excluded_from_compare_one)
                                        } else {
                                            stringResource(
                                                R.string.excluded_from_compare_many,
                                                uiState.excludedFromLastCompare,
                                            )
                                        },
                                        testTag = "excluded_count_text",
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                                if (uiState.exceptionsExcludedFromLastCompare > 0) {
                                    MetaStatPill(
                                        text = if (uiState.exceptionsExcludedFromLastCompare == 1) {
                                            stringResource(R.string.exceptions_excluded_one)
                                        } else {
                                            stringResource(
                                                R.string.exceptions_excluded_many,
                                                uiState.exceptionsExcludedFromLastCompare,
                                            )
                                        },
                                        testTag = "exceptions_excluded_count_text",
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                        }

                        if (!diff.isNullOrEmpty()) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(stringResource(R.string.search_compare_hint)) },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.search_compare_label),
                                        modifier = Modifier.size(20.dp),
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
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("compare_search_input"),
                            )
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

                        if (!diff.isNullOrEmpty()) {
                            Button(
                                onClick = onOpenUnfollowBrowser,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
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
                                    textAlign = TextAlign.Center,
                                )
                            }

                            val downloadCd = stringResource(R.string.cd_download)
                            OutlinedButton(
                                onClick = { saveFileLauncher.launch(defaultExportFilename) },
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .semantics { contentDescription = downloadCd }
                                    .testTag("download_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_download),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showGuidesSheet) {
        GuidesSheet(
            onOpenUrl = openUrl,
            onOpenRequestExport = onOpenRequestExport,
            onDismiss = { showGuidesSheet = false },
        )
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

    if (showBackupSheet) {
        BackupRestoreSheet(
            nonFollowersCount = uiState.diff?.size ?: 0,
            exceptionsCount = uiState.exceptionList.size,
            deletedCount = uiState.disabledAccounts.size,
            pendingRequestsCount = uiState.pendingFollowRequests.size,
            activityLogCount = activityLog.size,
            maxPerSession = maxPerSession,
            cooldownBaseSeconds = cooldownBaseSeconds,
            onExportClick = {
                showBackupSheet = false
                backupExportLauncher.launch(defaultBackupFilename)
            },
            onImportClick = {
                showBackupSheet = false
                backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onDismiss = { showBackupSheet = false },
        )
    }

    if (showRequestsSheet) {
        FollowRequestsSheet(
            pendingRequests = uiState.pendingFollowRequests,
            recentRequests = uiState.recentFollowRequests,
            recentlyUnfollowed = uiState.recentlyUnfollowed,
            copiedUsername = uiState.copiedUsername,
            onCancelPendingQueue = onOpenCancelRequestsBrowser,
            onOpenProfile = { username -> openUrl("https://www.instagram.com/$username/") },
            onCopyUsername = copyUsername,
            onRemoveItem = { tab, username ->
                when (tab) {
                    FollowRequestsTab.PENDING -> viewModel.removePendingRequestByUsername(username)
                    FollowRequestsTab.RECENT -> viewModel.removeRecentRequestByUsername(username)
                    FollowRequestsTab.UNFOLLOWED -> viewModel.removeRecentlyUnfollowedByUsername(username)
                }
            },
            onExportTab = { tab, items ->
                val filename = when (tab) {
                    FollowRequestsTab.PENDING -> defaultPendingFilename
                    FollowRequestsTab.RECENT -> defaultRecentFilename
                    FollowRequestsTab.UNFOLLOWED -> defaultRecentlyUnfollowedFilename
                }
                pendingExportList = items
                pendingExportFilename = filename
                requestListExportLauncher.launch(filename)
            },
            onClearTab = { tab ->
                when (tab) {
                    FollowRequestsTab.PENDING -> viewModel.clearPendingFollowRequests()
                    FollowRequestsTab.RECENT -> viewModel.clearRecentFollowRequests()
                    FollowRequestsTab.UNFOLLOWED -> viewModel.clearRecentlyUnfollowed()
                }
            },
            onDismiss = { showRequestsSheet = false },
        )
    }

    pendingBackupImport?.let { backupData ->
        AlertDialog(
            onDismissRequest = { pendingBackupImport = null },
            title = { Text(stringResource(R.string.backup_import_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_import_dialog_summary_ext,
                        backupData.nonFollowers.size,
                        backupData.exceptionList.size,
                        backupData.disabledAccounts.size,
                        backupData.pendingFollowRequests.size,
                        backupData.activityLog.size,
                        backupData.maxPerSession,
                        backupData.cooldownBaseSeconds,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBackupImport = null
                        viewModel.importBackup(backupData, replace = false, onApplied = onBackupRestored)
                    },
                    modifier = Modifier.testTag("confirm_backup_merge_button"),
                ) {
                    Text(stringResource(R.string.action_merge))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.material3.TextButton(
                        onClick = { pendingBackupImport = null },
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    androidx.compose.material3.TextButton(
                        onClick = {
                            pendingBackupImport = null
                            viewModel.importBackup(backupData, replace = true, onApplied = onBackupRestored)
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                        modifier = Modifier.testTag("confirm_backup_replace_button"),
                    ) {
                        Text(stringResource(R.string.action_replace))
                    }
                }
            },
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

private data class ToolGridItem(
    val label: String,
    val icon: ImageVector,
    val iconTint: Color,
    val testTag: String,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun ToolGridButton(
    item: ToolGridItem,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = item.onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (item.selected) colors.secondaryContainer else colors.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.selected) colors.secondary.copy(alpha = 0.55f) else colors.outlineVariant,
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .testTag(item.testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = item.iconTint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (item.selected) colors.onSecondaryContainer else colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetaStatPill(
    text: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.secondaryContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSecondaryContainer,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

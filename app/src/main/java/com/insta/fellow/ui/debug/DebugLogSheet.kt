package com.insta.fellow.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.insta.fellow.R
import com.insta.fellow.debug.DebugLogEntry
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.ui.theme.BorderMuted
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.ErrorRed
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.SurfaceHover
import com.insta.fellow.ui.theme.TextBody
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextFaint
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletContainer
import com.insta.fellow.ui.theme.VioletLight
import com.insta.fellow.unfollow.InstagramAuthHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugLogSheet(
    isLoggedIn: Boolean,
    currentUrl: String,
    onRefreshAuth: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allEntries by DebugLogger.entries.collectAsStateWithLifecycle()
    val userAgent by DebugLogger.activeUserAgent.collectAsStateWithLifecycle()

    var selectedTag by remember { mutableStateOf<DebugTag?>(null) }
    var cookieKeys by remember(isLoggedIn, allEntries.size) {
        mutableStateOf(InstagramAuthHelper.getCookieKeyNames())
    }

    val filteredEntries = remember(allEntries, selectedTag) {
        if (selectedTag == null) allEntries else allEntries.filter { it.tag == selectedTag }
    }

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = VioletLight,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.debug_menu_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                    )
                }

                TextButton(
                    onClick = { DebugLogger.clear() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("debug_clear_logs_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_clear),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted,
                    )
                }
            }

            // Diagnostic summary card (safe metadata only — no cookie values or credentials)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DiagLine("App", "${context.packageName} v$appVersion")
                    DiagLine("Session", if (isLoggedIn) "Logged in (sessionid present)" else "Not logged in")
                    DiagLine(
                        "Cookie keys",
                        if (cookieKeys.isEmpty()) "(none)" else cookieKeys.joinToString(", "),
                    )
                    DiagLine("URL", currentUrl.ifBlank { "(none)" })
                    DiagLine("UA", userAgent.ifBlank { "(default — open Web once)" })
                }
            }

            // Action row: Copy report + Re-check cookies
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val report = DebugLogger.formatReport(
                            appVersion = appVersion,
                            packageName = context.packageName,
                            isLoggedIn = isLoggedIn,
                            cookieKeys = cookieKeys,
                            currentUrl = currentUrl,
                        )
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("InstaFellow debug logs", report))
                        Toast.makeText(
                            context,
                            context.getString(R.string.debug_logs_copied),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BorderMuted),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("debug_copy_logs_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.debug_copy_logs),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }

                OutlinedButton(
                    onClick = {
                        onRefreshAuth()
                        cookieKeys = InstagramAuthHelper.getCookieKeyNames()
                        DebugLogger.log(
                            DebugTag.AUTH,
                            "Manual cookie check: loggedIn=${InstagramAuthHelper.isLoggedIn()}, keys=$cookieKeys",
                        )
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BorderMuted),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("debug_check_cookies_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cookie,
                        contentDescription = null,
                        tint = VioletLight,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.debug_check_cookies),
                        style = MaterialTheme.typography.labelMedium,
                        color = VioletLight,
                    )
                }
            }

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedTag == null,
                    onClick = { selectedTag = null },
                    label = { Text("All (${allEntries.size})", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VioletContainer,
                        selectedLabelColor = VioletLight,
                    ),
                )
                DebugTag.entries.forEach { tag ->
                    val count = allEntries.count { it.tag == tag }
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = if (selectedTag == tag) null else tag },
                        label = { Text("${tag.name} ($count)", style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VioletContainer,
                            selectedLabelColor = VioletLight,
                        ),
                    )
                }
            }

            // Log list
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.debug_logs_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextFaint,
                        )
                    }
                } else {
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .testTag("debug_log_list"),
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            DebugLogRow(entry = entry, timeText = timeFmt.format(Date(entry.timestampMs)))
                            HorizontalDivider(thickness = 1.dp, color = SurfaceHover)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = AppMonoFontFamily,
                fontSize = 11.sp,
            ),
            color = TextDim,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = AppMonoFontFamily,
                fontSize = 11.sp,
            ),
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DebugLogRow(
    entry: DebugLogEntry,
    timeText: String,
) {
    val tagColor = when (entry.tag) {
        DebugTag.ERROR -> ErrorRed
        DebugTag.AUTH -> VioletLight
        DebugTag.WEB -> TextSecondary
        DebugTag.JS -> TextMuted
        DebugTag.QUEUE -> VioletLight
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = AppMonoFontFamily,
                    fontSize = 10.sp,
                ),
                color = TextDim,
            )
            Text(
                text = entry.tag.name,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = AppMonoFontFamily,
                    fontSize = 10.sp,
                ),
                color = tagColor,
            )
        }
        Text(
            text = entry.message,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = AppMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
            color = TextBody,
        )
    }
}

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import com.insta.fellow.unfollow.InstagramAuthHelper
import com.insta.fellow.unfollow.WebProfileHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugLogSheet(
    isLoggedIn: Boolean,
    currentUrl: String,
    webProfileName: String = com.insta.fellow.data.AccountProfile.DEFAULT_WEB_PROFILE_NAME,
    onRefreshAuth: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allEntries by DebugLogger.entries.collectAsStateWithLifecycle()
    val userAgent by DebugLogger.activeUserAgent.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    var selectedTag by remember { mutableStateOf<DebugTag?>(null) }
    var cookieKeys by remember(isLoggedIn, webProfileName, allEntries.size) {
        mutableStateOf(InstagramAuthHelper.getCookieKeyNames(WebProfileHelper.getCookieManager(webProfileName)))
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
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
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
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.debug_menu_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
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
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_clear),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Diagnostic summary card (safe metadata only — no cookie values or credentials)
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = colors.surfaceContainer,
                ),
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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("debug_copy_logs_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.debug_copy_logs),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                FilledTonalButton(
                    onClick = {
                        onRefreshAuth()
                        val cm = WebProfileHelper.getCookieManager(webProfileName)
                        cookieKeys = InstagramAuthHelper.getCookieKeyNames(cm)
                        DebugLogger.log(
                            DebugTag.AUTH,
                            "Manual cookie check ($webProfileName): loggedIn=${InstagramAuthHelper.isLoggedIn(cm)}, keys=$cookieKeys",
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("debug_check_cookies_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cookie,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.debug_check_cookies),
                        style = MaterialTheme.typography.labelLarge,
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
                )
                DebugTag.entries.forEach { tag ->
                    val count = allEntries.count { it.tag == tag }
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = if (selectedTag == tag) null else tag },
                        label = { Text("${tag.name} ($count)", style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }

            // Log list
            OutlinedCard(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.outlinedCardColors(
                    containerColor = colors.surfaceContainerLowest,
                ),
                border = BorderStroke(1.dp, colors.outlineVariant),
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
                            color = colors.onSurfaceVariant,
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
                        itemsIndexed(filteredEntries, key = { _, entry -> entry.id }) { index, entry ->
                            DebugLogRow(entry = entry, timeText = timeFmt.format(Date(entry.timestampMs)))
                            if (index < filteredEntries.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagLine(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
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
            color = colors.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = AppMonoFontFamily,
                fontSize = 11.sp,
            ),
            color = colors.onSurface,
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
    val colors = MaterialTheme.colorScheme
    val tagColor = when (entry.tag) {
        DebugTag.ERROR -> colors.error
        DebugTag.AUTH -> colors.tertiary
        DebugTag.WEB -> colors.onSurface
        DebugTag.JS -> colors.onSurfaceVariant
        DebugTag.QUEUE -> colors.primary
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
                color = colors.onSurfaceVariant,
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
            color = colors.onSurface,
        )
    }
}

package com.insta.fellow.ui.unfollow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.unfollow.UnfollowLogEntry
import com.insta.fellow.unfollow.UnfollowOutcome
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityLogSheet(
    entries: List<UnfollowLogEntry>,
    onClearLog: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.activity_log_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                )

                if (entries.isNotEmpty()) {
                    TextButton(
                        onClick = onClearLog,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("clear_activity_log_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_clear_log),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.activity_log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                OutlinedCard(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = colors.surfaceContainerLowest,
                    ),
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .testTag("activity_log_list"),
                    ) {
                        itemsIndexed(
                            items = entries,
                            key = { index, entry -> "$index-${entry.timestampMs}-${entry.username}" },
                        ) { index, entry ->
                            ActivityLogRow(
                                entry = entry,
                                timeText = timeFormat.format(Date(entry.timestampMs)),
                            )
                            if (index < entries.lastIndex) {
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
private fun ActivityLogRow(
    entry: UnfollowLogEntry,
    timeText: String,
) {
    val colors = MaterialTheme.colorScheme
    val visual = when (entry.outcome) {
        UnfollowOutcome.UNFOLLOWED -> LogRowVisual(
            icon = Icons.Rounded.CheckCircle,
            badgeBg = colors.primaryContainer,
            tint = colors.onPrimaryContainer,
            labelTint = colors.primary,
            badgeLabel = stringResource(R.string.outcome_unfollowed),
        )
        UnfollowOutcome.SKIPPED_NOT_FOUND -> LogRowVisual(
            icon = Icons.Rounded.PersonOff,
            badgeBg = colors.surfaceContainerHighest,
            tint = colors.onSurfaceVariant,
            labelTint = colors.onSurfaceVariant,
            badgeLabel = stringResource(R.string.outcome_skipped_not_found),
        )
        UnfollowOutcome.SKIPPED_ALREADY_UNFOLLOWED -> LogRowVisual(
            icon = Icons.Rounded.SkipNext,
            badgeBg = colors.surfaceContainerHighest,
            tint = colors.onSurfaceVariant,
            labelTint = colors.onSurfaceVariant,
            badgeLabel = stringResource(R.string.outcome_skipped_already),
        )
        UnfollowOutcome.SKIPPED_TIMEOUT -> LogRowVisual(
            icon = Icons.Rounded.WarningAmber,
            badgeBg = colors.errorContainer,
            tint = colors.onErrorContainer,
            labelTint = colors.error,
            badgeLabel = stringResource(R.string.outcome_skipped_timeout),
        )
        UnfollowOutcome.SKIPPED_MANUAL -> LogRowVisual(
            icon = Icons.Rounded.SkipNext,
            badgeBg = colors.surfaceContainerHighest,
            tint = colors.onSurfaceVariant,
            labelTint = colors.onSurfaceVariant,
            badgeLabel = stringResource(R.string.outcome_skipped_manual),
        )
    }

    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(visual.badgeBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = visual.badgeLabel,
                    tint = visual.tint,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        headlineContent = {
            Text(
                text = "@${entry.username}",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = AppMonoFontFamily,
                    fontSize = 13.sp,
                ),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = visual.badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = visual.labelTint,
                )
                if (entry.reason.isNotBlank()) {
                    Text(
                        text = entry.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        },
        trailingContent = {
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        },
    )
}

private data class LogRowVisual(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val badgeBg: Color,
    val tint: Color,
    val labelTint: Color,
    val badgeLabel: String,
)

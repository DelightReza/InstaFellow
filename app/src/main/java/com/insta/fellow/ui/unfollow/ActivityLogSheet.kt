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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.ErrorRed
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.SurfaceHover
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextFaint
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletLight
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary,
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
                    color = TextPrimary,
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
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.action_clear_log),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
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
                        color = TextFaint,
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, BorderSubtle),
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
                        ) { _, entry ->
                            ActivityLogRow(entry = entry, timeText = timeFormat.format(Date(entry.timestampMs)))
                            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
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
    val (icon, tint, badgeLabel) = when (entry.outcome) {
        UnfollowOutcome.UNFOLLOWED -> Triple(
            Icons.Rounded.CheckCircle,
            VioletLight,
            stringResource(R.string.outcome_unfollowed),
        )
        UnfollowOutcome.SKIPPED_NOT_FOUND -> Triple(
            Icons.Rounded.PersonOff,
            TextMuted,
            stringResource(R.string.outcome_skipped_not_found),
        )
        UnfollowOutcome.SKIPPED_ALREADY_UNFOLLOWED -> Triple(
            Icons.Rounded.SkipNext,
            TextMuted,
            stringResource(R.string.outcome_skipped_already),
        )
        UnfollowOutcome.SKIPPED_TIMEOUT -> Triple(
            Icons.Rounded.WarningAmber,
            ErrorRed,
            stringResource(R.string.outcome_skipped_timeout),
        )
        UnfollowOutcome.SKIPPED_MANUAL -> Triple(
            Icons.Rounded.SkipNext,
            TextMuted,
            stringResource(R.string.outcome_skipped_manual),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(28.dp)
                .background(SurfaceHover, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = badgeLabel,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "@${entry.username}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = AppMonoFontFamily,
                        fontSize = 13.sp,
                    ),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextDim,
                )
            }
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
            )
            if (entry.reason.isNotBlank()) {
                Text(
                    text = entry.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

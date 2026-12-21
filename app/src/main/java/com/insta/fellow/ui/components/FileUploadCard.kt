package com.insta.fellow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.ui.UploadSlotState
import com.insta.fellow.ui.theme.BorderMuted
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletBorder
import com.insta.fellow.ui.theme.VioletContainer
import com.insta.fellow.ui.theme.VioletLight

@Composable
fun FileUploadCard(
    label: String,
    state: UploadSlotState,
    onUploadClick: () -> Unit,
    onClearClick: () -> Unit,
    cardTestTag: String,
    clearTestTag: String,
    modifier: Modifier = Modifier,
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            state.isLoaded -> VioletBorder
            state.error != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            else -> BorderMuted
        },
        animationSpec = tween(durationMillis = 200),
        label = "upload_card_border",
    )

    val backgroundColor by animateColorAsState(
        targetValue = if (state.isLoaded) VioletContainer else MaterialTheme.colorScheme.background,
        animationSpec = tween(durationMillis = 200),
        label = "upload_card_bg",
    )

    val cardCd = stringResource(R.string.cd_upload_file, label)
    val clearCd = stringResource(R.string.cd_clear_file, label)
    val uploadHint = stringResource(R.string.upload_hint)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(backgroundColor)
                .drawBehind {
                    val strokeWidth = 1.75.dp.toPx()
                    val dashLength = 6.dp.toPx()
                    val gapLength = 4.dp.toPx()
                    val cornerRadius = 12.dp.toPx()
                    drawRoundRect(
                        color = borderColor,
                        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(dashLength, gapLength),
                                0f,
                            ),
                        ),
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .clickable(
                        role = Role.Button,
                        onClick = onUploadClick,
                    )
                    .semantics { contentDescription = cardCd }
                    .testTag(cardTestTag)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                when {
                    state.isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = VioletLight,
                        )
                    }
                    state.isLoaded -> {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = VioletLight,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            tint = TextDim,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = state.displayName ?: uploadHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isLoaded) VioletLight else TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            if (state.isLoaded) {
                IconButton(
                    onClick = onClearClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag(clearTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = clearCd,
                        tint = TextDim,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (state.error != null) {
            Text(
                text = state.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

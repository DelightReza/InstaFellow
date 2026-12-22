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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.insta.fellow.ui.theme.BgCanvas
import com.insta.fellow.ui.theme.BorderMuted
import com.insta.fellow.ui.theme.SurfaceHover
import com.insta.fellow.ui.theme.TextDim
import com.insta.fellow.ui.theme.TextMuted
import com.insta.fellow.ui.theme.TextPrimary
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
            state.error != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
            else -> BorderMuted
        },
        animationSpec = tween(durationMillis = 220),
        label = "upload_card_border",
    )

    val backgroundColor by animateColorAsState(
        targetValue = if (state.isLoaded) VioletContainer else BgCanvas.copy(alpha = 0.6f),
        animationSpec = tween(durationMillis = 220),
        label = "upload_card_bg",
    )

    val cardCd = stringResource(R.string.cd_upload_file, label)
    val clearCd = stringResource(R.string.cd_clear_file, label)
    val uploadHint = stringResource(R.string.upload_hint)
    val cornerDp = 16.dp
    val shape = RoundedCornerShape(cornerDp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(backgroundColor)
                .drawBehind {
                    val strokeWidth = if (state.isLoaded) 1.5.dp.toPx() else 1.35.dp.toPx()
                    val cornerRadius = cornerDp.toPx()
                    drawRoundRect(
                        color = borderColor,
                        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = if (state.isLoaded) {
                                null
                            } else {
                                PathEffect.dashPathEffect(
                                    floatArrayOf(6.dp.toPx(), 5.dp.toPx()),
                                    0f,
                                )
                            },
                        ),
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp)
                    .clickable(
                        role = Role.Button,
                        onClick = onUploadClick,
                    )
                    .semantics { contentDescription = cardCd }
                    .testTag(cardTestTag)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = if (state.isLoaded) VioletContainer else SurfaceHover,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        state.isLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = VioletLight,
                            )
                        }
                        state.isLoaded -> {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = VioletLight,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )

                val count = state.usernames?.size
                if (state.isLoaded && count != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = VioletContainer,
                    ) {
                        Text(
                            text = if (count == 1) {
                                stringResource(R.string.account_count_one)
                            } else {
                                stringResource(R.string.account_count_many, count)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = VioletLight,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Text(
                    text = state.displayName ?: uploadHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isLoaded) TextMuted else TextDim,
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
                        tint = TextMuted,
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

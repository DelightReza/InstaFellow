package com.insta.fellow.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.ui.UploadSlotState

@Composable
fun FileUploadCard(
    label: String,
    state: UploadSlotState,
    onUploadClick: () -> Unit,
    onClearClick: () -> Unit,
    cardTestTag: String,
    clearTestTag: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    accentContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    onAccentContainer: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    showError: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = when {
            state.isLoaded -> accentContainer.copy(alpha = 0.72f)
            state.error != null -> colors.errorContainer.copy(alpha = 0.45f)
            else -> accentContainer.copy(alpha = 0.24f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "upload_container",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            state.isLoaded -> accentColor
            state.error != null -> colors.error
            else -> accentColor.copy(alpha = 0.35f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "upload_border",
    )

    val cardCd = stringResource(R.string.cd_upload_file, label)
    val clearCd = stringResource(R.string.cd_clear_file, label)
    val uploadHint = stringResource(R.string.upload_hint)

    val cardContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!showError) Modifier.fillMaxHeight() else Modifier),
        ) {
            OutlinedCard(
                onClick = onUploadClick,
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
                border = BorderStroke(
                    width = if (state.isLoaded) 1.5.dp else 1.dp,
                    color = borderColor,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!showError) Modifier.fillMaxHeight() else Modifier)
                    .heightIn(min = 160.dp)
                    .semantics { contentDescription = cardCd }
                    .testTag(cardTestTag),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!showError) Modifier.fillMaxHeight() else Modifier)
                        .heightIn(min = 160.dp)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                color = accentContainer,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            state.isLoading -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = accentColor,
                                )
                            }
                            state.isLoaded -> {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = onAccentContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = onAccentContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    val count = state.usernames?.size
                    if (state.isLoaded && count != null) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = accentColor,
                        ) {
                            Text(
                                text = if (count == 1) {
                                    stringResource(R.string.account_count_one)
                                } else {
                                    stringResource(R.string.account_count_many, count)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Text(
                        text = state.displayName ?: uploadHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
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
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

    }

    if (showError) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            cardContent()
            if (state.error != null) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else {
        Box(modifier = modifier) {
            cardContent()
        }
    }
}

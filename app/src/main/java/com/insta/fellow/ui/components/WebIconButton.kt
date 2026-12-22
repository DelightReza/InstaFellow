package com.insta.fellow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEBUG_HOLD_DURATION_MS = 3_000L
private const val HOLD_TICK_MS = 50L

/**
 * Material 3 tonal action button for WebInsta with a >=48dp touch target:
 * - Short tap opens the Chrome-style Instagram Web browser directly.
 * - Holding for 3 full seconds fills the bottom progress bar and opens the debug log menu.
 */
@Composable
fun WebIconButton(
    isLoggedIn: Boolean,
    onTap: () -> Unit,
    onLongPressDebug: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPressDebug)
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val cd = stringResource(if (isLoggedIn) R.string.cd_open_web else R.string.cd_login_web)
    val label = stringResource(
        if (isLoggedIn) R.string.action_continue_webinsta else R.string.action_login_webinsta,
    )
    val shape = MaterialTheme.shapes.extraLarge
    val buttonBrush = if (isLoggedIn) {
        Brush.horizontalGradient(listOf(colors.primary, colors.secondary))
    } else {
        Brush.horizontalGradient(listOf(colors.primaryContainer, colors.secondaryContainer))
    }
    val contentColor = if (isLoggedIn) colors.onPrimary else colors.onPrimaryContainer

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(buttonBrush)
            .border(
                width = 1.dp,
                color = if (isLoggedIn) colors.primary.copy(alpha = 0.25f) else colors.primary.copy(alpha = 0.35f),
                shape = shape,
            )
            .semantics {
                role = Role.Button
                contentDescription = cd
                onClick {
                    currentOnTap()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var triggeredDebug = false
                    val progressJob = scope.launch {
                        val start = System.currentTimeMillis()
                        while (true) {
                            val elapsed = System.currentTimeMillis() - start
                            val p = (elapsed.toFloat() / DEBUG_HOLD_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                            holdProgress = p
                            if (elapsed >= DEBUG_HOLD_DURATION_MS) {
                                triggeredDebug = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnLongPress()
                                break
                            }
                            delay(HOLD_TICK_MS)
                        }
                    }

                    val up = waitForUpOrCancellation()
                    progressJob.cancel()
                    holdProgress = 0f
                    if (up != null && !triggeredDebug) {
                        currentOnTap()
                    }
                }
            }
            .testTag("web_icon_button"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isLoggedIn) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(color = colors.tertiary, shape = CircleShape),
                )
            }
            Icon(
                imageVector = if (isLoggedIn) {
                    Icons.Rounded.Language
                } else {
                    Icons.AutoMirrored.Rounded.Login
                },
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (holdProgress > 0f) {
            val indicatorColor = colors.primary
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = 3.dp.toPx()
                val y = size.height - strokePx / 2f
                drawLine(
                    color = indicatorColor,
                    start = Offset(0f, y),
                    end = Offset(size.width * holdProgress, y),
                    strokeWidth = strokePx,
                )
            }
        }
    }
}

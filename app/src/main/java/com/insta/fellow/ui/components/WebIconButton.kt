package com.insta.fellow.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.BorderSubtle
import com.insta.fellow.ui.theme.SurfaceCard
import com.insta.fellow.ui.theme.TextSecondary
import com.insta.fellow.ui.theme.VioletLight
import com.insta.fellow.ui.theme.VioletPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEBUG_HOLD_DURATION_MS = 3_000L
private const val HOLD_TICK_MS = 50L

/**
 * Globe/Web button with a 48dp touch target:
 * - Short tap opens the Chrome-style Instagram Web browser directly.
 * - Holding for 3 full seconds displays a radial progress ring and opens the debug log menu.
 */
@Composable
fun WebIconButton(
    isLoggedIn: Boolean,
    onTap: () -> Unit,
    onLongPressDebug: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPressDebug)
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val cd = stringResource(R.string.cd_open_web)

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(SurfaceCard)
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
        Canvas(modifier = Modifier.size(44.dp)) {
            drawCircle(
                color = BorderSubtle,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            if (holdProgress > 0f) {
                drawArc(
                    color = VioletPrimary,
                    startAngle = -90f,
                    sweepAngle = holdProgress * 360f,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = null,
            tint = if (isLoggedIn) VioletLight else TextSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

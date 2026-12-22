package com.insta.fellow.ui.unfollow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.insta.fellow.R
import com.insta.fellow.ui.theme.AppMonoFontFamily
import com.insta.fellow.unfollow.UnfollowConfig
import com.insta.fellow.unfollow.UnfollowStep
import com.insta.fellow.unfollow.UnfollowUiState

@Composable
fun UnfollowControlSheet(
    state: UnfollowUiState,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit,
    onOpenLog: () -> Unit,
    onCooldownChanged: (Int) -> Unit = {},
    onMaxPerSessionChanged: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surfaceContainerLow,
        tonalElevation = 3.dp,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedContent(
                targetState = when {
                    !state.isLoggedIn && !state.isRunning -> SheetMode.LOGIN
                    state.step == UnfollowStep.ACTION_BLOCKED -> SheetMode.BLOCKED
                    state.step == UnfollowStep.SESSION_LIMIT_REACHED -> SheetMode.LIMIT
                    state.step == UnfollowStep.COMPLETED -> SheetMode.COMPLETED
                    state.isRunning || state.step == UnfollowStep.PAUSED -> SheetMode.ACTIVE
                    else -> SheetMode.READY
                },
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "control_sheet_mode",
            ) { mode ->
                when (mode) {
                    SheetMode.LOGIN -> LoginRequiredContent(
                        onOpenLog = onOpenLog,
                        logCount = state.activityLog.size,
                    )
                    SheetMode.READY -> ReadyContent(
                        state = state,
                        onStart = onStartOrResume,
                        onOpenLog = onOpenLog,
                        onCooldownChanged = onCooldownChanged,
                        onMaxPerSessionChanged = onMaxPerSessionChanged,
                    )
                    SheetMode.ACTIVE -> ActiveQueueContent(
                        state = state,
                        onPause = onPause,
                        onResume = onStartOrResume,
                        onSkip = onSkip,
                        onStop = onStop,
                        onOpenLog = onOpenLog,
                        onCooldownChanged = onCooldownChanged,
                        onMaxPerSessionChanged = onMaxPerSessionChanged,
                    )
                    SheetMode.BLOCKED -> BlockedContent(
                        state = state,
                        onResume = onStartOrResume,
                        onStop = onStop,
                        onOpenLog = onOpenLog,
                    )
                    SheetMode.LIMIT -> SummaryBannerContent(
                        title = stringResource(
                            R.string.step_session_limit,
                            state.unfollowedCount,
                            UnfollowConfig.formatSessionLimit(state.maxPerSession),
                        ),
                        body = stringResource(R.string.session_limit_desc, state.maxPerSession),
                        onDone = onDone,
                        onOpenLog = onOpenLog,
                        logCount = state.activityLog.size,
                    )
                    SheetMode.COMPLETED -> SummaryBannerContent(
                        title = stringResource(R.string.step_completed),
                        body = stringResource(
                            R.string.completed_desc,
                            state.unfollowedCount,
                            state.skippedCount,
                        ),
                        onDone = onDone,
                        onOpenLog = onOpenLog,
                        logCount = state.activityLog.size,
                    )
                }
            }
        }
    }
}

private enum class SheetMode { LOGIN, READY, ACTIVE, BLOCKED, LIMIT, COMPLETED }

@Composable
private fun LoginRequiredContent(
    onOpenLog: () -> Unit,
    logCount: Int,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(colors.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.login_prompt_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(R.string.login_prompt_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("start_unfollow_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_start_unfollow),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (logCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                LogChipButton(count = logCount, onClick = onOpenLog)
            }
        }
    }
}

@Composable
private fun ReadyContent(
    state: UnfollowUiState,
    onStart: () -> Unit,
    onOpenLog: () -> Unit,
    onCooldownChanged: (Int) -> Unit,
    onMaxPerSessionChanged: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val range = UnfollowConfig.cooldownRangeSec(state.cooldownBaseSeconds)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(
                    R.string.queue_ready_subtitle,
                    state.remainingQueue.size,
                    UnfollowConfig.formatSessionLimit(state.maxPerSession),
                    range.first,
                    range.last,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.msg_webview_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        SessionLimitSliderSection(
            maxPerSession = state.maxPerSession,
            remainingQueueCount = state.remainingQueue.size,
            onValueChange = onMaxPerSessionChanged,
        )
        CooldownSliderSection(
            baseSeconds = state.cooldownBaseSeconds,
            onValueChange = onCooldownChanged,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onStart,
                enabled = state.remainingQueue.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("start_unfollow_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_start_unfollow),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            LogChipButton(count = state.activityLog.size, onClick = onOpenLog)
        }
    }
}

@Composable
private fun ActiveQueueContent(
    state: UnfollowUiState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onOpenLog: () -> Unit,
    onCooldownChanged: (Int) -> Unit,
    onMaxPerSessionChanged: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val target = state.currentUsername ?: ""
    val stepLabel = when (state.step) {
        UnfollowStep.OPENING_INSTAGRAM -> stringResource(R.string.step_opening_instagram)
        UnfollowStep.OPENING_PROFILE -> stringResource(R.string.step_opening_profile)
        UnfollowStep.OPENING_FOLLOWING -> stringResource(R.string.step_opening_following)
        UnfollowStep.SEARCHING_USER -> stringResource(R.string.step_searching_user, target)
        UnfollowStep.OPENING_USER_PROFILE -> stringResource(R.string.step_opening_user_profile, target)
        UnfollowStep.CLICKING_FOLLOWING -> stringResource(R.string.step_clicking_following)
        UnfollowStep.CONFIRMING_UNFOLLOW -> stringResource(R.string.step_confirming_unfollow)
        UnfollowStep.RETURNING_TO_LIST -> stringResource(R.string.step_returning_to_list)
        UnfollowStep.WAITING_COOLDOWN -> stringResource(
            R.string.step_waiting_cooldown,
            state.cooldownSecondsLeft,
        )
        UnfollowStep.PAUSED -> state.statusDetail ?: stringResource(R.string.step_paused)
        else -> stringResource(R.string.step_idle)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.isRunning && state.step != UnfollowStep.WAITING_COOLDOWN) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = if (state.step == UnfollowStep.WAITING_COOLDOWN) {
                        colors.primary
                    } else {
                        colors.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stepLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (target.isNotEmpty()) {
                    Text(
                        text = "@$target",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = AppMonoFontFamily,
                            fontSize = 12.sp,
                        ),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LogChipButton(count = state.activityLog.size, onClick = onOpenLog)
        }

        if (state.step == UnfollowStep.WAITING_COOLDOWN && state.cooldownTotalSeconds > 0) {
            val progress = (state.cooldownSecondsLeft.toFloat() / state.cooldownTotalSeconds.toFloat())
                .coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
            )
        }

        Text(
            text = stringResource(
                R.string.queue_stats_format,
                state.unfollowedCount,
                UnfollowConfig.formatSessionLimit(state.maxPerSession),
                state.skippedCount,
                state.remainingQueue.size,
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = AppMonoFontFamily),
            color = colors.onSurfaceVariant,
        )

        if (!state.isRunning) {
            SessionLimitSliderSection(
                maxPerSession = state.maxPerSession,
                remainingQueueCount = state.remainingQueue.size,
                onValueChange = onMaxPerSessionChanged,
            )
            CooldownSliderSection(
                baseSeconds = state.cooldownBaseSeconds,
                onValueChange = onCooldownChanged,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.isRunning) {
                OutlinedButton(
                    onClick = onPause,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pause_unfollow_button"),
                ) {
                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_pause),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Button(
                    onClick = onResume,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("resume_unfollow_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_resume),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            OutlinedButton(
                onClick = onSkip,
                enabled = state.currentUsername != null,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("skip_unfollow_button"),
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.action_skip),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onStop,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("stop_unfollow_button"),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.action_stop),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BlockedContent(
    state: UnfollowUiState,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onOpenLog: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.step_action_blocked),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.error,
                )
                Text(
                    text = state.statusDetail ?: stringResource(R.string.action_blocked_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onResume,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("resume_after_block_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_resume),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onStop,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_stop),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LogChipButton(count = state.activityLog.size, onClick = onOpenLog)
        }
    }
}

@Composable
private fun SummaryBannerContent(
    title: String,
    body: String,
    onDone: () -> Unit,
    onOpenLog: () -> Unit,
    logCount: Int,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onDone,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("done_unfollow_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_done),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LogChipButton(count = logCount, onClick = onOpenLog)
        }
    }
}

@Composable
private fun LogChipButton(
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("open_activity_log_button"),
    ) {
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = stringResource(R.string.activity_log_title),
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        if (count > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = AppMonoFontFamily),
                color = colors.primary,
            )
        }
    }
}

@Composable
private fun SessionLimitSliderSection(
    maxPerSession: Int,
    remainingQueueCount: Int,
    onValueChange: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val isUnlimited = UnfollowConfig.isUnlimitedSession(maxPerSession)
    val maxQueueTarget = if (remainingQueueCount > 0) {
        UnfollowConfig.normalizeSessionLimit(remainingQueueCount)
    } else {
        0
    }
    val isMaxSelected = remainingQueueCount > 0 && !isUnlimited && maxPerSession == maxQueueTarget

    var inputText by remember {
        mutableStateOf(if (isUnlimited) "" else maxPerSession.toString())
    }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(maxPerSession, isFocused) {
        if (!isFocused) {
            val expected = if (isUnlimited) "" else maxPerSession.toString()
            if (inputText != expected) {
                inputText = expected
            }
        }
    }

    val commitTypedLimit: () -> Unit = {
        val parsed = inputText.toIntOrNull()
        val next = if (inputText.isBlank() || parsed == 0) {
            UnfollowConfig.SESSION_LIMIT_UNLIMITED
        } else if (parsed != null) {
            UnfollowConfig.normalizeSessionLimit(parsed)
        } else {
            maxPerSession
        }
        inputText = if (UnfollowConfig.isUnlimitedSession(next)) "" else next.toString()
        onValueChange(next)
    }

    val sliderValue = if (isUnlimited) {
        UnfollowConfig.SESSION_LIMIT_SLIDER_UNLIMITED_POS.toFloat()
    } else {
        maxPerSession.coerceIn(UnfollowConfig.SESSION_LIMIT_MIN, UnfollowConfig.SESSION_LIMIT_MAX).toFloat()
    }

    val inputCd = stringResource(R.string.cd_session_limit_input)
    val maxCd = stringResource(R.string.cd_session_limit_max, remainingQueueCount)
    val unlimitedCd = stringResource(R.string.cd_session_limit_unlimited)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.session_limit_slider_label,
                    UnfollowConfig.formatSessionLimit(maxPerSession),
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = AppMonoFontFamily),
                color = colors.secondary,
                modifier = Modifier.testTag("session_limit_slider_label"),
            )
            Text(
                text = "${UnfollowConfig.SESSION_LIMIT_MIN}–∞",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFontFamily),
                color = colors.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = colors.surfaceContainerLowest,
                border = BorderStroke(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) colors.secondary else colors.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "∞",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = AppMonoFontFamily,
                            ),
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(5)
                            inputText = digits
                            val parsed = digits.toIntOrNull()
                            when {
                                digits.isEmpty() -> onValueChange(UnfollowConfig.SESSION_LIMIT_UNLIMITED)
                                parsed == 0 -> onValueChange(UnfollowConfig.SESSION_LIMIT_UNLIMITED)
                                parsed != null && parsed >= UnfollowConfig.SESSION_LIMIT_MIN -> {
                                    onValueChange(UnfollowConfig.normalizeSessionLimit(parsed))
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = AppMonoFontFamily,
                            color = colors.onSurface,
                            textAlign = TextAlign.Center,
                        ),
                        cursorBrush = SolidColor(colors.secondary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                commitTypedLimit()
                                focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                val wasFocused = isFocused
                                isFocused = focusState.isFocused
                                if (wasFocused && !focusState.isFocused) {
                                    commitTypedLimit()
                                }
                            }
                            .semantics { contentDescription = inputCd }
                            .testTag("session_limit_input"),
                    )
                }
            }

            Surface(
                onClick = {
                    if (remainingQueueCount > 0) {
                        focusManager.clearFocus()
                        val target = UnfollowConfig.normalizeSessionLimit(remainingQueueCount)
                        inputText = target.toString()
                        onValueChange(target)
                    }
                },
                enabled = remainingQueueCount > 0,
                shape = MaterialTheme.shapes.medium,
                color = if (isMaxSelected) colors.secondaryContainer else colors.surfaceContainerLowest,
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        remainingQueueCount <= 0 -> colors.outlineVariant.copy(alpha = 0.5f)
                        isMaxSelected -> colors.secondary.copy(alpha = 0.6f)
                        else -> colors.outlineVariant
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = maxCd }
                    .testTag("session_limit_max_button"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (remainingQueueCount > 0) {
                            stringResource(R.string.session_limit_max_count, remainingQueueCount)
                        } else {
                            stringResource(R.string.session_limit_max)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            remainingQueueCount <= 0 -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                            isMaxSelected -> colors.onSecondaryContainer
                            else -> colors.onSurface
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                onClick = {
                    focusManager.clearFocus()
                    inputText = ""
                    onValueChange(UnfollowConfig.SESSION_LIMIT_UNLIMITED)
                },
                shape = MaterialTheme.shapes.medium,
                color = if (isUnlimited) colors.secondaryContainer else colors.surfaceContainerLowest,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isUnlimited) colors.secondary.copy(alpha = 0.6f) else colors.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = unlimitedCd }
                    .testTag("session_limit_unlimited_button"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "∞",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = AppMonoFontFamily,
                        ),
                        color = if (isUnlimited) colors.onSecondaryContainer else colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }

        Slider(
            value = sliderValue,
            onValueChange = {
                focusManager.clearFocus()
                val rounded = kotlin.math.round(it).toInt()
                val next = if (rounded >= UnfollowConfig.SESSION_LIMIT_SLIDER_UNLIMITED_POS) {
                    UnfollowConfig.SESSION_LIMIT_UNLIMITED
                } else {
                    rounded
                }
                inputText = if (UnfollowConfig.isUnlimitedSession(next)) "" else next.toString()
                onValueChange(next)
            },
            valueRange = UnfollowConfig.SESSION_LIMIT_MIN.toFloat()..UnfollowConfig.SESSION_LIMIT_SLIDER_UNLIMITED_POS.toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("session_limit_slider"),
        )
    }
}

@Composable
private fun CooldownSliderSection(
    baseSeconds: Int,
    onValueChange: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val range = UnfollowConfig.cooldownRangeSec(baseSeconds)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(
                R.string.cooldown_slider_label,
                baseSeconds,
                range.first,
                range.last,
            ),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = AppMonoFontFamily),
            color = colors.primary,
            modifier = Modifier.testTag("cooldown_slider_label"),
        )
        Slider(
            value = baseSeconds.toFloat(),
            onValueChange = { onValueChange(kotlin.math.round(it).toInt()) },
            valueRange = UnfollowConfig.COOLDOWN_BASE_MIN_SEC.toFloat()..UnfollowConfig.COOLDOWN_BASE_MAX_SEC.toFloat(),
            steps = (UnfollowConfig.COOLDOWN_BASE_MAX_SEC - UnfollowConfig.COOLDOWN_BASE_MIN_SEC) - 1,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("cooldown_slider"),
        )
    }
}

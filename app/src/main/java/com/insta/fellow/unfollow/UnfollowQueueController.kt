package com.insta.fellow.unfollow

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class QueueCommand {
    PAUSE,
    RESUME,
    STOP,
}

data class QueueNotificationSnapshot(
    val active: Boolean = false,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isActionBlocked: Boolean = false,
    val currentUsername: String? = null,
    val statusText: String = "",
    val unfollowedCount: Int = 0,
    val maxPerSession: Int = UnfollowConfig.MAX_UNFOLLOWS_PER_SESSION,
    val skippedCount: Int = 0,
    val remainingCount: Int = 0,
    val cooldownSecondsLeft: Int = 0,
    val cooldownTotalSeconds: Int = 0,
)

/**
 * Process-local bridge between [UnfollowViewModel] and [UnfollowQueueService].
 * Keeps the foreground service decoupled from Activity, Compose, and WebView references.
 */
object UnfollowQueueController {

    private val _snapshot = MutableStateFlow(QueueNotificationSnapshot())
    val snapshot: StateFlow<QueueNotificationSnapshot> = _snapshot.asStateFlow()

    private val _commands = MutableSharedFlow<QueueCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<QueueCommand> = _commands.asSharedFlow()

    fun updateSnapshot(next: QueueNotificationSnapshot) {
        _snapshot.value = next
    }

    fun emitCommand(command: QueueCommand) {
        _commands.tryEmit(command)
    }

    fun clear() {
        _snapshot.value = QueueNotificationSnapshot()
    }
}

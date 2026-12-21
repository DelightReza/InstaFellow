package com.insta.fellow.debug

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DebugTag {
    WEB,
    AUTH,
    JS,
    QUEUE,
    ERROR,
}

data class DebugLogEntry(
    val id: Long,
    val timestampMs: Long,
    val tag: DebugTag,
    val message: String,
)

/**
 * Lightweight in-memory diagnostic logger for the hidden 3-second Web-icon debug menu.
 * Never records passwords, raw session cookies, or sensitive form input values.
 */
object DebugLogger {

    private const val MAX_ENTRIES = 300
    private var nextId = 1L

    private val _entries = MutableStateFlow<List<DebugLogEntry>>(emptyList())
    val entries: StateFlow<List<DebugLogEntry>> = _entries.asStateFlow()

    private val _activeUserAgent = MutableStateFlow("")
    val activeUserAgent: StateFlow<String> = _activeUserAgent.asStateFlow()

    @Synchronized
    fun log(tag: DebugTag, message: String) {
        val safeMessage = sanitize(message)
        val entry = DebugLogEntry(
            id = nextId++,
            timestampMs = System.currentTimeMillis(),
            tag = tag,
            message = safeMessage,
        )
        _entries.update { current ->
            val next = ArrayList<DebugLogEntry>(minOf(current.size + 1, MAX_ENTRIES))
            next.add(entry)
            val copyCount = minOf(current.size, MAX_ENTRIES - 1)
            for (i in 0 until copyCount) {
                next.add(current[i])
            }
            next
        }
    }

    fun setActiveUserAgent(ua: String) {
        _activeUserAgent.value = ua
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
    }

    internal fun sanitize(message: String): String {
        return message
            .replace(Regex("""(sessionid=)[^;\s]+""", RegexOption.IGNORE_CASE), "$1[REDACTED]")
            .replace(Regex("""(csrftoken=)[^;\s]+""", RegexOption.IGNORE_CASE), "$1[REDACTED]")
            .replace(Regex("""(password=)[^&\s]+""", RegexOption.IGNORE_CASE), "$1[REDACTED]")
            .take(500)
    }

    /**
     * Filters out known harmless Chromium/Instagram header warnings so the debug log
     * focuses on actionable auth, navigation, queue, and JavaScript runtime issues.
     */
    internal fun isHarmlessBrowserNoise(message: String): Boolean {
        val lower = message.lowercase(Locale.US)
        return HARMLESS_CONSOLE_PATTERNS.any { it in lower }
    }

    private val HARMLESS_CONSOLE_PATTERNS = listOf(
        "error with permissions-policy header: unrecognized feature:",
        "permissions policy violation: unload is not allowed",
        "origin trial controlled feature not enabled",
    )

    fun formatReport(
        appVersion: String,
        packageName: String,
        isLoggedIn: Boolean,
        cookieKeys: List<String>,
        currentUrl: String,
    ): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("=== InstaFellow Debug Report ===")
        sb.appendLine("App: $packageName v$appVersion")
        sb.appendLine("Logged in: $isLoggedIn")
        sb.appendLine("Cookie keys: ${if (cookieKeys.isEmpty()) "(none)" else cookieKeys.joinToString(", ")}")
        sb.appendLine("Current URL: $currentUrl")
        sb.appendLine("User-Agent: ${_activeUserAgent.value.ifBlank { "(not initialized)" }}")
        sb.appendLine("Entries: ${_entries.value.size}")
        sb.appendLine("--- Logs (newest first) ---")
        _entries.value.forEach { entry ->
            sb.appendLine("[${fmt.format(Date(entry.timestampMs))}] [${entry.tag.name}] ${entry.message}")
        }
        return sb.toString()
    }
}

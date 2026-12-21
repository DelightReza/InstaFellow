package com.insta.fellow.logic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Pure Kotlin port of src/logic/follows.ts and FileButton's export parser.
 * Supports both Instagram JSON export schemas ("value" and "title") and HTML exports.
 */
object FollowsLogic {

    private val USERNAME_KEYS = listOf("value", "title")

    private val RESERVED_INSTAGRAM_PATHS = setOf(
        "accounts",
        "explore",
        "reels",
        "reel",
        "stories",
        "direct",
        "p",
        "tv",
        "legal",
        "privacy",
        "safety",
        "about",
        "download",
        "developer",
        "directory",
        "lite",
        "terms",
        "help",
    )

    private val INSTAGRAM_PROFILE_HREF_RE = Regex(
        pattern = """^https?://(?:www\.)?instagram\.com/(_u/)?([A-Za-z0-9._]{1,30})/?(?:[?#].*)?$""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val VALID_USERNAME_RE = Regex("""^[A-Za-z0-9._]{1,30}$""")

    private val ANCHOR_TAG_RE = Regex(
        pattern = """<a\b[^>]*\bhref\s*=\s*(?:"([^"]*)"|'([^']*)')[^>]*>([\s\S]*?)</a>""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val HTML_TAG_RE = Regex("""<[^>]*>""")

    private val HAS_HTML_TAG_RE = Regex(
        pattern = """<[a-z][\s\S]*>""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    /**
     * Recursively collects all string values associated with [key] inside a JSON tree.
     */
    fun getUsernames(data: JsonElement, key: String): List<String> {
        val usernames = mutableListOf<String>()
        collectUsernames(data, key, usernames)
        return usernames
    }

    private fun collectUsernames(node: JsonElement, key: String, out: MutableList<String>) {
        when (node) {
            is JsonArray -> {
                for (item in node) {
                    collectUsernames(item, key, out)
                }
            }
            is JsonObject -> {
                for ((objKey, value) in node) {
                    if (objKey == key) {
                        val primitive = value as? JsonPrimitive
                        if (primitive != null && primitive.isString) {
                            primitive.contentOrNull?.let { out.add(it) }
                        }
                    } else {
                        collectUsernames(value, key, out)
                    }
                }
            }
            is JsonPrimitive -> Unit
        }
    }

    /**
     * Extracts Instagram usernames from HTML export anchor tags, skipping reserved paths
     * and deduplicating while preserving first-seen order.
     */
    fun parseHtmlUsernames(html: String): List<String> {
        val usernames = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        for (match in ANCHOR_TAG_RE.findAll(html)) {
            val href = (match.groups[1]?.value ?: match.groups[2]?.value ?: "").trim()
            val hrefMatch = INSTAGRAM_PROFILE_HREF_RE.find(href) ?: continue

            val hasUserPrefix = !hrefMatch.groups[1]?.value.isNullOrEmpty()
            val urlUsername = hrefMatch.groups[2]?.value ?: continue

            if (!hasUserPrefix && urlUsername.lowercase() in RESERVED_INSTAGRAM_PATHS) {
                continue
            }

            val innerHtml = match.groups[3]?.value.orEmpty()
            val rawText = innerHtml
                .replace(HTML_TAG_RE, "")
                .trim()
                .removePrefix("@")

            val username = if (VALID_USERNAME_RE.matches(rawText)) rawText else urlUsername
            if (username.isNotEmpty() && seen.add(username)) {
                usernames.add(username)
            }
        }

        return usernames
    }

    /**
     * Extracts usernames from a parsed [JsonElement] export.
     * Supports string arrays directly, or tries candidate keys ("value", then "title").
     */
    fun extractUsernames(data: JsonElement): List<String> {
        if (data is JsonArray &&
            data.isNotEmpty() &&
            data.all { it is JsonPrimitive && it.isString }
        ) {
            return data.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        }
        for (key in USERNAME_KEYS) {
            val names = getUsernames(data, key).filter { it.isNotEmpty() }
            if (names.isNotEmpty()) return names
        }
        return emptyList()
    }

    /**
     * Extracts usernames from an HTML string export.
     */
    fun extractUsernames(html: String): List<String> = parseHtmlUsernames(html)

    /**
     * Validates that [username] matches Instagram's username character and length rules.
     */
    fun isValidUsername(username: String): Boolean = VALID_USERNAME_RE.matches(username)

    /**
     * Parses a comma-, semicolon-, or whitespace-separated username list (stripping optional `@`),
     * returning deduplicated valid usernames (preserving first-seen order) and any invalid tokens.
     */
    fun parseUsernameListInput(raw: String): Pair<List<String>, List<String>> {
        val tokens = raw.split(Regex("""[\s,;]+"""))
            .map { it.trim().removePrefix("@") }
            .filter { it.isNotEmpty() }
        val valid = mutableListOf<String>()
        val seenValid = mutableSetOf<String>()
        val invalid = mutableListOf<String>()
        for (token in tokens) {
            if (isValidUsername(token)) {
                if (seenValid.add(token.lowercase())) {
                    valid.add(token)
                }
            } else {
                invalid.add(token)
            }
        }
        return valid to invalid
    }

    /**
     * Returns usernames present in [following] that are not in [followers]
     * and not in [excludedUsernames] (matched case-insensitively).
     */
    fun compareFollows(
        followers: List<String>,
        following: List<String>,
        excludedUsernames: Set<String> = emptySet(),
    ): List<String> {
        val followerSet = followers.toSet()
        if (excludedUsernames.isEmpty()) {
            return following.filter { it !in followerSet }
        }
        val excludedLower = excludedUsernames.mapTo(HashSet()) { it.lowercase() }
        return following.filter { it !in followerSet && it.lowercase() !in excludedLower }
    }

    /**
     * Convenience overload comparing raw parsed JSON exports.
     */
    fun compareFollows(followers: JsonElement, following: JsonElement): List<String> =
        compareFollows(extractUsernames(followers), extractUsernames(following))

    /**
     * Parses a single Instagram export file (JSON or HTML) based on its extension,
     * with content-based fallback when the extension is unrecognized.
     *
     * @throws IllegalArgumentException if the file is not valid JSON or HTML.
     */
    fun parseExportFile(fileName: String, content: String): List<String> {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".json") -> {
                val parsed = parseStrictJson(content)
                extractUsernames(parsed)
            }
            lower.endsWith(".html") || lower.endsWith(".htm") -> {
                if (!HAS_HTML_TAG_RE.containsMatchIn(content)) {
                    throw IllegalArgumentException("Invalid HTML")
                }
                parseHtmlUsernames(content)
            }
            else -> {
                try {
                    extractUsernames(parseStrictJson(content))
                } catch (_: Exception) {
                    if (HAS_HTML_TAG_RE.containsMatchIn(content)) {
                        parseHtmlUsernames(content)
                    } else {
                        throw IllegalArgumentException("Invalid JSON or HTML")
                    }
                }
            }
        }
    }

    /**
     * Merges and deduplicates usernames extracted from multiple export files.
     */
    fun parseExportFiles(files: List<Pair<String, String>>): List<String> {
        val merged = LinkedHashSet<String>()
        for ((name, content) in files) {
            merged.addAll(parseExportFile(name, content))
        }
        return merged.toList()
    }

    private fun parseStrictJson(content: String): JsonElement {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Empty JSON")
        }
        return Json.parseToJsonElement(trimmed)
    }
}

package com.insta.fellow.logic

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class FollowsLogicTest {

    private val emptyFollowers = "[]"
    private val emptyFollowing = """{ "relationships_following": [] }"""

    private val sampleFollowersJson = """
        [
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/sushitrash", "value": "sushitrash", "timestamp": 8520077333 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/thinkaboutzu", "value": "thinkaboutzu", "timestamp": 9858426026 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/88rising", "value": "88rising", "timestamp": 5222847550 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/keshi", "value": "keshi", "timestamp": 6677748439 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/jennierubyjane", "value": "jennierubyjane", "timestamp": 3029607921 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/tenzofficial", "value": "tenzofficial", "timestamp": 1404708959 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/champagnepapi", "value": "champagnepapi", "timestamp": 9166731223 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/lalalalisa_m", "value": "lalalalisa_m", "timestamp": 1683346722 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/m.by__sana", "value": "by__sana", "timestamp": 1381455950 }] },
          { "title": "", "media_list_data": [], "string_list_data": [{ "href": "https://www.instagram.com/newjeans_official", "value": "newjeans_official", "timestamp": 1381455950 }] }
        ]
    """.trimIndent()

    private val sampleFollowingJson = """
        {
          "relationships_following": [
            { "title": "keshi", "string_list_data": [{ "href": "https://www.instagram.com/_u/keshi", "timestamp": 6853639355 }] },
            { "title": "illenium", "string_list_data": [{ "href": "https://www.instagram.com/_u/illenium", "timestamp": 2830513921 }] },
            { "title": "tenzofficial", "string_list_data": [{ "href": "https://www.instagram.com/_u/tenzofficial", "timestamp": 9952597983 }] },
            { "title": "nfl", "string_list_data": [{ "href": "https://www.instagram.com/_u/nfl", "timestamp": 1998358970 }] },
            { "title": "brianimanuel", "string_list_data": [{ "href": "https://www.instagram.com/_u/brianimanuel", "timestamp": 8227347190 }] },
            { "title": "champagnepapi", "string_list_data": [{ "href": "https://www.instagram.com/_u/champagnepapi", "timestamp": 6853639355 }] },
            { "title": "thinkaboutzu", "string_list_data": [{ "href": "https://www.instagram.com/_u/thinkaboutzu", "timestamp": 2830513921 }] },
            { "title": "faker", "string_list_data": [{ "href": "https://www.instagram.com/_u/faker", "timestamp": 9952597983 }] },
            { "title": "nba", "string_list_data": [{ "href": "https://www.instagram.com/_u/nba", "timestamp": 1998358970 }] },
            { "title": "_chaechae_1", "string_list_data": [{ "href": "https://www.instagram.com/_u/_chaechae_1", "timestamp": 8227347190 }] },
            { "title": "newjeans_official", "string_list_data": [{ "href": "https://www.instagram.com/_u/newjeans_official", "timestamp": 8227347190 }] },
            { "title": "jaytatum0", "string_list_data": [{ "href": "https://www.instagram.com/_u/jaytatum0", "timestamp": 8227347190 }] }
          ]
        }
    """.trimIndent()

    private val expectedFollowers = listOf(
        "sushitrash", "thinkaboutzu", "88rising", "keshi", "jennierubyjane",
        "tenzofficial", "champagnepapi", "lalalalisa_m", "by__sana", "newjeans_official",
    ).sorted()

    private val expectedFollowing = listOf(
        "keshi", "illenium", "tenzofficial", "nfl", "brianimanuel", "champagnepapi",
        "thinkaboutzu", "faker", "nba", "_chaechae_1", "newjeans_official", "jaytatum0",
    ).sorted()

    private val expectedDiff = listOf(
        "illenium", "nfl", "brianimanuel", "faker", "nba", "_chaechae_1", "jaytatum0",
    ).sorted()

    private val sampleFollowersHtml = """
        <!DOCTYPE html>
        <html>
          <body>
            <div class="_a6-p">
              <div><a target="_blank" href="https://www.instagram.com/keshi">keshi</a></div>
              <div><a target="_blank" href="https://www.instagram.com/m.by__sana">by__sana</a></div>
              <div><a href="https://help.instagram.com/12345">Help Center</a></div>
              <div><a href="https://www.instagram.com/explore/">Explore</a></div>
            </div>
          </body>
        </html>
    """.trimIndent()

    private val sampleFollowingHtml = """
        <!DOCTYPE html>
        <html>
          <body>
            <div class="_a6-p">
              <div><a target="_blank" href="https://www.instagram.com/_u/keshi">https://www.instagram.com/_u/keshi</a></div>
              <div><a target="_blank" href="https://www.instagram.com/_u/illenium/">illenium</a></div>
              <div><a target="_blank" href='https://instagram.com/_u/_chaechae_1?hl=en'>https://instagram.com/_u/_chaechae_1?hl=en</a></div>
            </div>
          </body>
        </html>
    """.trimIndent()

    @Test
    fun getUsernames_emptyExportsAndMissingKey() {
        assertEquals(emptyList<String>(), FollowsLogic.getUsernames(Json.parseToJsonElement(emptyFollowers), "value"))
        assertEquals(emptyList<String>(), FollowsLogic.getUsernames(Json.parseToJsonElement(emptyFollowing), "value"))
        assertEquals(emptyList<String>(), FollowsLogic.getUsernames(Json.parseToJsonElement(sampleFollowersJson), "key"))
    }

    @Test
    fun getUsernames_extractsFollowersAndFollowing() {
        val followers = FollowsLogic.getUsernames(Json.parseToJsonElement(sampleFollowersJson), "value").sorted()
        val following = FollowsLogic.getUsernames(Json.parseToJsonElement(sampleFollowingJson), "title")
            .filter { it.isNotEmpty() }
            .sorted()
        assertEquals(expectedFollowers, followers)
        assertEquals(expectedFollowing, following)
    }

    @Test
    fun extractUsernames_jsonAndHtml() {
        assertEquals(emptyList<String>(), FollowsLogic.extractUsernames(Json.parseToJsonElement(emptyFollowers)))
        assertEquals(emptyList<String>(), FollowsLogic.extractUsernames(Json.parseToJsonElement(emptyFollowing)))
        assertEquals(expectedFollowers, FollowsLogic.extractUsernames(Json.parseToJsonElement(sampleFollowersJson)).sorted())
        assertEquals(expectedFollowing, FollowsLogic.extractUsernames(Json.parseToJsonElement(sampleFollowingJson)).sorted())
        assertEquals(listOf("keshi", "by__sana"), FollowsLogic.extractUsernames(sampleFollowersHtml))
        assertEquals(listOf("keshi", "illenium", "_chaechae_1"), FollowsLogic.extractUsernames(sampleFollowingHtml))
    }

    @Test
    fun parseHtmlUsernames_handlesEmptyAndDuplicates() {
        assertEquals(emptyList<String>(), FollowsLogic.parseHtmlUsernames("<html><body><p>Empty</p></body></html>"))
        val html = """
            <a href="https://www.instagram.com/keshi">keshi</a>
            <a href="https://www.instagram.com/_u/keshi">https://www.instagram.com/_u/keshi</a>
        """.trimIndent()
        assertEquals(listOf("keshi"), FollowsLogic.parseHtmlUsernames(html))
    }

    @Test
    fun compareFollows_jsonAndHtml() {
        val emptyF = Json.parseToJsonElement(emptyFollowers)
        val emptyG = Json.parseToJsonElement(emptyFollowing)
        val followers = Json.parseToJsonElement(sampleFollowersJson)
        val following = Json.parseToJsonElement(sampleFollowingJson)

        assertEquals(emptyList<String>(), FollowsLogic.compareFollows(emptyF, emptyG))
        assertEquals(emptyList<String>(), FollowsLogic.compareFollows(followers, emptyG))
        assertEquals(expectedFollowing, FollowsLogic.compareFollows(emptyF, following).sorted())
        assertEquals(expectedDiff, FollowsLogic.compareFollows(followers, following).sorted())

        val htmlFollowers = FollowsLogic.extractUsernames(sampleFollowersHtml)
        val htmlFollowing = FollowsLogic.extractUsernames(sampleFollowingHtml)
        assertEquals(listOf("illenium", "_chaechae_1"), FollowsLogic.compareFollows(htmlFollowers, htmlFollowing))
    }

    @Test(expected = Exception::class)
    fun parseExportFile_rejectsInvalidJson() {
        FollowsLogic.parseExportFile("invalid.json", "{\n  12: 2a\n}\nx")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseExportFile_rejectsPlainTextHtml() {
        FollowsLogic.parseExportFile("followers_1.html", "not html content")
    }

    @Test
    fun parseExportFiles_mergesAndDeduplicates() {
        val merged = FollowsLogic.parseExportFiles(
            listOf(
                "followers_1.json" to sampleFollowersJson,
                "followers_2.html" to sampleFollowersHtml,
            ),
        )
        assertEquals(expectedFollowers.size, merged.size)
        assertEquals(expectedFollowers, merged.sorted())
    }

    @Test
    fun compareFollows_excludesSavedDisabledAccountsCaseInsensitively() {
        val followers = listOf("alice")
        val following = listOf("alice", "DeletedUser", "bob", "old.account")
        val excluded = setOf("deleteduser", "OLD.ACCOUNT")
        assertEquals(
            listOf("bob"),
            FollowsLogic.compareFollows(followers, following, excluded),
        )
    }

    @Test
    fun parseUsernameListInput_splitsStripsAtDeduplicatesAndReportsInvalid() {
        val (valid, invalid) = FollowsLogic.parseUsernameListInput(
            "@BestFriend, creator_1\nBESTFRIEND; brand.io   bad!name  ../oops",
        )
        assertEquals(listOf("BestFriend", "creator_1", "brand.io"), valid)
        assertEquals(listOf("bad!name", "../oops"), invalid)
    }
}

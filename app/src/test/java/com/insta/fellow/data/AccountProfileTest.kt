package com.insta.fellow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountProfileTest {

    @Test
    fun scopedKey_keepsDefaultUnprefixedAndPrefixesOthers() {
        assertEquals(
            "igfollowers_cached_diff",
            AccountProfile.scopedKey(AccountProfile.DEFAULT_PROFILE_ID, "igfollowers_cached_diff"),
        )
        assertEquals(
            "p_abc123_igfollowers_cached_diff",
            AccountProfile.scopedKey("abc123", "igfollowers_cached_diff"),
        )
    }

    @Test
    fun normalizeHandle_stripsAtTrimsAndLowercases() {
        assertEquals("destinationtosun", AccountProfile.normalizeHandle("  @DestinationToSun  "))
        assertEquals("", AccountProfile.normalizeHandle("   "))
    }

    @Test
    fun encodeAndDecodeList_roundTripsProfilesSafely() {
        val profiles = listOf(
            AccountProfile.defaultProfile().copy(handle = "mainuser"),
            AccountProfile(
                id = "creator1",
                displayName = "Creator Page",
                handle = "mycreator",
                webProfileName = "instafellow_creator1",
                createdAtMs = 123456L,
            ),
        )
        val encoded = AccountProfile.encodeList(profiles)
        val decoded = AccountProfile.decodeList(encoded)
        assertEquals(profiles, decoded)
    }

    @Test
    fun decodeList_returnsEmptyOnCorruptInput() {
        assertTrue(AccountProfile.decodeList("not json").isEmpty())
        assertTrue(AccountProfile.decodeList(null).isEmpty())
    }

    @Test
    fun decodeList_replacesLegacyMainAccountOnDefaultProfile() {
        val raw = """[{"id":"default","displayName":"Main Account","handle":"","webProfileName":"Default","createdAtMs":0}]"""
        val decoded = AccountProfile.decodeList(raw)
        assertEquals(1, decoded.size)
        assertEquals("Account 1", decoded.first().displayName)
    }

    @Test
    fun labelWithHandle_prefersUsernameOverGenericName() {
        val defaultWithHandle = AccountProfile.defaultProfile().copy(handle = "raza_ig")
        assertEquals("@raza_ig", defaultWithHandle.labelWithHandle)

        val numberedWithHandle = AccountProfile(id = "a2", displayName = "Account 2", handle = "brandpage")
        assertEquals("@brandpage", numberedWithHandle.labelWithHandle)

        val customWithHandle = AccountProfile(id = "a3", displayName = "Creator", handle = "mycreator")
        assertEquals("Creator", customWithHandle.labelWithHandle)

        val defaultNoHandle = AccountProfile.defaultProfile()
        assertEquals("Account 1", defaultNoHandle.labelWithHandle)
    }
}

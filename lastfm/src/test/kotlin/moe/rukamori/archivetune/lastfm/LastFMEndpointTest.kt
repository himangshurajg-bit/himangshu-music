/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.lastfm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LastFMEndpointTest {

    @Test
    fun normalizeEndpoint_addsDefaultPathAndTrailingSlash() {
        assertEquals(
            "https://ws.audioscrobbler.com/2.0/",
            LastFM.normalizeEndpoint("https://ws.audioscrobbler.com"),
        )
    }

    @Test
    fun normalizeEndpoint_keepsCustomPath() {
        assertEquals(
            "https://libre.fm/2.0/",
            LastFM.normalizeEndpoint("https://libre.fm/2.0"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun normalizeEndpoint_rejectsNonHttpScheme() {
        LastFM.normalizeEndpoint("ftp://example.com")
    }

    @Test
    fun configure_setsInitializedState() {
        LastFM.configure(
            endpoint = LastFM.DEFAULT_API_ENDPOINT,
            apiKey = "key",
            secret = "secret",
            sessionKey = null,
        )
        assertTrue(LastFM.isInitialized())
        assertEquals(LastFM.DEFAULT_API_ENDPOINT, LastFM.currentConfig().endpoint)
    }

    @Test
    fun freshConfig_isNotInitializedUntilKeysSet() {
        // isInitialized depends on apiKey/secret being non-empty; after configure with empty keys it is false.
        LastFM.configure(
            endpoint = LastFM.DEFAULT_API_ENDPOINT,
            apiKey = "",
            secret = "",
            sessionKey = null,
        )
        assertFalse(LastFM.isInitialized())
    }
}

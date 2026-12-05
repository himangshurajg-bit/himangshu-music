/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyHashProviderTest {

    @Test
    fun hardcodedDefaults_areAvailable() {
        val hash = SpotifyHashProvider.getHash("profileAttributes")
        assertEquals("53bcb064f6cd18c23f752bc324a791194d20df612d8e1239c735144ab0399ced", hash)
        assertEquals(SpotifyHashProvider.HashSource.HARDCODED, SpotifyHashProvider.getAll()["profileAttributes"]?.source)
    }

    @Test
    fun updateHashes_recordsPreviousAndCounts() {
        val before = SpotifyHashProvider.getHash("home")
        val result = SpotifyHashProvider.updateHashes(
            mapOf("home" to SpotifyHashProvider.RemoteHashEntry(hash = "newhash123", previousHash = before)),
            SpotifyHashProvider.HashSource.REMOTE,
        )
        assertEquals(1, result.updated)
        assertEquals("newhash123", SpotifyHashProvider.getHash("home"))
        assertEquals(before, SpotifyHashProvider.getPreviousHash("home"))
    }

    @Test
    fun updateHashes_unchangedHashCountsAsUnchanged() {
        val current = SpotifyHashProvider.getHash("getAlbum")
        val result = SpotifyHashProvider.updateHashes(
            mapOf("getAlbum" to SpotifyHashProvider.RemoteHashEntry(hash = current)),
            SpotifyHashProvider.HashSource.CACHED,
        )
        assertEquals(0, result.updated)
        assertEquals(1, result.unchanged)
    }

    @Test(expected = IllegalStateException::class)
    fun unknownOperation_throws() {
        SpotifyHashProvider.getHash("noSuchOperation")
    }

    @Test
    fun unknownOperation_previousHashIsNull() {
        assertNull(SpotifyHashProvider.getPreviousHash("noSuchOperation"))
        assertNotNull(SpotifyHashProvider.getAll().keys)
    }
}

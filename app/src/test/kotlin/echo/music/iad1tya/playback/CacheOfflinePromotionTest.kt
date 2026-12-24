package echo.music.iad1tya.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheOfflinePromotionTest {
  @Test
  fun completePlayerCacheCanBeCopiedWithoutResolvingNetworkUrl() {
    assertTrue(DownloadUtil.canReadFullyCachedPlayerData(1_000, fullyCached = true))
    assertFalse(DownloadUtil.canReadFullyCachedPlayerData(1_000, fullyCached = false))
    assertFalse(DownloadUtil.canReadFullyCachedPlayerData(-1, fullyCached = true))
    assertFalse(DownloadUtil.canReadFullyCachedPlayerData(0, fullyCached = true))
  }

  @Test
  fun promotionIsOptInByDefault() {
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = false,
        contentLength = 1_000,
        fullyCached = true,
        alreadyManaged = false,
      ),
    )
  }

  @Test
  fun enabledPromotesOnlyFullyCachedTracksWithKnownLength() {
    assertTrue(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 1_000,
        fullyCached = true,
        alreadyManaged = false,
      ),
    )
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 1_000,
        fullyCached = false,
        alreadyManaged = false,
      ),
    )
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = null,
        fullyCached = true,
        alreadyManaged = false,
      ),
    )
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 0,
        fullyCached = true,
        alreadyManaged = false,
      ),
    )
  }

  @Test
  fun failedDownloadCanRetryAfterCooldownButNotDuringIt() {
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 1_000,
        fullyCached = true,
        alreadyManaged = false,
        retryCooldownActive = true,
      ),
    )
    assertTrue(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 1_000,
        fullyCached = true,
        alreadyManaged = false,
        retryCooldownActive = false,
      ),
    )
  }

  @Test
  fun existingDownloadIsNeverAutomaticallyDuplicated() {
    assertFalse(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = 1_000,
        fullyCached = true,
        alreadyManaged = true,
      ),
    )
  }

  @Test
  fun knownLengthFallsBackWhenFormatLengthMissingOrZero() {
    assertEquals(1_000L, DownloadUtil.knownContentLength(1_000L, 2_000L))
    assertEquals(2_000L, DownloadUtil.knownContentLength(0L, 2_000L))
    assertEquals(2_000L, DownloadUtil.knownContentLength(null, 2_000L))
    assertEquals(2_000L, DownloadUtil.knownContentLength(-1L, 2_000L))
    assertEquals(null, DownloadUtil.knownContentLength(null, 0L))
    assertEquals(null, DownloadUtil.knownContentLength(-1L, null))
  }

  @Test
  fun metadataLengthFallbackMakesPromotionEligible() {
    val effectiveLength = DownloadUtil.knownContentLength(0L, 5_000L)
    assertTrue(
      DownloadUtil.shouldPromoteCachedSongOffline(
        enabled = true,
        contentLength = effectiveLength,
        fullyCached = true,
        alreadyManaged = false,
      ),
    )
  }

  @Test
  fun failedPromotionStaysACandidateForRetry() {
    // Managed = non-failed downloads. A failed download is not managed, so its id remains a
    // promotion candidate (subject to the retry cooldown gate), unlike completed/queued ones.
    assertEquals(
      setOf("plain", "failed"),
      DownloadUtil.promotionCandidateIds(
        playerCacheKeys = setOf("plain", "failed", "downloading", "completed"),
        managedIds = setOf("downloading", "completed"),
      ),
    )
    assertEquals(
      emptySet<String>(),
      DownloadUtil.promotionCandidateIds(emptySet(), setOf("completed")),
    )
  }

  @Test
  fun cachedOfflineMarkerDoesNotLeakIntoDisplayedTitle() {
    assertEquals(
      "A song",
      DownloadUtil.decodeDownloadTitle(
        (DownloadUtil.CACHED_OFFLINE_DATA_PREFIX + "A song").toByteArray(Charsets.UTF_8),
      ),
    )
  }
}

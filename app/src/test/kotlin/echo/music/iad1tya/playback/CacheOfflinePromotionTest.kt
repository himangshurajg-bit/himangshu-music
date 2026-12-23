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
  fun cachedOfflineMarkerDoesNotLeakIntoDisplayedTitle() {
    assertEquals(
      "A song",
      DownloadUtil.decodeDownloadTitle(
        (DownloadUtil.CACHED_OFFLINE_DATA_PREFIX + "A song").toByteArray(Charsets.UTF_8),
      ),
    )
  }
}

package echo.music.iad1tya.playback.smart

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackSmartGapsTest {

  @get:Rule val temporaryFolder = TemporaryFolder()

  // --- AiArtistRadioFilter ---

  @Test
  fun aiFilterRemovesBlockedChannelsFromRadioOnly() {
    val filter = AiArtistRadioFilter(File(temporaryFolder.root, "ai/cache.txt"))
    filter.updateBlocklist(setOf("ch1"))
    val tracks = listOf("a" to "ch1", "b" to "ch2", "c" to null)

    assertEquals(
      listOf("b", "c"),
      filter.filterRadioQueue(true, true, tracks) { it.second }.map { it.first },
    )
    // Disabled or non-radio context: untouched.
    assertEquals(3, filter.filterRadioQueue(false, true, tracks) { it.second }.size)
    assertEquals(3, filter.filterRadioQueue(true, false, tracks) { it.second }.size)
  }

  @Test
  fun aiFilterBlocklistSurvivesCacheReload() {
    val file = File(temporaryFolder.root, "ai/cache.txt")
    AiArtistRadioFilter(file).updateBlocklist(setOf("ch1", "ch2"))

    val reloaded = AiArtistRadioFilter(file)
    reloaded.loadFromCache()
    assertEquals(setOf("ch1", "ch2"), reloaded.snapshotBlockedChannelIds())
  }

  // --- SmartDownloadPlanner ---

  private fun ranked(count: Int): List<TrackPlayRank> =
    (0 until count).map { i ->
      TrackPlayRank(trackId = "t$i", playCount = count - i, isManuallyDownloaded = i == 0)
    }

  @Test
  fun smartPlanDownloadsTopMissingAndEvictsFallenOut() {
    val plan =
      SmartDownloadPlanner.plan(
        rankedTracks = ranked(30),
        currentSmartDownloadedIds = setOf("t0", "t10", "t29"),
        songsToKeep = 25,
      )

    // Top 25 are t0..t24; t0 is manual, t10 already smart-downloaded.
    assertEquals(23, plan.toDownload.size)
    assertEquals("t1", plan.toDownload.first())
    assertEquals("t24", plan.toDownload.last())
    assertTrue("t29" !in plan.toDownload)
    // Only t29 fell out of the top 25 and is not a manual download.
    assertEquals(listOf("t29"), plan.toEvict)
  }

  @Test
  fun smartPlanNeverEvictsManualDownloads() {
    val plan =
      SmartDownloadPlanner.plan(
        rankedTracks = ranked(30),
        currentSmartDownloadedIds = setOf("t0"),
        songsToKeep = 25,
      )
    assertTrue(plan.toEvict.isEmpty())
    assertTrue("t0" !in plan.toDownload)
  }

  @Test
  fun smartRefreshGateRequiresEnabledWifiAndNewDay() {
    assertTrue(SmartDownloadPlanner.shouldRefresh(true, "2026-12-29", "2026-12-30", true))
    assertTrue(SmartDownloadPlanner.shouldRefresh(true, null, "2026-12-30", true))
    assertTrue(!SmartDownloadPlanner.shouldRefresh(true, "2026-12-30", "2026-12-30", true))
    assertTrue(!SmartDownloadPlanner.shouldRefresh(true, "2026-12-29", "2026-12-30", false))
    assertTrue(!SmartDownloadPlanner.shouldRefresh(false, null, "2026-12-30", true))
  }
}

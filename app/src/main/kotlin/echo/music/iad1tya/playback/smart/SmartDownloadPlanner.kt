package echo.music.iad1tya.playback.smart

/**
 * Smart Downloads planner, adapted from the SimpMusic v2.8.0-v2.9.0 feature specs
 * (GPL-3.0; "Based on SimpMusic by maxrave-dev").
 *
 * Pure planning logic only: RajTune already has most-played queries and a
 * download-on-Wi-Fi-only setting, but no daily top-N coordinator. This decides which
 * tracks to download/evict; calling DownloadUtil, the settings UI and a daily
 * trigger are held for a follow-up, so nothing calls this yet. Manually downloaded
 * tracks are never evicted and never re-downloaded by the planner.
 */
data class TrackPlayRank(
  val trackId: String,
  val playCount: Int,
  val isManuallyDownloaded: Boolean = false,
)

data class SmartDownloadPlan(
  val toDownload: List<String>,
  val toEvict: List<String>,
)

object SmartDownloadPlanner {

  const val MIN_SONGS_TO_KEEP = 25
  const val MAX_SONGS_TO_KEEP = 100

  fun shouldRefresh(
    enabled: Boolean,
    lastRefreshedDate: String?,
    today: String,
    isOnWifi: Boolean,
  ): Boolean = enabled && isOnWifi && lastRefreshedDate != today

  /**
   * [rankedTracks] is re-sorted by play count descending (stable for ties).
   * [songsToKeep] is clamped to 25..100. Downloads come back in rank order;
   * evictions are smart-downloaded tracks that fell out of the top N and are not
   * manual downloads.
   */
  fun plan(
    rankedTracks: List<TrackPlayRank>,
    currentSmartDownloadedIds: Set<String>,
    songsToKeep: Int,
  ): SmartDownloadPlan {
    val keep = songsToKeep.coerceIn(MIN_SONGS_TO_KEEP, MAX_SONGS_TO_KEEP)
    val ranked = rankedTracks.sortedByDescending { it.playCount }
    val manualIds = rankedTracks.filter { it.isManuallyDownloaded }.map { it.trackId }.toSet()
    val top = ranked.take(keep)
    val targetIds = top.map { it.trackId }.toSet()
    val toDownload =
      top.map { it.trackId }.filter { it !in currentSmartDownloadedIds && it !in manualIds }
    val toEvict =
      currentSmartDownloadedIds.filter { it !in targetIds && it !in manualIds }
    return SmartDownloadPlan(toDownload = toDownload, toEvict = toEvict)
  }
}

package echo.music.iad1tya.playback.smart

import java.io.File

/**
 * AiSList radio filter, adapted from the SimpMusic v2.8.0-v2.9.0 feature specs
 * (GPL-3.0; "Based on SimpMusic by maxrave-dev").
 *
 * Filters ONLY radio queues; user playlists and albums are never affected. The
 * blocklist itself is just a set of channel ids persisted to a cache file here.
 * Fetching that list from an AiSList feed and wiring this into MusicService's radio
 * queue building are held for a follow-up — no feed endpoint is invented in this
 * commit, and nothing calls this yet.
 */
class AiArtistRadioFilter(private val cacheFile: File) {

  @Volatile private var blockedChannelIds: Set<String> = emptySet()

  fun snapshotBlockedChannelIds(): Set<String> = blockedChannelIds

  fun loadFromCache() {
    if (!cacheFile.exists()) return
    blockedChannelIds =
      cacheFile
        .readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .toSet()
  }

  fun updateBlocklist(channelIds: Set<String>) {
    blockedChannelIds = channelIds
    cacheFile.parentFile?.mkdirs()
    cacheFile.writeText(channelIds.joinToString(separator = "\n"))
  }

  /**
   * Returns [tracks] without blocked-channel entries when [enabled] and
   * [isRadioContext] are both true; otherwise returns [tracks] unchanged.
   */
  fun <T> filterRadioQueue(
    enabled: Boolean,
    isRadioContext: Boolean,
    tracks: List<T>,
    channelIdOf: (T) -> String?,
  ): List<T> {
    if (!enabled || !isRadioContext || blockedChannelIds.isEmpty()) return tracks
    return tracks.filterNot { track ->
      val channelId = channelIdOf(track)
      channelId != null && channelId in blockedChannelIds
    }
  }
}

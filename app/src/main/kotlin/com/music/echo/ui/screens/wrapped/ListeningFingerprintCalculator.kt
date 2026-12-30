package com.music.echo.ui.screens.wrapped

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.sqrt

/**
 * Listening fingerprint + milestones, adapted from the SimpMusic v2.8.0-v2.9.0
 * feature specs (GPL-3.0; "Based on SimpMusic by maxrave-dev").
 *
 * Pure calculations over per-play events. WrappedAnalytics already covers listening
 * age, circadian habits and monthly receipts from the database's EventWithSong;
 * this adds the fingerprint (discovery/replay/concentration/consistency/diversity)
 * and next-milestone numbers that Wrapped does not surface. Mapping real play
 * history into [FingerprintPlayEvent] and any UI are held for a follow-up, so
 * nothing calls this yet.
 */
data class FingerprintPlayEvent(
  val trackId: String,
  val artistId: String,
  val durationListenedMs: Long,
  val playedAtEpochMs: Long,
)

data class ListeningFingerprint(
  val discovery: Float,
  val replay: Float,
  val concentration: Float,
  val consistency: Float,
  val diversity: Float,
)

data class ListeningMilestones(
  val totalMinutes: Long,
  val totalPlays: Int,
  val uniqueArtists: Int,
  val nextMinuteMilestone: Long,
  val nextPlayMilestone: Int,
  val nextArtistMilestone: Int,
)

object ListeningFingerprintCalculator {

  fun fingerprint(
    events: List<FingerprintPlayEvent>,
    periodDays: Int = 30,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): ListeningFingerprint {
    if (events.isEmpty()) return ListeningFingerprint(0f, 0f, 0f, 0f, 0f)
    val total = events.size.toFloat()
    val uniqueTracks = events.map { it.trackId }.toSet().size
    val uniqueArtists = events.map { it.artistId }.toSet().size
    val discovery = (uniqueTracks / total).coerceIn(0f, 1f)
    val replay = (1f - discovery).coerceIn(0f, 1f)
    val top5ArtistPlays =
      events.groupingBy { it.artistId }.eachCount().values.sortedDescending().take(5).sum().toFloat()
    val concentration = (top5ArtistPlays / total).coerceIn(0f, 1f)
    val activeDays =
      events.map { Instant.ofEpochMilli(it.playedAtEpochMs).atZone(zoneId).toLocalDate() }.toSet().size
    val consistency = (activeDays.toFloat() / periodDays.coerceAtLeast(1)).coerceIn(0f, 1f)
    val diversity = (sqrt(uniqueArtists.toDouble()) / sqrt(total.toDouble())).toFloat()
    return ListeningFingerprint(discovery, replay, concentration, consistency, diversity)
  }

  fun milestones(events: List<FingerprintPlayEvent>): ListeningMilestones {
    val totalMinutes = events.sumOf { it.durationListenedMs } / 60_000L
    val totalPlays = events.size
    val uniqueArtists = events.map { it.artistId }.toSet().size
    val minuteSteps = listOf(100L, 500L, 1_000L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L)
    val playSteps = listOf(50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000)
    val artistSteps = listOf(10, 25, 50, 100, 250, 500, 1_000)
    return ListeningMilestones(
      totalMinutes = totalMinutes,
      totalPlays = totalPlays,
      uniqueArtists = uniqueArtists,
      nextMinuteMilestone = minuteSteps.firstOrNull { it > totalMinutes } ?: (totalMinutes + 50_000L),
      nextPlayMilestone = playSteps.firstOrNull { it > totalPlays } ?: (totalPlays + 5_000),
      nextArtistMilestone = artistSteps.firstOrNull { it > uniqueArtists } ?: (uniqueArtists + 500),
    )
  }

  /** Whole minutes listened per calendar day in [year], in [zoneId]. */
  fun dailyMinutes(
    events: List<FingerprintPlayEvent>,
    year: Int,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Map<LocalDate, Long> =
    events
      .mapNotNull { event ->
        val date = Instant.ofEpochMilli(event.playedAtEpochMs).atZone(zoneId).toLocalDate()
        if (date.year == year) date to event.durationListenedMs else null
      }
      .groupBy({ it.first }, { it.second })
      .mapValues { (_, durations) -> durations.sum() / 60_000L }
}

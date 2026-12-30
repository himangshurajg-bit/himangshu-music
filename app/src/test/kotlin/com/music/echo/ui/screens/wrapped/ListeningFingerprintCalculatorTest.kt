package com.music.echo.ui.screens.wrapped

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningFingerprintCalculatorTest {

  private val utc = ZoneOffset.UTC
  private val dayMs = 86_400_000L
  private val baseMs = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli()

  private fun event(track: String, artist: String, day: Long, minutesMs: Long = 60_000L) =
    FingerprintPlayEvent(
      trackId = track,
      artistId = artist,
      durationListenedMs = minutesMs,
      playedAtEpochMs = baseMs + day * dayMs,
    )

  private fun sampleEvents(): List<FingerprintPlayEvent> =
    listOf(
      event("t1", "a1", day = 0),
      event("t2", "a1", day = 0),
      event("t3", "a1", day = 1),
      event("t4", "a2", day = 1),
      event("t5", "a2", day = 2),
      event("t6", "a3", day = 2),
      event("t6", "a3", day = 3),
      event("t6", "a4", day = 3),
      event("t6", "a5", day = 4),
      event("t6", "a6", day = 4),
    )

  @Test
  fun fingerprintComputesAllSignals() {
    val fp = ListeningFingerprintCalculator.fingerprint(sampleEvents(), periodDays = 10, zoneId = utc)
    assertEquals(0.6f, fp.discovery, 0.001f)
    assertEquals(0.4f, fp.replay, 0.001f)
    // Top-5 artists hold 9 of 10 plays.
    assertEquals(0.9f, fp.concentration, 0.001f)
    // 5 active days of a 10-day period.
    assertEquals(0.5f, fp.consistency, 0.001f)
    assertEquals(0.7746f, fp.diversity, 0.001f)
  }

  @Test
  fun fingerprintOfNoEventsIsZero() {
    val fp = ListeningFingerprintCalculator.fingerprint(emptyList(), zoneId = utc)
    assertEquals(0f, fp.discovery, 0.001f)
    assertEquals(0f, fp.diversity, 0.001f)
  }

  @Test
  fun milestonesPointAtNextSteps() {
    val m = ListeningFingerprintCalculator.milestones(sampleEvents())
    assertEquals(10L, m.totalMinutes)
    assertEquals(10, m.totalPlays)
    assertEquals(6, m.uniqueArtists)
    assertEquals(100L, m.nextMinuteMilestone)
    assertEquals(50, m.nextPlayMilestone)
    assertEquals(10, m.nextArtistMilestone)
  }

  @Test
  fun dailyMinutesGroupsByDayAndYear() {
    val daily = ListeningFingerprintCalculator.dailyMinutes(sampleEvents(), year = 2026, zoneId = utc)
    assertEquals(2L, daily[LocalDate.of(2026, 12, 1)])
    assertEquals(2L, daily[LocalDate.of(2026, 12, 5)])
    assertTrue(ListeningFingerprintCalculator.dailyMinutes(sampleEvents(), 2025, utc).isEmpty())
  }
}

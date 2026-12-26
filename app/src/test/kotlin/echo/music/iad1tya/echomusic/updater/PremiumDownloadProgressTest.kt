package echo.music.iad1tya.echomusic.updater

import echo.music.iad1tya.echomusic.updater.downloadmanager.PremiumDownloadProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumDownloadProgressTest {

  @Test
  fun segmentLengthsSumToTotalUnits() {
    assertEquals(100, PremiumDownloadProgress.TOTAL_UNITS)
    assertEquals(100, PremiumDownloadProgress.SEGMENT_LENGTHS.sum())
    assertTrue(PremiumDownloadProgress.SEGMENT_LENGTHS.all { it > 0 })
  }

  @Test
  fun glowPhaseWrapsInsideOneCycle() {
    assertEquals(0f, PremiumDownloadProgress.glowPhase(0), 0.0001f)
    assertEquals(0.5f, PremiumDownloadProgress.glowPhase(1_200), 0.0001f)
    assertEquals(0f, PremiumDownloadProgress.glowPhase(2_400), 0.0001f)
    assertEquals(0.25f, PremiumDownloadProgress.glowPhase(3_000), 0.0001f)
    assertEquals(0.5f, PremiumDownloadProgress.glowPhase(-1_200), 0.0001f)
  }

  @Test
  fun glowHighlightTravelsAcrossSegments() {
    val count = PremiumDownloadProgress.SEGMENT_LENGTHS.size
    assertEquals(0, PremiumDownloadProgress.glowHighlightIndex(count, 0))
    assertEquals(count - 1, PremiumDownloadProgress.glowHighlightIndex(count, 2_399))
    assertEquals(0, PremiumDownloadProgress.glowHighlightIndex(count, 2_400))
    assertEquals(-1, PremiumDownloadProgress.glowHighlightIndex(0, 100))
    // The highlight advances as time passes within the cycle.
    val early = PremiumDownloadProgress.glowHighlightIndex(count, 100)
    val late = PremiumDownloadProgress.glowHighlightIndex(count, 2_000)
    assertTrue(late > early)
  }

  @Test
  fun glowPulseBreathesBetweenBounds() {
    assertEquals(0.7f, PremiumDownloadProgress.glowPulse(0), 0.0001f)
    assertEquals(1f, PremiumDownloadProgress.glowPulse(1_200), 0.0001f)
    assertEquals(0.7f, PremiumDownloadProgress.glowPulse(2_400), 0.0001f)
  }

  @Test
  fun glowingSegmentColoursBrightenOnlyTheHighlight() {
    val base = PremiumDownloadProgress.segmentColors()
    // t=0 puts the highlight on the first segment, brightened towards white.
    val glowing = PremiumDownloadProgress.glowingSegmentColors(0)
    assertEquals(base.size, glowing.size)
    assertTrue(glowing.first() != base.first())
    val firstGreen = (glowing.first() shr 8) and 0xFF
    val baseGreen = (base.first() shr 8) and 0xFF
    assertTrue(firstGreen >= baseGreen)
    // Segments far from the highlight keep their plain gradient colour.
    assertEquals(base.last(), glowing.last())
  }

  @Test
  fun segmentColoursAreOnePerSegmentGradientFromBrand() {
    val colors = PremiumDownloadProgress.segmentColors()
    assertEquals(PremiumDownloadProgress.SEGMENT_LENGTHS.size, colors.size)
    // First segment sits at the brand coral end of the gradient.
    val firstRed = (colors.first() shr 16) and 0xFF
    val lastRed = (colors.last() shr 16) and 0xFF
    assertTrue(firstRed > 200)
    assertTrue(lastRed < firstRed)
    assertEquals(colors.size, colors.toSet().size)
  }

  @Test
  fun clampPercentBounds() {
    assertEquals(0, PremiumDownloadProgress.clampPercent(-5))
    assertEquals(42, PremiumDownloadProgress.clampPercent(42))
    assertEquals(100, PremiumDownloadProgress.clampPercent(150))
  }

  @Test
  fun formatSizeUsesBinaryUnits() {
    assertEquals("0 B", PremiumDownloadProgress.formatSize(0))
    assertEquals("512 B", PremiumDownloadProgress.formatSize(512))
    assertEquals("1.0 KiB", PremiumDownloadProgress.formatSize(1024))
    assertEquals("1.0 MiB", PremiumDownloadProgress.formatSize(1024 * 1024))
    assertEquals("1.0 GiB", PremiumDownloadProgress.formatSize(1024L * 1024 * 1024))
  }

  @Test
  fun formatSpeedRejectsUnknownSpeeds() {
    assertNull(PremiumDownloadProgress.formatSpeed(0.0))
    assertNull(PremiumDownloadProgress.formatSpeed(-1.0))
    assertNull(PremiumDownloadProgress.formatSpeed(Double.NaN))
    assertEquals("1.0 MiB/s", PremiumDownloadProgress.formatSpeed(1024.0 * 1024))
  }

  @Test
  fun formatEtaHandlesKnownRanges() {
    val mib = 1024.0 * 1024
    assertEquals("30s", PremiumDownloadProgress.formatEta(100, 40, 2.0))
    assertEquals("3m 20s", PremiumDownloadProgress.formatEta(200, 0, 1.0))
    assertEquals("1h", PremiumDownloadProgress.formatEta(3600, 0, 1.0))
    assertEquals("1h 5m", PremiumDownloadProgress.formatEta(3900, 0, 1.0))
    assertNull(PremiumDownloadProgress.formatEta(100, 100, 10.0))
    assertNull(PremiumDownloadProgress.formatEta(0, 0, 10.0))
    assertNull(PremiumDownloadProgress.formatEta(100, 0, 0.0))
    assertEquals("1.0 MiB", PremiumDownloadProgress.formatSize(mib.toLong()))
  }

  @Test
  fun buildDetailOnlyUsesKnownValues() {
    assertNull(PremiumDownloadProgress.buildDetail(-1, -1, 0.0))
    val detail =
      PremiumDownloadProgress.buildDetail(
        downloadedBytes = 50 * 1024 * 1024,
        totalBytes = 100 * 1024 * 1024,
        bytesPerSecond = 1024.0 * 1024,
      )
    assertEquals("50.0 MiB / 100.0 MiB \u2022 1.0 MiB/s \u2022 50s left", detail)
  }

  @Test
  fun estimateSpeedSmoothsAndGuardsResets() {
    // First real sample becomes the estimate.
    assertEquals(
      1024.0 * 1024,
      PremiumDownloadProgress.estimateSpeed(0, 0, 1024 * 1024, 1000, 0.0),
      0.001,
    )
    // Zero dt keeps the previous estimate.
    assertEquals(
      500.0,
      PremiumDownloadProgress.estimateSpeed(100, 1000, 200, 1000, 500.0),
      0.001,
    )
    // Counter reset (new download) keeps the previous estimate instead of going negative.
    assertEquals(
      500.0,
      PremiumDownloadProgress.estimateSpeed(1000, 0, 10, 1000, 500.0),
      0.001,
    )
    // Stalled counter decays the estimate.
    assertEquals(
      250.0,
      PremiumDownloadProgress.estimateSpeed(100, 0, 100, 1000, 500.0),
      0.001,
    )
    // Steady stream: EMA of equal instants stays put.
    assertEquals(
      1000.0,
      PremiumDownloadProgress.estimateSpeed(0, 0, 1000, 1000, 1000.0),
      0.001,
    )
  }

  @Test
  fun weightedPercentClampsAndRejectsUnknownTotals() {
    assertEquals(50, PremiumDownloadProgress.weightedPercent(50, 100))
    assertEquals(100, PremiumDownloadProgress.weightedPercent(150, 100))
    assertEquals(0, PremiumDownloadProgress.weightedPercent(0, 100))
    assertNull(PremiumDownloadProgress.weightedPercent(10, 0))
    assertNull(PremiumDownloadProgress.weightedPercent(10, -1))
    assertNull(PremiumDownloadProgress.weightedPercent(-1, 100))
  }
}

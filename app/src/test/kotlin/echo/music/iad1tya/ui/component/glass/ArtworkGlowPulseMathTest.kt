package echo.music.iad1tya.ui.component.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkGlowPulseMathTest {

  @Test
  fun glowWaitsForLoadedSetting() {
    assertFalse(ArtworkGlowPulseMath.shouldShowGlow(loaded = false, enabled = true))
    assertFalse(ArtworkGlowPulseMath.shouldShowGlow(loaded = true, enabled = false))
    assertTrue(ArtworkGlowPulseMath.shouldShowGlow(loaded = true, enabled = true))
  }

  @Test
  fun bassEndBinGrowsWithCaptureSize() {
    assertEquals(3, ArtworkGlowPulseMath.bassEndBin(128))
    assertEquals(4, ArtworkGlowPulseMath.bassEndBin(512))
    assertEquals(8, ArtworkGlowPulseMath.bassEndBin(1024))
  }

  // Android FFT layout: bin k is the signed pair at indices 2k (real) and 2k+1 (imaginary),
  // after the DC pair at 0..1. A real-part-only value of 100 therefore reads 100/180.
  private fun frameWithBassBin(bin: Int, real: Int, imaginary: Int): ByteArray {
    val fft = ByteArray(1024)
    fft[bin * 2] = real.toByte()
    fft[bin * 2 + 1] = imaginary.toByte()
    return fft
  }

  @Test
  fun silenceReadsZeroAndLoudBassReadsHigh() {
    val silent = ByteArray(1024)
    assertEquals(0f, ArtworkGlowPulseMath.bassLevelFromFft(silent, 1024), 0.001f)

    val loudBass = ByteArray(1024)
    for (bin in 2..8) loudBass[bin * 2] = 100.toByte()
    assertEquals(100f / 180f, ArtworkGlowPulseMath.bassLevelFromFft(loudBass, 1024), 0.001f)
  }

  @Test
  fun bassMagnitudeUsesBothRealAndImaginaryParts() {
    // Bins 2..8 are averaged (7 bins at capture 1024), so one bin at 100 of 180 reads 1/7 of it.
    val expected = (100f / 180f) / 7f
    assertEquals(
      expected,
      ArtworkGlowPulseMath.bassLevelFromFft(frameWithBassBin(3, real = 100, imaginary = 0), 1024),
      0.001f,
    )
    // Imaginary-only energy is the same magnitude: the pulse must not depend on waveform phase.
    assertEquals(
      expected,
      ArtworkGlowPulseMath.bassLevelFromFft(frameWithBassBin(3, real = 0, imaginary = 100), 1024),
      0.001f,
    )
    // A negative component is negative energy in that part, not a near-maximum unsigned byte.
    assertEquals(
      expected,
      ArtworkGlowPulseMath.bassLevelFromFft(frameWithBassBin(3, real = -100, imaginary = 0), 1024),
      0.001f,
    )
  }

  @Test
  fun onlyBassBinsCount() {
    val fft = ByteArray(1024)
    for (bin in 2..8) fft[bin * 2] = 100.toByte()
    // DC, the first bin and every high bin screaming must not move the bass level.
    fft[0] = 255.toByte()
    fft[1] = 255.toByte()
    for (bin in 100..200) fft[bin] = 255.toByte()
    assertEquals(100f / 180f, ArtworkGlowPulseMath.bassLevelFromFft(fft, 1024), 0.001f)
  }

  @Test
  fun shortCapturesAndEmptyFramesReadZero() {
    assertEquals(0f, ArtworkGlowPulseMath.bassLevelFromFft(ByteArray(0), 0), 0.001f)
    assertEquals(0f, ArtworkGlowPulseMath.bassLevelFromFft(ByteArray(3), 128), 0.001f)
  }

  @Test
  fun bassHitAttacksFastAfterQuiet() {
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    repeat(30) { smoother.update(raw = 0.1f, playing = true) }
    val hit = smoother.update(raw = 0.9f, playing = true)
    assertTrue("one loud hit should land, was $hit", hit > 0.4f)
  }

  @Test
  fun releaseIsSlowerThanAttack() {
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    repeat(30) { smoother.update(raw = 0.1f, playing = true) }
    val peak = smoother.update(raw = 0.9f, playing = true)
    val afterOneQuiet = smoother.update(raw = 0.1f, playing = true)
    // The glow settles: one quiet frame keeps most of the hit instead of dropping to zero.
    assertTrue("release should be gradual: peak=$peak after=$afterOneQuiet", afterOneQuiet > peak * 0.5f)
  }

  @Test
  fun pausedPulseDecaysToRest() {
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    repeat(30) { smoother.update(raw = 0.1f, playing = true) }
    smoother.update(raw = 0.9f, playing = true)
    var level = smoother.current()
    repeat(60) { level = smoother.update(raw = 0f, playing = false) }
    assertEquals(0f, level, 0.001f)
  }

  @Test
  fun steadyToneCalmsInsteadOfPinningHigh() {
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    var level = 0f
    repeat(300) { level = smoother.update(raw = 0.8f, playing = true) }
    // A constant level becomes the baseline; the pulse must not sit pinned at the top.
    assertTrue("steady tone pinned high at $level", level < 0.5f)
  }

  @Test
  fun scalesRestAtZeroAndGrowAtOne() {
    assertEquals(1f, ArtworkGlowPulseMath.alphaScale(0f, motionEnabled = true), 0.001f)
    assertEquals(1f, ArtworkGlowPulseMath.radiusScale(0f, motionEnabled = true), 0.001f)
    assertEquals(1.38f, ArtworkGlowPulseMath.alphaScale(1f, motionEnabled = true), 0.001f)
    assertEquals(1.10f, ArtworkGlowPulseMath.radiusScale(1f, motionEnabled = true), 0.001f)
  }

  @Test
  fun scalesStayAtRestUnderReducedMotion() {
    assertEquals(1f, ArtworkGlowPulseMath.alphaScale(1f, motionEnabled = false), 0.001f)
    assertEquals(1f, ArtworkGlowPulseMath.radiusScale(1f, motionEnabled = false), 0.001f)
  }

  @Test
  fun smootherClampsWildInput() {
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    val level = smoother.update(raw = 42f, playing = true)
    assertTrue(level in 0f..1f)
  }

  @Test
  fun captureSizeSnapsDownToPowerOfTwo() {
    assertEquals(1024, ArtworkGlowPulseMath.captureSizeFor(1024, 128, 1024))
    assertEquals(512, ArtworkGlowPulseMath.captureSizeFor(1024, 128, 512))
    assertEquals(512, ArtworkGlowPulseMath.captureSizeFor(1000, 128, 2048))
    assertEquals(256, ArtworkGlowPulseMath.captureSizeFor(300, 128, 1024))
    assertEquals(128, ArtworkGlowPulseMath.captureSizeFor(64, 128, 1024))
  }

  @Test
  fun nanInputRestsInsteadOfPoisoningPulse() {
    assertEquals(1f, ArtworkGlowPulseMath.alphaScale(Float.NaN, motionEnabled = true), 0.001f)
    assertEquals(1f, ArtworkGlowPulseMath.radiusScale(Float.NaN, motionEnabled = true), 0.001f)
    val smoother = ArtworkGlowPulseMath.BassPulseSmoother()
    assertEquals(0f, smoother.update(raw = Float.NaN, playing = true), 0.001f)
    repeat(30) { smoother.update(raw = 0.1f, playing = true) }
    val hit = smoother.update(raw = 0.9f, playing = true)
    val afterNan = smoother.update(raw = Float.NaN, playing = true)
    assertTrue("NaN should decay like silence: hit=$hit afterNaN=$afterNan", afterNan < hit)
  }
}

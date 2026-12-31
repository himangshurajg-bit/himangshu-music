package echo.music.iad1tya.ui.component.glass

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure math for the app-wide artwork glow and its bass pulse.
 *
 * The glow itself is drawn by SettingsAmbientGlow (root layer behind every screen), the ambient
 * mode glow and the player's GLOW_ANIMATED background. This file owns only the numbers: which
 * FFT bins count as bass, how a raw bass level is smoothed into a calm 0..1 pulse, and how that
 * pulse scales a wash's alpha and radius. Keeping it Android-free means the behaviour is covered
 * by plain unit tests (ArtworkGlowPulseMathTest), like WinterSnowfallMath.
 *
 * Behaviour adapted from the SimpMusic feature suite the owner extracted (animated artwork
 * background with pulse-to-beat; see HIMANGSHU_FORK_NOTICES.md). This is an original
 * reimplementation on RajTune's existing artwork palette and playback session, not copied code.
 */
object ArtworkGlowPulseMath {

  /**
   * The app-wide artwork glow is on by default: Home and Settings already always showed the
   * washes, and the owner asked for the glow on every screen. Turning it off in
   * Settings > Appearance > Artwork glow background always wins after the stored value loads.
   */
  const val DEFAULT_ENABLED = true

  /** Bass pulse is on by default when the glow is on; it calms to rest whenever music stops. */
  const val DEFAULT_PULSE_ENABLED = true

  /** Visualizer FFT capture size to request (the largest common size gives the finest bass bins). */
  const val FFT_CAPTURE_SIZE = 1024

  /** Visualizer capture rate in millihertz: 15 updates a second is smooth enough and cheap. */
  const val CAPTURE_RATE_MILLIHZ = 15_000

  /**
   * Whether the root glow should be on screen right now. The stored setting must have loaded
   * first: gating on the pre-load default would flash the glow at cold start for anyone who
   * turned it off (the same trap the snowfall gate avoids).
   */
  fun shouldShowGlow(loaded: Boolean, enabled: Boolean): Boolean = loaded && enabled

  /**
   * The highest bin that still counts as bass for a capture of [captureSize] bytes.
   *
   * Visualizer FFT bin 0 is DC and bin 1 is the first real frequency bin; with the capture sizes
   * Android offers (128..1024) the useful bass sits in the first few bins. Bin width shrinks as
   * the capture grows, so the bass end grows with the capture size, clamped to 3..10.
   */
  fun bassEndBin(captureSize: Int): Int = (captureSize / 128).coerceIn(3, 10)

  /**
   * The Visualizer capture size to request: [requested] clamped to the device range
   * [[minSize], [maxSize]], then snapped down to a power of two (the sizes Visualizer
   * actually accepts), never below [minSize]. A non-power-of-two range end therefore
   * still yields a valid size instead of a rejected setCaptureSize call.
   */
  fun captureSizeFor(requested: Int, minSize: Int, maxSize: Int): Int {
    if (maxSize <= 0) return requested.coerceAtLeast(1)
    val floor = minSize.coerceAtLeast(1)
    if (maxSize < floor) return maxSize
    val desired = requested.coerceIn(floor, maxSize)
    var size = 1
    while (size <= desired / 2) size *= 2
    return if (size < floor) floor else size
  }

  /**
   * Raw bass level 0..1 from one Visualizer FFT frame: the mean magnitude of the bass bins
   * (bin 2 up to [bassEndBin]). Android packs each bin as a signed real/imaginary byte pair
   * (bin k at indices 2k and 2k+1, after the DC pair), so a bin's level is the magnitude of
   * that pair, not either byte alone: reading single bytes unsigned would turn every negative
   * component into a near-maximum reading and make the pulse follow waveform phase instead of
   * the beat envelope. Silence reads 0; a full-scale bin reads about 1.
   */
  fun bassLevelFromFft(fft: ByteArray, captureSize: Int): Float {
    if (fft.size < 6 || captureSize < 4) return 0f
    val end = bassEndBin(captureSize)
    var sum = 0f
    var bins = 0
    for (bin in 2..end) {
      val realIndex = bin * 2
      if (realIndex + 1 >= fft.size) break
      val real = fft[realIndex].toInt().toFloat()
      val imaginary = fft[realIndex + 1].toInt().toFloat()
      sum += sqrt(real * real + imaginary * imaginary) / MAX_BIN_MAGNITUDE
      bins++
    }
    if (bins == 0) return 0f
    return (sum / bins).coerceIn(0f, 1f)
  }

  /** Magnitude of a full-scale signed byte pair: sqrt(127^2 + 127^2), rounded. */
  private const val MAX_BIN_MAGNITUDE = 180f

  /** How much a wash's alpha grows at pulse 1. At rest (or under reduced motion) this is 1. */
  fun alphaScale(pulse: Float, motionEnabled: Boolean): Float {
    if (!motionEnabled || pulse.isNaN()) return 1f
    return 1f + 0.38f * pulse.coerceIn(0f, 1f)
  }

  /** How much a wash's radius grows at pulse 1. At rest (or under reduced motion) this is 1. */
  fun radiusScale(pulse: Float, motionEnabled: Boolean): Float {
    if (!motionEnabled || pulse.isNaN()) return 1f
    return 1f + 0.10f * pulse.coerceIn(0f, 1f)
  }

  /**
   * Turns raw bass levels into the displayed pulse: fast attack so hits land on the beat, slow
   * release so the glow settles instead of flickering, and a slow baseline plus decaying peak so
   * the pulse is relative to the song's own loud passages rather than absolute volume. A steady
   * tone therefore calms down (its level becomes the baseline) instead of pinning the glow high.
   *
   * One instance per pulse source. [update] is synchronized because Visualizer callbacks arrive
   * off the main thread while the paused-decay loop runs on it.
   */
  class BassPulseSmoother {

    private var level = 0f
    private var baseline = 0f
    private var peak = 0f
    private var initialized = false

    @Synchronized
    fun reset() {
      level = 0f
      baseline = 0f
      peak = 0f
      initialized = false
    }

    @Synchronized
    fun current(): Float = level

    /**
     * Feeds one raw bass sample. With [playing] false the pulse simply decays toward rest and
     * the baseline/peak stay untouched, so resuming playback does not restart from silence.
     */
    @Synchronized
    fun update(raw: Float, playing: Boolean): Float {
      val r = if (raw.isNaN()) 0f else raw.coerceIn(0f, 1f)
      if (!playing) {
        level += (0f - level) * RELEASE_ALPHA
        if (level < REST_EPSILON) level = 0f
        return level
      }
      if (!initialized) {
        baseline = r
        peak = r
        initialized = true
      }
      // The baseline chases sustained loudness slowly; the peak forgets old hits even slower.
      baseline += (r - baseline) * BASELINE_ALPHA
      peak = maxOf(r, peak * PEAK_DECAY)
      if (peak < baseline) peak = baseline
      val range = peak - baseline
      val normalized =
        if (range > MIN_RANGE) ((r - baseline) / range).coerceIn(0f, 1f) else r * 0.5f
      val target = normalized.pow(CURVE_EXPONENT)
      level += (target - level) * if (target > level) ATTACK_ALPHA else RELEASE_ALPHA
      level = level.coerceIn(0f, 1f)
      return level
    }

    private companion object {
      const val ATTACK_ALPHA = 0.6f
      const val RELEASE_ALPHA = 0.15f
      const val BASELINE_ALPHA = 0.03f
      const val PEAK_DECAY = 0.995f
      const val MIN_RANGE = 0.03f
      const val CURVE_EXPONENT = 1.5f
      const val REST_EPSILON = 0.001f
    }
  }
}

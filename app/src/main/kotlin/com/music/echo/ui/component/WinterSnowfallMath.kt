package echo.music.iad1tya.ui.component

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure math for the live winter snowfall overlay.
 *
 * Flakes are generated once (deterministically from [ROOT_SEED]) and then positioned with plain
 * arithmetic from the frame time, so the draw loop needs no per-flake allocations. Three depth
 * layers give heavy parallax: far flakes are small, slow and faint; near flakes are large, fast
 * and bright. Vertical position wraps around the screen edges so flakes fall forever;
 * horizontal sway is clamped at the edges so it never teleports across the screen.
 */
object WinterSnowfallMath {

  const val LAYER_FAR = 0
  const val LAYER_MID = 1
  const val LAYER_NEAR = 2

  const val FAR_COUNT = 64
  const val MID_COUNT = 56
  const val NEAR_COUNT = 36
  const val TOTAL_COUNT = FAR_COUNT + MID_COUNT + NEAR_COUNT

  const val ROOT_SEED = 20261218

  /**
   * Snowfall is opt-in: with no saved setting, snow stays off until the user turns it on
   * in Settings > Appearance. A saved value always wins over this default.
   */
  const val DEFAULT_ENABLED = false

  data class Flake(
    val index: Int,
    val layer: Int,
    /** 0 = farthest, 1 = nearest. */
    val depth01: Float,
    /** Starting horizontal position as a fraction of the width. */
    val baseXFrac: Float,
    /** Starting vertical position as a fraction of the wrap range. */
    val startYFrac: Float,
    /** Fraction of the screen height crossed per second. */
    val speedFracPerSec: Float,
    /** Horizontal sway amplitude as a fraction of the width. */
    val swayAmpFrac: Float,
    val swayFreqRadPerSec: Float,
    val phaseRad: Float,
    val twinkleFreqRadPerSec: Float,
    val twinklePhaseRad: Float,
    /** Flake radius as a fraction of the smaller screen dimension. */
    val radiusFracOfMinDim: Float,
    val baseAlpha: Float,
  )

  fun flakes(): List<Flake> = List(TOTAL_COUNT) { flakeFor(it) }

  /**
   * Whether the snowfall overlay should be on screen right now. Both settings must have
   * loaded from storage first: gating on the pre-load defaults made snow flash at cold
   * start for anyone who had turned it (or animations) off. After loading, the snow
   * setting off always wins and the global animations toggle calms snow when disabled.
   */
  fun shouldShow(
    snowLoaded: Boolean,
    snowEnabled: Boolean,
    animationsLoaded: Boolean,
    animationsEnabled: Boolean,
  ): Boolean = snowLoaded && animationsLoaded && snowEnabled && animationsEnabled

  fun layerFor(index: Int): Int =
    when {
      index < FAR_COUNT -> LAYER_FAR
      index < FAR_COUNT + MID_COUNT -> LAYER_MID
      else -> LAYER_NEAR
    }

  fun flakeFor(index: Int): Flake {
    require(index in 0 until TOTAL_COUNT) { "flake index out of range: $index" }
    val layer = layerFor(index)
    val rnd = Random(ROOT_SEED * 31 + index * 1013904223)
    val depth01 =
      when (layer) {
        LAYER_FAR -> 0f
        LAYER_MID -> 0.5f
        else -> 1f
      }
    fun range(min: Float, max: Float): Float = min + rnd.nextFloat() * (max - min)
    val twoPi = 6.2831855f
    return Flake(
      index = index,
      layer = layer,
      depth01 = depth01,
      baseXFrac = rnd.nextFloat(),
      startYFrac = rnd.nextFloat(),
      speedFracPerSec =
        when (layer) {
          LAYER_FAR -> range(0.045f, 0.065f)
          LAYER_MID -> range(0.080f, 0.110f)
          else -> range(0.130f, 0.190f)
        },
      swayAmpFrac =
        when (layer) {
          LAYER_FAR -> range(0.010f, 0.020f)
          LAYER_MID -> range(0.014f, 0.026f)
          else -> range(0.018f, 0.032f)
        },
      swayFreqRadPerSec =
        when (layer) {
          LAYER_FAR -> range(0.6f, 1.1f)
          LAYER_MID -> range(0.8f, 1.4f)
          else -> range(1.0f, 1.7f)
        },
      phaseRad = rnd.nextFloat() * twoPi,
      twinkleFreqRadPerSec = range(0.8f, 2.2f),
      twinklePhaseRad = rnd.nextFloat() * twoPi,
      radiusFracOfMinDim =
        when (layer) {
          LAYER_FAR -> range(0.0035f, 0.0055f)
          LAYER_MID -> range(0.006f, 0.009f)
          else -> range(0.0095f, 0.0135f)
        },
      baseAlpha =
        when (layer) {
          LAYER_FAR -> range(0.38f, 0.55f)
          LAYER_MID -> range(0.58f, 0.78f)
          else -> range(0.82f, 1f)
        },
    )
  }

  /** Slow global wind gust in [-1, 1]: two incommensurate sines so it never feels periodic. */
  fun gustAt(timeSec: Float): Float =
    ((sin(timeSec * 0.23f) + sin(timeSec * 0.071f + 1.3f)) * 0.5f).coerceIn(-1f, 1f)

  fun speedModifier(gust: Float): Float = 1f + 0.18f * gust

  /**
   * Analytic integral of [gustAt] from 0 to [timeSec]:
   * integral of 0.5 * (sin(0.23s) + sin(0.071s + 1.3)) ds
   * = 0.5 * ((1 - cos(0.23t)) / 0.23 + (cos(1.3) - cos(0.071t + 1.3)) / 0.071).
   * The coerceIn in [gustAt] never activates (the sine sum times 0.5 already lies in [-1, 1]),
   * so this integral is exact for the gust the overlay actually applies.
   */
  fun gustIntegralAt(timeSec: Float): Float =
    0.5f *
      ((1f - cos(timeSec * 0.23f)) / 0.23f +
        (cos(1.3f) - cos(timeSec * 0.071f + 1.3f)) / 0.071f)

  /**
   * Effective falling seconds: the integral of [speedModifier] over time,
   * t + 0.18 * integral of gust. Its derivative is 1 + 0.18 * gust(t), which stays in
   * [0.82, 1.18], so travelled distance is strictly increasing and continuous. Using the
   * instantaneous gust times total elapsed time instead would lurch by whole screen
   * heights once the gust swings after a minute or so of snowfall.
   */
  fun effectiveSecondsAt(timeSec: Float): Float = timeSec + 0.18f * gustIntegralAt(timeSec)

  /** Unwrapped downward distance travelled by [flake] at [timeMs], in px. */
  fun travelledPx(flake: Flake, heightPx: Float, timeMs: Long): Float =
    flake.speedFracPerSec * heightPx * effectiveSecondsAt(timeMs / 1000f)

  /** Euclidean wrap into [0, range); handles negative drift from gusts and sway. */
  fun wrap(value: Float, range: Float): Float {
    if (range <= 0f) return 0f
    val remainder = value % range
    return if (remainder < 0f) remainder + range else remainder
  }

  fun radiusAt(flake: Flake, minDimPx: Float): Float = flake.radiusFracOfMinDim * minDimPx

  fun marginFor(flake: Flake, minDimPx: Float): Float = radiusAt(flake, minDimPx) * 2f + 4f

  fun xAt(flake: Flake, widthPx: Float, heightPx: Float, timeMs: Long, gust: Float): Float {
    if (widthPx <= 0f || heightPx <= 0f) return 0f
    val minDim = minOf(widthPx, heightPx)
    val margin = marginFor(flake, minDim)
    val timeSec = timeMs / 1000f
    val sway =
      sin(timeSec * flake.swayFreqRadPerSec + flake.phaseRad) * flake.swayAmpFrac * widthPx
    val gustDrift = gust * (0.015f + 0.045f * flake.depth01) * widthPx
    val raw = flake.baseXFrac * widthPx + sway + gustDrift
    // Sway and gust drift are oscillatory (no net horizontal travel), so clamp at the edges
    // instead of wrapping: wrapping would teleport a flake across the screen whenever its
    // sway carried it past a boundary, and it could flicker back and forth there.
    return raw.coerceIn(-margin, widthPx + margin)
  }

  fun yAt(flake: Flake, widthPx: Float, heightPx: Float, timeMs: Long): Float {
    if (widthPx <= 0f || heightPx <= 0f) return 0f
    val minDim = minOf(widthPx, heightPx)
    val margin = marginFor(flake, minDim)
    val range = heightPx + margin * 2f
    val raw = flake.startYFrac * range + travelledPx(flake, heightPx, timeMs)
    return wrap(raw, range) - margin
  }

  fun alphaAt(flake: Flake, timeMs: Long): Float {
    val timeSec = timeMs / 1000f
    val twinkle =
      0.78f + 0.22f * sin(timeSec * flake.twinkleFreqRadPerSec + flake.twinklePhaseRad)
    return (flake.baseAlpha * twinkle).coerceIn(0.05f, 1f)
  }
}

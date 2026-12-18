package echo.music.iad1tya.ui.component

import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure math for the live winter snowfall overlay.
 *
 * Flakes are generated once (deterministically from [ROOT_SEED]) and then positioned with plain
 * arithmetic from the frame time, so the draw loop needs no per-flake allocations. Three depth
 * layers give heavy parallax: far flakes are small, slow and faint; near flakes are large, fast
 * and bright. All positions wrap around the screen edges, so flakes never clump at a border.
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
          LAYER_FAR -> range(0.030f, 0.048f)
          LAYER_MID -> range(0.055f, 0.085f)
          else -> range(0.095f, 0.145f)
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
    return wrap(raw, widthPx + margin * 2f) - margin
  }

  fun yAt(flake: Flake, widthPx: Float, heightPx: Float, timeMs: Long, gust: Float): Float {
    if (widthPx <= 0f || heightPx <= 0f) return 0f
    val minDim = minOf(widthPx, heightPx)
    val margin = marginFor(flake, minDim)
    val range = heightPx + margin * 2f
    val timeSec = timeMs / 1000f
    val travelled =
      flake.speedFracPerSec * heightPx * timeSec * speedModifier(gust)
    val raw = flake.startYFrac * range + travelled
    return wrap(raw, range) - margin
  }

  fun alphaAt(flake: Flake, timeMs: Long): Float {
    val timeSec = timeMs / 1000f
    val twinkle =
      0.78f + 0.22f * sin(timeSec * flake.twinkleFreqRadPerSec + flake.twinklePhaseRad)
    return (flake.baseAlpha * twinkle).coerceIn(0.05f, 1f)
  }
}

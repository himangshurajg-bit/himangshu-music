package echo.music.iad1tya.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WinterSnowfallMathTest {

  private val flakes = WinterSnowfallMath.flakes()

  @Test
  fun layerCountsAreHeavy() {
    assertEquals(156, WinterSnowfallMath.TOTAL_COUNT)
    assertEquals(64, WinterSnowfallMath.FAR_COUNT)
    assertEquals(56, WinterSnowfallMath.MID_COUNT)
    assertEquals(36, WinterSnowfallMath.NEAR_COUNT)
    assertEquals(WinterSnowfallMath.TOTAL_COUNT, flakes.size)
    assertEquals(
      WinterSnowfallMath.FAR_COUNT,
      flakes.count { it.layer == WinterSnowfallMath.LAYER_FAR },
    )
    assertEquals(
      WinterSnowfallMath.MID_COUNT,
      flakes.count { it.layer == WinterSnowfallMath.LAYER_MID },
    )
    assertEquals(
      WinterSnowfallMath.NEAR_COUNT,
      flakes.count { it.layer == WinterSnowfallMath.LAYER_NEAR },
    )
  }

  @Test
  fun shouldShowStaysHiddenUntilSettingsLoad() {
    // Cold start with saved-off settings: the defaults read as enabled, but nothing may
    // show before the stored values arrive (that flash was the reported bug).
    assertFalse(
      WinterSnowfallMath.shouldShow(
        snowLoaded = false,
        snowEnabled = true,
        animationsLoaded = false,
        animationsEnabled = true,
      ),
    )
    assertFalse(
      WinterSnowfallMath.shouldShow(
        snowLoaded = false,
        snowEnabled = false,
        animationsLoaded = true,
        animationsEnabled = true,
      ),
    )
    assertFalse(
      WinterSnowfallMath.shouldShow(
        snowLoaded = true,
        snowEnabled = true,
        animationsLoaded = false,
        animationsEnabled = true,
      ),
    )
  }

  @Test
  fun shouldShowFollowsSettingsOnceLoaded() {
    assertTrue(
      WinterSnowfallMath.shouldShow(
        snowLoaded = true,
        snowEnabled = true,
        animationsLoaded = true,
        animationsEnabled = true,
      ),
    )
    assertFalse(
      WinterSnowfallMath.shouldShow(
        snowLoaded = true,
        snowEnabled = false,
        animationsLoaded = true,
        animationsEnabled = true,
      ),
    )
    assertFalse(
      WinterSnowfallMath.shouldShow(
        snowLoaded = true,
        snowEnabled = true,
        animationsLoaded = true,
        animationsEnabled = false,
      ),
    )
  }

  @Test
  fun snowDefaultsOffUntilUserTurnsItOn() {
    // Fresh installs (no saved value) must start with snow off; a saved on/off choice
    // still wins over this default (see shouldShowFollowsSettingsOnceLoaded).
    assertFalse(WinterSnowfallMath.DEFAULT_ENABLED)
  }

  @Test
  fun generationIsDeterministic() {
    assertEquals(flakes, WinterSnowfallMath.flakes())
    assertEquals(
      WinterSnowfallMath.flakeFor(123),
      WinterSnowfallMath.flakeFor(123),
    )
  }

  @Test
  fun nearFlakesAreFasterBiggerAndBrighterThanFar() {
    fun avg(layer: Int, select: (WinterSnowfallMath.Flake) -> Float): Float =
      flakes.filter { it.layer == layer }.map(select).average().toFloat()
    assertTrue(
      avg(WinterSnowfallMath.LAYER_NEAR) { it.speedFracPerSec } >
        avg(WinterSnowfallMath.LAYER_FAR) { it.speedFracPerSec },
    )
    assertTrue(
      avg(WinterSnowfallMath.LAYER_NEAR) { it.radiusFracOfMinDim } >
        avg(WinterSnowfallMath.LAYER_FAR) { it.radiusFracOfMinDim },
    )
    assertTrue(
      avg(WinterSnowfallMath.LAYER_NEAR) { it.baseAlpha } >
        avg(WinterSnowfallMath.LAYER_FAR) { it.baseAlpha },
    )
    val midSpeed = avg(WinterSnowfallMath.LAYER_MID) { it.speedFracPerSec }
    assertTrue(midSpeed > avg(WinterSnowfallMath.LAYER_FAR) { it.speedFracPerSec })
    assertTrue(midSpeed < avg(WinterSnowfallMath.LAYER_NEAR) { it.speedFracPerSec })
  }

  @Test
  fun positionsStayOnScreenWrappedAtAnyTime() {
    val width = 1080f
    val height = 2400f
    val times = listOf(0L, 1_000L, 61_000L, 600_000L, 3_600_000L)
    for (flake in flakes) {
      val margin = WinterSnowfallMath.marginFor(flake, minOf(width, height))
      for (timeMs in times) {
        for (gust in listOf(-1f, 0f, 1f)) {
          val x = WinterSnowfallMath.xAt(flake, width, height, timeMs, gust)
          val y = WinterSnowfallMath.yAt(flake, width, height, timeMs)
          assertTrue("x=$x flake=${flake.index} t=$timeMs gust=$gust", x >= -margin && x <= width + margin)
          assertTrue("y=$y flake=${flake.index} t=$timeMs gust=$gust", y >= -margin && y <= height + margin)
        }
      }
    }
  }

  @Test
  fun flakesActuallyFallAndSway() {
    val flake = flakes.first()
    val y0 = WinterSnowfallMath.yAt(flake, 1080f, 2400f, 0L)
    val y1 = WinterSnowfallMath.yAt(flake, 1080f, 2400f, 2_000L)
    assertTrue(y1 != y0)
    val x0 = WinterSnowfallMath.xAt(flake, 1080f, 2400f, 0L, 0f)
    val x1 = WinterSnowfallMath.xAt(flake, 1080f, 2400f, 1_500L, 0f)
    assertTrue(x1 != x0)
  }

  @Test
  fun alphaTwinklesWithinBounds() {
    for (flake in flakes) {
      for (timeMs in listOf(0L, 777L, 5_000L, 123_456L)) {
        val alpha = WinterSnowfallMath.alphaAt(flake, timeMs)
        assertTrue(alpha in 0.05f..1f)
      }
    }
    val twinkles =
      flakes.any { flake ->
        WinterSnowfallMath.alphaAt(flake, 0L) != WinterSnowfallMath.alphaAt(flake, 2_500L)
      }
    assertTrue(twinkles)
  }

  @Test
  fun travelledDistanceIsStrictlyIncreasingWithRealGust() {
    // Simulate the overlay path the old code got wrong: fall speed modulated by the live
    // gust. The unwrapped travelled distance must never decrease, at any layer, over
    // several minutes of gust swings.
    val height = 2400f
    val stepMs = 50L
    val steps = (300_000L / stepMs).toInt()
    for (flake in flakes) {
      var prev = WinterSnowfallMath.travelledPx(flake, height, 0L)
      for (i in 1..steps) {
        val cur = WinterSnowfallMath.travelledPx(flake, height, i * stepMs)
        assertTrue(
          "travelled went backwards: flake=${flake.index} t=${i * stepMs} prev=$prev cur=$cur",
          cur > prev,
        )
        prev = cur
      }
    }
    assertEquals(0f, WinterSnowfallMath.gustIntegralAt(0f), 0.0001f)
    assertEquals(0f, WinterSnowfallMath.effectiveSecondsAt(0f), 0.0001f)
  }

  @Test
  fun yPositionHasNoLurchWithRealGust() {
    // Per-frame circular Y movement must stay within the fastest plausible fall distance
    // for that flake. The old instantaneous-gust x elapsed-time formula violated this by
    // whole screen heights once t grew large.
    val width = 1080f
    val height = 2400f
    val stepMs = 50L
    val stepSec = stepMs / 1000f
    val steps = (300_000L / stepMs).toInt()
    for (flake in flakes) {
      val margin = WinterSnowfallMath.marginFor(flake, minOf(width, height))
      val range = height + margin * 2f
      val bound = flake.speedFracPerSec * height * stepSec * 1.18f + 1f
      var prevY = WinterSnowfallMath.yAt(flake, width, height, 0L)
      for (i in 1..steps) {
        val y = WinterSnowfallMath.yAt(flake, width, height, i * stepMs)
        var delta = (y - prevY) % range
        if (delta > range / 2f) delta -= range
        if (delta < -range / 2f) delta += range
        assertTrue(
          "y lurched: flake=${flake.index} layer=${flake.layer} t=${i * stepMs} delta=$delta bound=$bound",
          kotlin.math.abs(delta) <= bound,
        )
        prevY = y
      }
    }
  }

  @Test
  fun xPositionIsContinuousWithRealGust() {
    // Horizontal sway/gust must move flakes smoothly: no teleport to the opposite edge
    // when sway carries a flake past a boundary.
    val width = 1080f
    val height = 2400f
    val stepMs = 50L
    val stepSec = stepMs / 1000f
    val steps = (300_000L / stepMs).toInt()
    for (flake in flakes) {
      // Max horizontal speed: sway derivative + gust-drift derivative (gust' <= 0.5*(0.23+0.071)).
      val gustAmpFrac = 0.015f + 0.045f * flake.depth01
      val maxSpeedPxPerSec =
        flake.swayAmpFrac * flake.swayFreqRadPerSec * width + gustAmpFrac * width * 0.16f
      val bound = maxSpeedPxPerSec * stepSec + 1f
      var prevX =
        WinterSnowfallMath.xAt(flake, width, height, 0L, WinterSnowfallMath.gustAt(0f))
      for (i in 1..steps) {
        val timeMs = i * stepMs
        val x =
          WinterSnowfallMath.xAt(
            flake,
            width,
            height,
            timeMs,
            WinterSnowfallMath.gustAt(timeMs / 1000f),
          )
        assertTrue(
          "x teleported: flake=${flake.index} layer=${flake.layer} t=$timeMs dx=${x - prevX} bound=$bound",
          kotlin.math.abs(x - prevX) <= bound,
        )
        prevX = x
      }
    }
  }

  @Test
  fun layerSpeedRangesStayDisjointAndReadAsFalling() {
    val far = flakes.filter { it.layer == WinterSnowfallMath.LAYER_FAR }.map { it.speedFracPerSec }
    val mid = flakes.filter { it.layer == WinterSnowfallMath.LAYER_MID }.map { it.speedFracPerSec }
    val near =
      flakes.filter { it.layer == WinterSnowfallMath.LAYER_NEAR }.map { it.speedFracPerSec }
    assertTrue(far.max() < mid.min())
    assertTrue(mid.max() < near.min())
    // Every layer visibly falls within a few seconds instead of reading as frozen.
    assertTrue(near.min() >= 0.13f)
    assertTrue(far.min() >= 0.045f)
  }

  @Test
  fun gustAndWrapBehave() {
    for (sec in 0 until 3600 step 37) {
      assertTrue(WinterSnowfallMath.gustAt(sec.toFloat()) in -1f..1f)
    }
    assertEquals(0f, WinterSnowfallMath.wrap(10f, 10f))
    assertEquals(9f, WinterSnowfallMath.wrap(-1f, 10f), 0.001f)
    assertEquals(2f, WinterSnowfallMath.wrap(22f, 10f), 0.001f)
    assertEquals(0f, WinterSnowfallMath.wrap(5f, 0f))
    assertEquals(0f, WinterSnowfallMath.xAt(flakes.first(), 0f, 0f, 1000L, 0f))
  }
}

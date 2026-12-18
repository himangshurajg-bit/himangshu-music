package echo.music.iad1tya.ui.component

import org.junit.Assert.assertEquals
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
          val y = WinterSnowfallMath.yAt(flake, width, height, timeMs, gust)
          assertTrue("x=$x flake=${flake.index} t=$timeMs gust=$gust", x >= -margin && x <= width + margin)
          assertTrue("y=$y flake=${flake.index} t=$timeMs gust=$gust", y >= -margin && y <= height + margin)
        }
      }
    }
  }

  @Test
  fun flakesActuallyFallAndSway() {
    val flake = flakes.first()
    val y0 = WinterSnowfallMath.yAt(flake, 1080f, 2400f, 0L, 0f)
    val y1 = WinterSnowfallMath.yAt(flake, 1080f, 2400f, 2_000L, 0f)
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

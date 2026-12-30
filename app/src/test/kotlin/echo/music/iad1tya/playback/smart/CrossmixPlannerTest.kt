package echo.music.iad1tya.playback.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossmixPlannerTest {

  @Test
  fun effectiveDurationAppliesMultiplierAndClamps() {
    assertEquals(5000L, CrossmixPlanner.effectiveDurationMs(5f, CrossmixLength.MEDIUM))
    assertEquals(3250L, CrossmixPlanner.effectiveDurationMs(5f, CrossmixLength.SHORT))
    assertEquals(18000L, CrossmixPlanner.effectiveDurationMs(30f, CrossmixLength.LONG))
  }

  @Test
  fun autoDurationFallsBackWithoutBpm() {
    assertEquals(
      CrossmixPlanner.effectiveDurationMs(5f, CrossmixLength.MEDIUM),
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.MEDIUM, null, 124f, sameKey = true),
    )
    assertEquals(
      CrossmixPlanner.effectiveDurationMs(5f, CrossmixLength.MEDIUM),
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.MEDIUM, 120f, null, sameKey = false),
    )
  }

  @Test
  fun autoDurationSameKeyCloseBpmBlendsLonger() {
    assertEquals(
      10000L,
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.MEDIUM, 120f, 124f, sameKey = true),
    )
  }

  @Test
  fun autoDurationMidAndClashingBpmBlendShorter() {
    assertEquals(
      7000L,
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.MEDIUM, 120f, 130f, sameKey = false),
    )
    assertEquals(
      4000L,
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.MEDIUM, 120f, 155f, sameKey = true),
    )
  }

  @Test
  fun autoDurationScalesWithLengthPreset() {
    val actual =
      CrossmixPlanner.autoDurationMs(5f, CrossmixLength.LONG, 120f, 122f, sameKey = true)
    assertTrue("actual=$actual", kotlin.math.abs(actual - 14500L) <= 1L)
  }
}

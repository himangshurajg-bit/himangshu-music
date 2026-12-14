package echo.music.iad1tya.ui.screens.equalizer.axion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxionBandGainsTest {

  @Test
  fun shortProfileIsPaddedToTenBands() {
    val normalized = normalizeAxionBandGains(floatArrayOf(1f, 2f, 3f))
    assertEquals(10, normalized.size)
    assertTrue(normalized.contentEquals(floatArrayOf(1f, 2f, 3f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)))
  }

  @Test
  fun longProfileIsTruncatedToTenBands() {
    val normalized = normalizeAxionBandGains(FloatArray(15) { it.toFloat() })
    assertEquals(10, normalized.size)
    assertEquals(9f, normalized[9])
  }

  @Test
  fun tenBandProfileIsUnchanged() {
    val input = FloatArray(10) { it * 1.5f }
    val normalized = normalizeAxionBandGains(input)
    assertEquals(10, normalized.size)
    assertTrue(normalized.contentEquals(input))
  }
}

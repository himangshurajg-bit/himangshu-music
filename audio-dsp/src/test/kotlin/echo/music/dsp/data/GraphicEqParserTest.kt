package echo.music.dsp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphicEqParserTest {

  @Test
  fun parsePairsExtractsFrequencyGainPairs() {
    val pairs = GraphicEqParser.parsePairs("GraphicEQ: 20 -0.3; 31 0.5; 1000 -1.2")
    assertEquals(3, pairs.size)
    assertEquals(20f, pairs[0].first, 0.001f)
    assertEquals(-0.3f, pairs[0].second, 0.001f)
    assertEquals(1000f, pairs[2].first, 0.001f)
    assertEquals(-1.2f, pairs[2].second, 0.001f)
  }

  @Test
  fun parsePairsSkipsMalformedTokens() {
    val pairs = GraphicEqParser.parsePairs("GraphicEQ: junk; 500 nope; 250 1.5;")
    assertEquals(listOf(250f to 1.5f), pairs)
  }

  @Test
  fun parseToTenBandsMapsToNearestTargetFrequencies() {
    val gains = GraphicEqParser.parseToTenBands("GraphicEQ: 20 -0.3; 31 0.5; 1000 -1.2")
    assertEquals(10, gains.size)
    // 31 Hz band takes the exact 31 Hz pair.
    assertEquals(0.5f, gains[0], 0.001f)
    // 62 Hz band is nearest to 31 Hz (distance 31) rather than 1000 Hz.
    assertEquals(0.5f, gains[1], 0.001f)
    // 1000 Hz band takes the exact 1000 Hz pair.
    assertEquals(-1.2f, gains[5], 0.001f)
  }

  @Test
  fun parseToTenBandsOfGarbageIsAllZero() {
    val gains = GraphicEqParser.parseToTenBands("not an eq string")
    assertTrue(gains.all { it == 0f })
  }
}

package echo.music.dsp.core

import echo.music.dsp.core.models.FilterType
import echo.music.dsp.core.parser.ParametricEQParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParametricEQParserTest {

  @Test
  fun testParseAutoEqTextBlock() {
    val autoEqText =
      """
      Preamp: -6.5 dB
      Filter 1: ON PK Fc 31 Hz Gain 5.2 dB Q 1.41
      Filter 2: ON LSC Fc 105 Hz Gain 3.0 dB Q 0.71
      Filter 3: ON HSC Fc 10000 Hz Gain -2.0 dB Q 0.71
      """
        .trimIndent()

    val eq = ParametricEQParser.parseText(autoEqText)
    assertEquals(-6.5, eq.preamp, 0.001)
    assertEquals(3, eq.bands.size)

    assertEquals(FilterType.PK, eq.bands[0].filterType)
    assertEquals(31.0, eq.bands[0].frequency, 0.001)
    assertEquals(5.2, eq.bands[0].gain, 0.001)
    assertEquals(1.41, eq.bands[0].q, 0.001)

    assertEquals(FilterType.LSC, eq.bands[1].filterType)
    assertEquals(FilterType.HSC, eq.bands[2].filterType)

    val validationErrors = ParametricEQParser.validate(eq)
    assertTrue("Parsed valid EQ should have zero validation errors", validationErrors.isEmpty())
  }

  @Test
  fun testPreservesDisabledBands() {
    val autoEqText =
      """
      Preamp: -1.0 dB
      Filter 1: OFF PK Fc 100 Hz Gain 2.0 dB Q 1.0
      Filter 2: ON PK Fc 200 Hz Gain 3.0 dB Q 1.0
      """
        .trimIndent()

    val eq = ParametricEQParser.parseText(autoEqText)
    assertEquals(2, eq.bands.size)
    assertEquals(100.0, eq.bands[0].frequency, 0.001)
    assertFalse(eq.bands[0].enabled)
    assertEquals(200.0, eq.bands[1].frequency, 0.001)
    assertTrue(eq.bands[1].enabled)
  }

  @Test
  fun testExportImportRoundTripPreservesBands() {
    val eq =
      echo.music.dsp.core.models.ParametricEQ(
        preamp = -3.0,
        bands =
          listOf(
            echo.music.dsp.core.models.ParametricEQBand(
              frequency = 100.0,
              gain = 2.0,
              q = 1.41,
              filterType = FilterType.PK,
              enabled = true,
            ),
            echo.music.dsp.core.models.ParametricEQBand(
              frequency = 1000.0,
              gain = -4.0,
              q = 0.71,
              filterType = FilterType.LSC,
              enabled = false,
            ),
          ),
      )

    val roundTripped = ParametricEQParser.parseText(ParametricEQParser.toString(eq))
    assertEquals(2, roundTripped.bands.size)
    assertTrue(roundTripped.bands[0].enabled)
    assertFalse(roundTripped.bands[1].enabled)
    assertEquals(FilterType.LSC, roundTripped.bands[1].filterType)

    val fileRoundTripped = ParametricEQParser.parseText(ParametricEQParser.toFileFormat(eq))
    assertEquals(2, fileRoundTripped.bands.size)
    assertTrue(fileRoundTripped.bands[0].enabled)
    assertFalse(fileRoundTripped.bands[1].enabled)
  }

  @Test
  fun testLegacyLinesWithoutOnOffParseAsEnabled() {
    val text =
      """
      Preamp: 0.0 dB
      Filter 1: PK Fc 31 Hz Gain 5.2 dB Q 1.41
      """
        .trimIndent()

    val eq = ParametricEQParser.parseText(text)
    assertEquals(1, eq.bands.size)
    assertTrue(eq.bands[0].enabled)
  }

  @Test
  fun testLpqHpqWithoutGainParseWithZeroGain() {
    val text =
      """
      Preamp: 0.0 dB
      Filter 1: ON LPQ Fc 1000 Hz Q 0.707
      Filter 2: ON HPQ Fc 80 Hz Q 0.707
      """
        .trimIndent()

    val eq = ParametricEQParser.parseText(text)
    assertEquals(2, eq.bands.size)
    assertEquals(FilterType.LPQ, eq.bands[0].filterType)
    assertEquals(0.0, eq.bands[0].gain, 0.001)
    assertEquals(FilterType.HPQ, eq.bands[1].filterType)
    assertEquals(0.0, eq.bands[1].gain, 0.001)
  }
}

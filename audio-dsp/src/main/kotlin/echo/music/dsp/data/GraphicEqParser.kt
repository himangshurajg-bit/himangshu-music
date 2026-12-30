package echo.music.dsp.data

/**
 * Shared AutoEq GraphicEQ text parser, adapted from the SimpMusic v2.8.0-v2.9.0
 * feature specs (GPL-3.0; "Based on SimpMusic by maxrave-dev").
 *
 * RajTune's AutoEq fetch flow parsed "GraphicEQ: 20 -0.3; 31 0.5; ..." inline in the
 * AutoEq bottom sheet and mapped it to the app's 10 bands there. This object is the
 * single parser/mapper for that format (preserving the existing nearest-frequency
 * behavior), ready for the bottom sheet to call. That UI wiring is held: local app
 * compiles on this computer were daemon-killed twice, so the app-module edit stays
 * unverified until CI. Headphone-profile caching stays with
 * EQProfileRepository/AutoEqBottomSheet — this file adds no second cache.
 */
object GraphicEqParser {

  /** The app's 10-band graphic-EQ center frequencies in Hz. */
  val TARGET_FREQUENCIES_HZ: List<Float> =
    listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

  /** Parses every "frequency gain" pair, skipping malformed tokens. */
  fun parsePairs(text: String): List<Pair<Float, Float>> =
    text
      .replace("GraphicEQ:", "")
      .split(";")
      .mapNotNull { token ->
        val parts = token.trim().split(" ").filter { it.isNotBlank() }
        if (parts.size >= 2) {
          val freq = parts[0].toFloatOrNull()
          val gain = parts[1].toFloatOrNull()
          if (freq != null && gain != null) freq to gain else null
        } else {
          null
        }
      }

  /**
   * Maps [text] onto the 10 target bands by nearest frequency (no distance
   * threshold, matching the previous inline behavior). Unparseable input yields
   * an all-zero curve.
   */
  fun parseToTenBands(text: String): FloatArray {
    val pairs = parsePairs(text)
    val result = FloatArray(TARGET_FREQUENCIES_HZ.size)
    for (i in TARGET_FREQUENCIES_HZ.indices) {
      val target = TARGET_FREQUENCIES_HZ[i]
      val closest = pairs.minByOrNull { kotlin.math.abs(it.first - target) }
      result[i] = closest?.second ?: 0f
    }
    return result
  }
}

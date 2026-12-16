package echo.music.iad1tya.constants

import org.junit.Assert.assertEquals
import org.junit.Test

class EffectiveAudioQualityTest {

  @Test
  fun dataSaverForcesLowOnBothNetworks() {
    assertEquals(
      AudioQuality.LOW,
      effectiveAudioQuality(
        dataSaver = true,
        isMetered = false,
        wifiQuality = AudioQuality.LOSSLESS,
        cellularQuality = AudioQuality.LOSSLESS,
      ),
    )
    assertEquals(
      AudioQuality.LOW,
      effectiveAudioQuality(
        dataSaver = true,
        isMetered = true,
        wifiQuality = AudioQuality.LOSSLESS,
        cellularQuality = AudioQuality.HIGH,
      ),
    )
  }

  @Test
  fun unmeteredUsesWifiRow() {
    assertEquals(
      AudioQuality.LOSSLESS,
      effectiveAudioQuality(
        dataSaver = false,
        isMetered = false,
        wifiQuality = AudioQuality.LOSSLESS,
        cellularQuality = AudioQuality.MEDIUM,
      ),
    )
  }

  @Test
  fun meteredUsesCellularRowNotWifiRow() {
    // The Wi-Fi row being Lossless must not leak onto mobile data: the cellular row decides.
    assertEquals(
      AudioQuality.MEDIUM,
      effectiveAudioQuality(
        dataSaver = false,
        isMetered = true,
        wifiQuality = AudioQuality.LOSSLESS,
        cellularQuality = AudioQuality.MEDIUM,
      ),
    )
  }

  @Test
  fun losslessCellularRowIsHonouredWhenMetered() {
    assertEquals(
      AudioQuality.LOSSLESS,
      effectiveAudioQuality(
        dataSaver = false,
        isMetered = true,
        wifiQuality = AudioQuality.HIGH,
        cellularQuality = AudioQuality.LOSSLESS,
      ),
    )
  }
}

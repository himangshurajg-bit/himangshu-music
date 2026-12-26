package echo.music.iad1tya.constants

import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchIntroStyleTest {

  @Test
  fun freshInstallDefaultsToOff() {
    // The legacy boolean defaults to false, so no intro plays until the owner picks one.
    assertEquals(LaunchIntroStyle.OFF, resolveLaunchIntroStyle(false, null))
    assertEquals(LaunchIntroStyle.OFF, resolveLaunchIntroStyle(false, "CODED"))
    assertEquals(LaunchIntroStyle.OFF, resolveLaunchIntroStyle(false, "VIDEO"))
    assertEquals(LaunchIntroStyle.OFF, resolveLaunchIntroStyle(false, "ORIGINAL"))
  }

  @Test
  fun legacyEnabledDefaultsToCoded() {
    // Existing installs that enabled the intro before styles existed keep the coded intro.
    assertEquals(LaunchIntroStyle.CODED, resolveLaunchIntroStyle(true, null))
    assertEquals(LaunchIntroStyle.CODED, resolveLaunchIntroStyle(true, ""))
    assertEquals(LaunchIntroStyle.CODED, resolveLaunchIntroStyle(true, "unknown"))
  }

  @Test
  fun savedStyleIsHonouredWhenEnabled() {
    assertEquals(LaunchIntroStyle.VIDEO, resolveLaunchIntroStyle(true, "VIDEO"))
    assertEquals(LaunchIntroStyle.ORIGINAL, resolveLaunchIntroStyle(true, "ORIGINAL"))
    assertEquals(LaunchIntroStyle.CODED, resolveLaunchIntroStyle(true, "CODED"))
    assertEquals(LaunchIntroStyle.OFF, resolveLaunchIntroStyle(true, "OFF"))
  }

  @Test
  fun fromNameFallsBackToCoded() {
    assertEquals(LaunchIntroStyle.CODED, LaunchIntroStyle.fromName(null))
    assertEquals(LaunchIntroStyle.VIDEO, LaunchIntroStyle.fromName("video"))
    assertEquals(LaunchIntroStyle.ORIGINAL, LaunchIntroStyle.fromName("original"))
    assertEquals(LaunchIntroStyle.OFF, LaunchIntroStyle.fromName("off"))
  }
}

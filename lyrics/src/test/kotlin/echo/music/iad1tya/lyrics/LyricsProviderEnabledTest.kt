package echo.music.iad1tya.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsProviderEnabledTest {

  @Test
  fun archiveTuneProviderSetMatchesPortedProviders() {
    assertEquals(
      setOf(
        "BetterLyrics Portato",
        "Binimum Lyrics",
        "lrc.red",
        "Megalobiz",
      ),
      LyricsProviderRegistry.archiveTuneProviderNames,
    )
  }

  @Test
  fun archiveTuneProviderNeedsMasterAndOwnSwitch() {
    assertTrue(
      LyricsProviderRegistry.isEffectivelyEnabled(
        "Binimum Lyrics",
        masterEnabled = true,
        providerEnabled = true,
      ),
    )
    assertFalse(
      LyricsProviderRegistry.isEffectivelyEnabled(
        "Binimum Lyrics",
        masterEnabled = false,
        providerEnabled = true,
      ),
    )
    assertFalse(
      LyricsProviderRegistry.isEffectivelyEnabled(
        "Megalobiz",
        masterEnabled = true,
        providerEnabled = false,
      ),
    )
  }

  @Test
  fun existingProviderIgnoresArchiveTuneMaster() {
    assertTrue(
      LyricsProviderRegistry.isEffectivelyEnabled(
        "LrcLib",
        masterEnabled = false,
        providerEnabled = true,
      ),
    )
    assertFalse(
      LyricsProviderRegistry.isEffectivelyEnabled(
        "Kugou",
        masterEnabled = true,
        providerEnabled = false,
      ),
    )
  }
}

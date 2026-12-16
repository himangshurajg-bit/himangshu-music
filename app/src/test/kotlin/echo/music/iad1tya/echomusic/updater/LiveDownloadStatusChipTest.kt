package echo.music.iad1tya.echomusic.updater

import echo.music.iad1tya.constants.LiveDownloadStatusChipKey
import echo.music.iad1tya.constants.shouldPromoteLiveDownloadStatusChip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDownloadStatusChipTest {

  @Test
  fun preferenceKeyIsStable() {
    assertEquals("liveDownloadStatusChip", LiveDownloadStatusChipKey.name)
  }

  @Test
  fun enabledOnAndroid16Promotes() {
    // API 36 is Android 16 (BAKLAVA), the first release with Live Updates.
    assertTrue(shouldPromoteLiveDownloadStatusChip(enabled = true, sdkInt = 36))
    assertTrue(shouldPromoteLiveDownloadStatusChip(enabled = true, sdkInt = 37))
  }

  @Test
  fun disabledOnAndroid16DoesNotPromote() {
    assertFalse(shouldPromoteLiveDownloadStatusChip(enabled = false, sdkInt = 36))
    assertFalse(shouldPromoteLiveDownloadStatusChip(enabled = false, sdkInt = 37))
  }

  @Test
  fun enabledBelowAndroid16DoesNotPromote() {
    assertFalse(shouldPromoteLiveDownloadStatusChip(enabled = true, sdkInt = 35))
    assertFalse(shouldPromoteLiveDownloadStatusChip(enabled = true, sdkInt = 28))
  }

  @Test
  fun disabledBelowAndroid16DoesNotPromote() {
    assertFalse(shouldPromoteLiveDownloadStatusChip(enabled = false, sdkInt = 35))
  }
}

package echo.music.iad1tya.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ManualSplitInstallFileNameTest {

  @Test
  fun unusedNameIsKept() {
    assertEquals("RajTune-base.apk", uniqueManualSplitCacheName("RajTune-base.apk") { false })
  }

  @Test
  fun duplicateNameGetsTheNextNumberedSibling() {
    val taken = setOf("RajTune-base.apk", "RajTune-base (1).apk")
    assertEquals(
      "RajTune-base (2).apk",
      uniqueManualSplitCacheName("RajTune-base.apk") { it in taken },
    )
  }

  @Test
  fun duplicateNameWithoutExtensionGetsNumberedToo() {
    assertEquals("split (1)", uniqueManualSplitCacheName("split") { it == "split" })
  }
}

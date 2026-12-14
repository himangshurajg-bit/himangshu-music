package echo.music.iad1tya.echomusic.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the split-install hand-off rules: the staged file set must have
 * unique names (a PackageInstaller session keys staged files by name), and
 * every failure status the receiver can report must map to the message the
 * user actually sees. Status literals are the platform values of
 * PackageInstaller.STATUS_FAILURE_*.
 */
class SplitInstallPolicyTest {

  @Test
  fun duplicateNamesAreReportedOnceSorted() {
    assertEquals(
      listOf("a.apk", "b.apk"),
      duplicateInstallFileNames(listOf("b.apk", "a.apk", "c.apk", "b.apk", "a.apk", "a.apk")),
    )
  }

  @Test
  fun uniqueNamesPass() {
    assertTrue(
      duplicateInstallFileNames(
        listOf("RajTune-base-gms-release.apk", "RajTune-split-arm64-v8a-gms-release.apk")
      ).isEmpty()
    )
    assertTrue(duplicateInstallFileNames(emptyList()).isEmpty())
  }

  @Test
  fun blockedFailureTellsUserToAllowUnknownApps() {
    assertEquals(
      "Android blocked the install. Check that RajTune is allowed to install unknown apps.",
      describeSplitInstallFailure(2, "ignored system text"),
    )
  }

  @Test
  fun invalidFailureAsksToUpdateAgain() {
    assertEquals(
      "Android could not read the downloaded update. Update again from the Update screen.",
      describeSplitInstallFailure(4, ""),
    )
  }

  @Test
  fun conflictFailurePointsAtTheFullDownload() {
    assertEquals(
      "The update conflicts with the installed app. Uninstall RajTune and install the full download.",
      describeSplitInstallFailure(5, ""),
    )
  }

  @Test
  fun storageAndIncompatibleFailuresAreSpecific() {
    assertEquals(
      "There is not enough free storage to install the update.",
      describeSplitInstallFailure(6, ""),
    )
    assertEquals(
      "The update is not compatible with this device.",
      describeSplitInstallFailure(7, ""),
    )
  }

  @Test
  fun unknownStatusKeepsTheSystemMessageOrFallsBack() {
    assertEquals("boom", describeSplitInstallFailure(1, "boom"))
    assertEquals("boom", describeSplitInstallFailure(99, "boom"))
    assertEquals(
      "The update could not be installed. Update again from the Update screen.",
      describeSplitInstallFailure(1, "  "),
    )
  }
}

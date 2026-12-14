package echo.music.iad1tya.echomusic.updater

import android.content.pm.PackageInstaller

/*
 * Pure decisions for split installs, kept free of framework calls (the status
 * constants are compile-time inlined) so the installer hand-off rules can be
 * unit-tested on the JVM. [SplitInstaller] and its broadcast receiver run
 * these; the receiver's failure wording is unchanged by the extraction.
 */

/**
 * Names staged more than once in [fileNames], sorted. A PackageInstaller
 * session keys staged files by name, so a duplicate name would silently
 * replace the earlier file inside the session.
 */
fun duplicateInstallFileNames(fileNames: List<String>): List<String> =
  fileNames.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()

/**
 * User-readable message for a failed split-install session status. Unknown
 * statuses keep the system's own message when it provides one.
 */
fun describeSplitInstallFailure(status: Int, systemMessage: String): String =
  when (status) {
    PackageInstaller.STATUS_FAILURE_BLOCKED ->
      "Android blocked the install. Check that RajTune is allowed to install unknown apps."
    PackageInstaller.STATUS_FAILURE_INVALID ->
      "Android could not read the downloaded update. Update again from the Update screen."
    PackageInstaller.STATUS_FAILURE_CONFLICT ->
      "The update conflicts with the installed app. Uninstall RajTune and install the full download."
    PackageInstaller.STATUS_FAILURE_STORAGE ->
      "There is not enough free storage to install the update."
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
      "The update is not compatible with this device."
    else ->
      systemMessage.ifBlank {
        "The update could not be installed. Update again from the Update screen."
      }
  }

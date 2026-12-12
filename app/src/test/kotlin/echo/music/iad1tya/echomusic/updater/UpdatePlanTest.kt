package echo.music.iad1tya.echomusic.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the parts of the update planner the existing tests do not reach: which ABI
 * is planned for, the tolerance for a differently spelled manifest key, and the build
 * number gate that stops the app offering a release Android would refuse to install.
 */
class UpdatePlanTest {

  private val repo = "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35"

  private fun asset(name: String, size: Long, sha: String, abi: String? = null) =
    ManifestSplitAsset(name = name, abi = abi, url = "$repo/$name", sizeBytes = size, sha256 = sha)

  private fun manifest(
    versionCode: Long? = 196L,
    packageName: String? = "com.himangshu.rajgogoi.music",
    variant: String? = "gms",
  ) =
    UpdateManifest(
      version = "v1.4.35",
      base = asset("RajTune-base-gms-release.apk", 100, "aaa"),
      splits =
        mapOf(
          "arm64-v8a" to asset("RajTune-split-arm64-v8a-gms-release.apk", 50, "bbb", "arm64-v8a"),
          "x86_64" to asset("RajTune-split-x86_64-gms-release.apk", 40, "ddd", "x86_64"),
        ),
      fallbackApk = asset("RajTune-universal-gms-release.apk", 200, "fff"),
      versionCode = versionCode,
      packageName = packageName,
      variant = variant,
    )

  @Test
  fun installedAbiPrefersTheAbiThatIsActuallyInstalled() {
    // A device that advertises arm64-v8a but runs a 32-bit install must keep getting
    // 32-bit splits, otherwise the update installs a native set the app never loads.
    val installed =
      InstalledSplitHashes(
        baseSha256 = "aaa",
        abiSha256 = mapOf(normalizeSplitName("config.armeabi_v7a") to "ccc"),
      )
    assertEquals("armeabi-v7a", installedAbi(installed, listOf("arm64-v8a", "armeabi-v7a")))
  }

  @Test
  fun installedAbiFallsBackToThePreferredAbiOnALegacyUniversalInstall() {
    val installed = InstalledSplitHashes(baseSha256 = "universal", abiSha256 = emptyMap())
    assertEquals("arm64-v8a", installedAbi(installed, listOf("arm64-v8a", "armeabi-v7a")))
    assertNull(installedAbi(installed, emptyList()))
  }

  @Test
  fun plannerDoesNotFallBackToAnotherAbiWhenTheInstalledOneIsMissing() {
    val installed = InstalledSplitHashes(baseSha256 = "aaa", abiSha256 = mapOf("armeabi-v7a" to "ccc"))
    val abi = installedAbi(installed, listOf("arm64-v8a", "armeabi-v7a"))
    // armeabi-v7a is not published in this manifest, so the caller must fall back to
    // the universal APK instead of silently staging an arm64 split.
    assertNull(planSplitUpdate(manifest(), abi, installed))
  }

  @Test
  fun manifestKeySpellingDoesNotMatter() {
    val installed = InstalledSplitHashes(baseSha256 = "aaa", abiSha256 = mapOf("x86-64" to "old"))
    val plan = planSplitUpdate(manifest(), "x86_64", installed)!!
    assertEquals(listOf("RajTune-split-x86_64-gms-release.apk"), plan.map { it.name })
  }

  @Test
  fun sameOrOlderBuildNumberIsNotInstallable() {
    assertTrue(manifestCanInstallOver(manifest(versionCode = 196L), 195L))
    assertFalse(manifestCanInstallOver(manifest(versionCode = 195L), 195L))
    assertFalse(manifestCanInstallOver(manifest(versionCode = 190L), 195L))
  }

  @Test
  fun manifestWithoutABuildNumberIsStillAccepted() {
    // Manifests published before the field existed keep working.
    assertTrue(manifestCanInstallOver(manifest(versionCode = null), 999L))
  }

  @Test
  fun parseReadsBuildNumberPackageAndVariant() {
    val json =
      """
      {
        "kind": "split",
        "version": "v1.4.35",
        "package": "com.himangshu.rajgogoi.music",
        "variant": "GMS",
        "versionCode": 196,
        "base": { "name": "b.apk", "url": "https://github.com/o/r/releases/download/v1.4.35/b.apk", "size": 10, "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" },
        "splits": {
          "arm64-v8a": { "name": "s.apk", "url": "https://github.com/o/r/releases/download/v1.4.35/s.apk", "size": 5, "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb" }
        }
      }
      """
        .trimIndent()
    val parsed = parseUpdateManifest(json)!!
    assertEquals(196L, parsed.versionCode)
    assertEquals("com.himangshu.rajgogoi.music", parsed.packageName)
    assertEquals("gms", parsed.variant)
    assertEquals("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", parsed.base.sha256)
  }

  @Test
  fun parseWithoutTheNewFieldsStaysCompatible() {
    val json =
      """
      {
        "version": "v1.4.31",
        "base": { "name": "b.apk", "url": "https://github.com/o/r/releases/download/v1.4.31/b.apk", "size": 10, "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" },
        "splits": {
          "arm64-v8a": { "name": "s.apk", "url": "https://github.com/o/r/releases/download/v1.4.31/s.apk", "size": 5, "sha256": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb" }
        }
      }
      """
        .trimIndent()
    val parsed = parseUpdateManifest(json)!!
    assertNull(parsed.versionCode)
    assertNull(parsed.packageName)
    assertNull(parsed.variant)
    assertNull(parsed.fallbackApk)
  }
}

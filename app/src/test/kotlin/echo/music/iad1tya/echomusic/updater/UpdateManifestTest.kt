package echo.music.iad1tya.echomusic.updater

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {

  private val manifestJson =
    """
    {
      "kind": "split",
      "version": "v1.4.31",
      "package": "com.himangshu.rajgogoi.music",
      "versionCode": 192,
      "base": {
        "name": "RajTune-base-gms-release.apk",
        "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-base-gms-release.apk",
        "size": 81000000,
        "sha256": "AAA"
      },
      "splits": {
        "arm64-v8a": {
          "name": "RajTune-split-arm64-v8a-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-arm64-v8a-gms-release.apk",
          "size": 29000000,
          "sha256": "BBB"
        },
        "armeabi-v7a": {
          "name": "RajTune-split-armeabi-v7a-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-armeabi-v7a-gms-release.apk",
          "size": 20000000,
          "sha256": "CCC"
        },
        "x86_64": {
          "name": "RajTune-split-x86_64-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-x86_64-gms-release.apk",
          "size": 23000000,
          "sha256": "DDD"
        },
        "x86": {
          "name": "RajTune-split-x86-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-x86-gms-release.apk",
          "size": 22000000,
          "sha256": "EEE"
        }
      },
      "fallbackApk": {
        "name": "RajTune-universal-gms-release.apk",
        "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-universal-gms-release.apk",
        "size": 166929546,
        "sha256": "FFF"
      }
    }
    """
      .trimIndent()

  private fun manifest(): UpdateManifest {
    val parsed = parseUpdateManifest(manifestJson)
    assertNotNull(parsed)
    return parsed!!
  }

  @Test
  fun parseReadsBaseSplitsAndFallback() {
    val m = manifest()
    assertEquals("v1.4.31", m.version)
    assertEquals("RajTune-base-gms-release.apk", m.base.name)
    assertEquals("aaa", m.base.sha256) // normalized to lowercase
    assertEquals(81000000L, m.base.sizeBytes)
    assertEquals(setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"), m.splits.keys)
    assertEquals("bbb", m.splits.getValue("arm64-v8a").sha256)
    assertEquals("FFF".lowercase(), m.fallbackApk!!.sha256)
  }

  @Test
  fun parseRejectsMalformedInput() {
    assertNull(parseUpdateManifest("not json"))
    assertNull(parseUpdateManifest("{}"))
    assertNull(parseUpdateManifest(JSONObject().put("base", JSONObject()).toString()))
  }

  @Test
  fun unchangedInstalledSetReinstallsFullSet() {
    val m = manifest()
    val installed =
      InstalledSplitHashes(
        baseSha256 = "aaa",
        abiSha256 = mapOf("arm64-v8a" to "bbb", "armeabi-v7a" to "ccc")
      )
    val plan = planSplitUpdate(m, "arm64-v8a", installed)
    assertNotNull(plan)
    assertEquals(listOf("RajTune-base-gms-release.apk", "RajTune-split-arm64-v8a-gms-release.apk"), plan!!.map { it.name })
  }

  @Test
  fun changedBaseOnlyDownloadsBase() {
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = "old", abiSha256 = mapOf("arm64-v8a" to "bbb"))
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    assertEquals(listOf("RajTune-base-gms-release.apk"), plan.map { it.name })
  }

  @Test
  fun changedSplitOnlyDownloadsThatSplit() {
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = "aaa", abiSha256 = mapOf("arm64-v8a" to "old"))
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    assertEquals(listOf("RajTune-split-arm64-v8a-gms-release.apk"), plan.map { it.name })
  }

  @Test
  fun bothChangedDownloadsBoth() {
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = "old", abiSha256 = mapOf("arm64-v8a" to "old"))
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    assertEquals(2, plan.size)
    assertTrue(plan.any { it.name == "RajTune-base-gms-release.apk" })
    assertTrue(plan.any { it.name == "RajTune-split-arm64-v8a-gms-release.apk" })
  }

  @Test
  fun legacyUniversalInstallFetchesFullSplitSetOnce() {
    val m = manifest()
    // Legacy universal install: base present (different hash), no config splits at all.
    val installed = InstalledSplitHashes(baseSha256 = "universal-old", abiSha256 = emptyMap())
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    assertEquals(2, plan.size)
  }

  @Test
  fun missingDeviceAbiReturnsNullForFallback() {
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = null, abiSha256 = emptyMap())
    assertNull(planSplitUpdate(m, "riscv64", installed))
    assertNull(planSplitUpdate(m, null, installed))
  }

  @Test
  fun installedSplitNamesAreNormalizedBeforeMatching() {
    val m = manifest()
    // PackageManager reports names like "config.arm64_v8a" via normalizeSplitName.
    val installed =
      InstalledSplitHashes(
        baseSha256 = "aaa",
        abiSha256 = mapOf(normalizeSplitName("config.arm64_v8a") to "bbb")
      )
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    // Hashes match, so only the no-op full-set reinstall remains.
    assertEquals(2, plan.size)
  }

  @Test
  fun x86_64AbiMatchesAfterNormalization() {
    val m = manifest()
    val installed =
      InstalledSplitHashes(
        baseSha256 = "aaa",
        abiSha256 = mapOf(normalizeSplitName("config.x86_64") to "old")
      )
    val plan = planSplitUpdate(m, "x86_64", installed)!!
    assertEquals(listOf("RajTune-split-x86_64-gms-release.apk"), plan.map { it.name })
  }
}

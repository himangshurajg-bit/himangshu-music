package echo.music.iad1tya.echomusic.updater

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {

  // Real 64-hex SHA-256 digests: the strict v2 parser rejects the old short
  // fixtures ("AAA", "BBB", ...), so fixtures must be full-length hashes.
  private val shaBase = "a".repeat(64)
  private val shaArm64 = "b".repeat(64)
  private val shaArmeabi = "c".repeat(64)
  private val shaX8664 = "d".repeat(64)
  private val shaX86 = "e".repeat(64)
  private val shaFallback = "f".repeat(64)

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
        "sha256": "$shaBase"
      },
      "splits": {
        "arm64-v8a": {
          "name": "RajTune-split-arm64-v8a-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-arm64-v8a-gms-release.apk",
          "size": 29000000,
          "sha256": "$shaArm64"
        },
        "armeabi-v7a": {
          "name": "RajTune-split-armeabi-v7a-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-armeabi-v7a-gms-release.apk",
          "size": 20000000,
          "sha256": "$shaArmeabi"
        },
        "x86_64": {
          "name": "RajTune-split-x86_64-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-x86_64-gms-release.apk",
          "size": 23000000,
          "sha256": "$shaX8664"
        },
        "x86": {
          "name": "RajTune-split-x86-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-split-x86-gms-release.apk",
          "size": 22000000,
          "sha256": "$shaX86"
        }
      },
      "fallbackApk": {
        "name": "RajTune-universal-gms-release.apk",
        "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-universal-gms-release.apk",
        "size": 166929546,
        "sha256": "$shaFallback"
      }
    }
    """
      .trimIndent()

  private val manifestV2Json =
    """
    {
      "kind": "split",
      "schemaVersion": 2,
      "version": "v1.4.35",
      "versionName": "1.4.35",
      "package": "com.himangshu.rajgogoi.music",
      "versionCode": 196,
      "channel": "beta",
      "rolloutPercent": 25,
      "forceUpdate": true,
      "minVersionCode": 190,
      "publishedAt": "2026-12-12T00:00:00Z",
      "base": {
        "name": "RajTune-base-gms-release.apk",
        "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35/RajTune-base-gms-release.apk",
        "size": 81000000,
        "sha256": "$shaBase"
      },
      "splits": {
        "arm64-v8a": {
          "name": "RajTune-split-arm64-v8a-gms-release.apk",
          "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35/RajTune-split-arm64-v8a-gms-release.apk",
          "size": 29000000,
          "sha256": "$shaArm64"
        }
      },
      "fallbackApk": {
        "name": "RajTune-universal-gms-release.apk",
        "url": "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35/RajTune-universal-gms-release.apk",
        "size": 166929546,
        "sha256": "$shaFallback"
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
    assertEquals(shaBase, m.base.sha256)
    assertEquals(81000000L, m.base.sizeBytes)
    assertEquals(setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"), m.splits.keys)
    assertEquals(shaArm64, m.splits.getValue("arm64-v8a").sha256)
    assertEquals(shaFallback, m.fallbackApk!!.sha256)
    // v1 manifest (no policy fields): defaults keep old behavior.
    assertEquals(1, m.schemaVersion)
    assertEquals(192L, m.versionCode)
    assertEquals("com.himangshu.rajgogoi.music", m.packageName)
    assertEquals("stable", m.channel)
    assertEquals(100, m.rolloutPercent)
    assertFalse(m.forceUpdate)
    assertEquals(0L, m.minVersionCode)
  }

  @Test
  fun parseReadsV2PolicyFields() {
    val m = parseUpdateManifest(manifestV2Json)
    assertNotNull(m)
    assertEquals(2, m!!.schemaVersion)
    assertEquals("1.4.35", m.versionName)
    assertEquals(196L, m.versionCode)
    assertEquals("com.himangshu.rajgogoi.music", m.packageName)
    assertEquals("beta", m.channel)
    assertEquals(25, m.rolloutPercent)
    assertTrue(m.forceUpdate)
    assertEquals(190L, m.minVersionCode)
    assertEquals("2026-12-12T00:00:00Z", m.publishedAt)
  }

  @Test
  fun parseClampsRolloutPercentTo100() {
    val json = manifestV2Json.replace("\"rolloutPercent\": 25", "\"rolloutPercent\": 150")
    assertEquals(100, parseUpdateManifest(json)!!.rolloutPercent)
  }

  @Test
  fun parseRejectsMalformedInput() {
    assertNull(parseUpdateManifest("not json"))
    assertNull(parseUpdateManifest("{}"))
    assertNull(parseUpdateManifest(JSONObject().put("base", JSONObject()).toString()))
  }

  @Test
  fun parseRejectsShortOrNonHexSha256() {
    assertNull(parseUpdateManifest(manifestJson.replace(shaBase, "AAA")))
    assertNull(parseUpdateManifest(manifestJson.replace(shaBase, "g".repeat(64))))
    assertNull(parseUpdateManifest(manifestJson.replace(shaArm64, "BBB")))
    assertFalse(isValidSha256("AAA"))
    assertTrue(isValidSha256(shaBase))
    assertTrue(isValidSha256(shaBase.uppercase()))
  }

  @Test
  fun parseRejectsNonGitHubOrPlainHttpUrls() {
    assertNull(
      parseUpdateManifest(
        manifestJson.replace(
          "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-base-gms-release.apk",
          "https://evil.example.com/RajTune-base-gms-release.apk",
        )
      )
    )
    assertNull(
      parseUpdateManifest(
        manifestJson.replace(
          "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-base-gms-release.apk",
          "http://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-base-gms-release.apk",
        )
      )
    )
    assertFalse(isAllowedReleaseAssetUrl("https://evil.example.com/releases/download/v1/x.apk"))
    assertTrue(
      isAllowedReleaseAssetUrl(
        "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.31/RajTune-base-gms-release.apk"
      )
    )
  }

  @Test
  fun parseRejectsNegativeSize() {
    assertNull(parseUpdateManifest(manifestJson.replace("\"size\": 81000000", "\"size\": -1")))
  }

  @Test
  fun unchangedInstalledSetReinstallsFullSet() {
    val m = manifest()
    val installed =
      InstalledSplitHashes(
        baseSha256 = shaBase,
        abiSha256 = mapOf("arm64-v8a" to shaArm64, "armeabi-v7a" to shaArmeabi)
      )
    val plan = planSplitUpdate(m, "arm64-v8a", installed)
    assertNotNull(plan)
    assertEquals(listOf("RajTune-base-gms-release.apk", "RajTune-split-arm64-v8a-gms-release.apk"), plan!!.map { it.name })
  }

  @Test
  fun changedBaseAlsoDownloadsDeviceSplitForCoherence() {
    // A new base carries a new versionCode: pairing it with a split inherited
    // from the previous version in the same install session would mix
    // versionCodes, so the device split is always downloaded with a new base.
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = "old", abiSha256 = mapOf("arm64-v8a" to shaArm64))
    val plan = planSplitUpdate(m, "arm64-v8a", installed)!!
    assertEquals(
      listOf("RajTune-base-gms-release.apk", "RajTune-split-arm64-v8a-gms-release.apk"),
      plan.map { it.name }
    )
  }

  @Test
  fun changedSplitOnlyDownloadsThatSplit() {
    val m = manifest()
    val installed = InstalledSplitHashes(baseSha256 = shaBase, abiSha256 = mapOf("arm64-v8a" to "old"))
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
        baseSha256 = shaBase,
        abiSha256 = mapOf(normalizeSplitName("config.arm64_v8a") to shaArm64)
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
        baseSha256 = shaBase,
        abiSha256 = mapOf(normalizeSplitName("config.x86_64") to "old")
      )
    val plan = planSplitUpdate(m, "x86_64", installed)!!
    assertEquals(listOf("RajTune-split-x86_64-gms-release.apk"), plan.map { it.name })
  }
}

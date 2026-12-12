package echo.music.iad1tya.echomusic.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaPolicyTest {

  private val baseAsset =
    ManifestSplitAsset(
      name = "RajTune-base-gms-release.apk",
      abi = null,
      url = "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35/RajTune-base-gms-release.apk",
      sizeBytes = 81_000_000L,
      sha256 = "a".repeat(64),
    )
  private val armAsset =
    ManifestSplitAsset(
      name = "RajTune-split-arm64-v8a-gms-release.apk",
      abi = "arm64-v8a",
      url = "https://github.com/himangshurajg-bit/himangshu-music/releases/download/v1.4.35/RajTune-split-arm64-v8a-gms-release.apk",
      sizeBytes = 29_000_000L,
      sha256 = "b".repeat(64),
    )

  private fun manifest(
    versionCode: Long = 196L,
    rolloutPercent: Int = 100,
    forceUpdate: Boolean = false,
    minVersionCode: Long = 0L,
    version: String = "v1.4.35",
  ): UpdateManifest =
    UpdateManifest(
      version = version,
      base = baseAsset,
      splits = mapOf("arm64-v8a" to armAsset),
      fallbackApk = null,
      schemaVersion = 2,
      versionName = version.removePrefix("v"),
      versionCode = versionCode,
      packageName = "com.himangshu.rajgogoi.music",
      channel = "stable",
      rolloutPercent = rolloutPercent,
      forceUpdate = forceUpdate,
      minVersionCode = minVersionCode,
      publishedAt = "2026-12-12T00:00:00Z",
    )

  private fun shouldOffer(
    manifest: UpdateManifest?,
    isNewerByTag: Boolean = true,
    currentVersionCode: Long = 195L,
    installId: String = "install-1",
    manualCheck: Boolean = false,
    skippedVersionTag: String = "",
    skippedVersionCode: Long = 0L,
    snoozedVersionTag: String = "",
    snoozedVersionCode: Long = 0L,
    snoozedUntilEpochMillis: Long = 0L,
    nowEpochMillis: Long = 1_000_000L,
    versionTag: String = "v1.4.35",
  ): Boolean =
    OtaPolicy.shouldOfferUpdate(
      isNewerByTag = isNewerByTag,
      versionTag = versionTag,
      manifest = manifest,
      currentVersionCode = currentVersionCode,
      installId = installId,
      manualCheck = manualCheck,
      skippedVersionTag = skippedVersionTag,
      skippedVersionCode = skippedVersionCode,
      snoozedVersionTag = snoozedVersionTag,
      snoozedVersionCode = snoozedVersionCode,
      snoozedUntilEpochMillis = snoozedUntilEpochMillis,
      nowEpochMillis = nowEpochMillis,
    )

  // ---- rollout bucket ----

  @Test
  fun rolloutBucketIsDeterministicAndInRange() {
    val first = OtaPolicy.rolloutBucket("install-1", 196L, "v1.4.35")
    val second = OtaPolicy.rolloutBucket("install-1", 196L, "v1.4.35")
    assertEquals(first, second)
    assertTrue(first in 0..99)
  }

  @Test
  fun rolloutPercent100AlwaysIncludesAnd0NeverIncludes() {
    assertTrue(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", 100))
    assertTrue(OtaPolicy.isInRollout("anyone", 1L, "v9", 100))
    assertFalse(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", 0))
    // Out-of-range values are coerced, not trusted.
    assertTrue(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", 500))
    assertFalse(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", -5))
  }

  @Test
  fun rolloutBoundaryFollowsBucket() {
    val bucket = OtaPolicy.rolloutBucket("install-1", 196L, "v1.4.35")
    // bucket < percent is included; bucket == percent is not.
    assertTrue(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", bucket + 1))
    assertFalse(OtaPolicy.isInRollout("install-1", 196L, "v1.4.35", bucket))
  }

  // ---- forced updates ----

  @Test
  fun forcedByFlagAndByMinVersionCode() {
    assertTrue(OtaPolicy.isForcedUpdate(manifest(forceUpdate = true), 195L))
    assertTrue(OtaPolicy.isForcedUpdate(manifest(minVersionCode = 196L), 195L))
    assertFalse(OtaPolicy.isForcedUpdate(manifest(minVersionCode = 195L), 195L))
    assertFalse(OtaPolicy.isForcedUpdate(manifest(), 195L))
    assertFalse(OtaPolicy.isForcedUpdate(null, 195L))
  }

  @Test
  fun forcedUpdateBypassesSkipSnoozeAndRollout() {
    val forced = manifest(forceUpdate = true, rolloutPercent = 0)
    assertTrue(
      shouldOffer(
        forced,
        skippedVersionTag = "v1.4.35",
        skippedVersionCode = 196L,
        snoozedVersionTag = "v1.4.35",
        snoozedVersionCode = 196L,
        snoozedUntilEpochMillis = 2_000_000L,
      )
    )
  }

  // ---- throttle ----

  @Test
  fun throttleOnlyAppliesToAutomaticChecksWithinWindow() {
    val now = 100_000_000L
    // Manual checks are never throttled.
    assertFalse(OtaPolicy.shouldThrottle(now - 1_000L, now, manualCheck = true))
    // No previous check recorded: not throttled.
    assertFalse(OtaPolicy.shouldThrottle(0L, now, manualCheck = false))
    // Automatic check inside the 6h window: throttled.
    assertTrue(OtaPolicy.shouldThrottle(now - 1_000L, now, manualCheck = false))
    assertTrue(
      OtaPolicy.shouldThrottle(now - OtaPolicy.AUTO_CHECK_THROTTLE_MS + 1, now, manualCheck = false)
    )
    // At/after the window: not throttled.
    assertFalse(OtaPolicy.shouldThrottle(now - OtaPolicy.AUTO_CHECK_THROTTLE_MS, now, manualCheck = false))
    assertFalse(OtaPolicy.shouldThrottle(now - OtaPolicy.AUTO_CHECK_THROTTLE_MS - 1, now, manualCheck = false))
    // Clock skew (last check in the future) must not throttle forever.
    assertFalse(OtaPolicy.shouldThrottle(now + 5_000L, now, manualCheck = false))
  }

  // ---- shouldOfferUpdate ----

  @Test
  fun notNewerByTagIsNeverOffered() {
    assertFalse(shouldOffer(manifest(), isNewerByTag = false))
  }

  @Test
  fun v2VersionCodeNotAheadIsNeverOffered() {
    assertFalse(shouldOffer(manifest(versionCode = 195L), currentVersionCode = 195L))
    assertFalse(shouldOffer(manifest(versionCode = 190L), currentVersionCode = 195L))
    assertTrue(shouldOffer(manifest(versionCode = 196L), currentVersionCode = 195L))
  }

  @Test
  fun skippedVersionHidesAutomaticButNotManualOffers() {
    val m = manifest()
    assertFalse(shouldOffer(m, skippedVersionTag = "v1.4.35"))
    assertFalse(shouldOffer(m, skippedVersionCode = 196L))
    assertTrue(shouldOffer(m, manualCheck = true, skippedVersionTag = "v1.4.35"))
  }

  @Test
  fun snoozedOfferHidesUntilExpiryAndManualIgnoresIt() {
    val m = manifest()
    val now = 1_000_000L
    assertFalse(
      shouldOffer(
        m,
        snoozedVersionTag = "v1.4.35",
        snoozedVersionCode = 196L,
        snoozedUntilEpochMillis = now + 1_000L,
        nowEpochMillis = now,
      )
    )
    // Expired snooze (now == until) offers again.
    assertTrue(
      shouldOffer(
        m,
        snoozedVersionTag = "v1.4.35",
        snoozedVersionCode = 196L,
        snoozedUntilEpochMillis = now,
        nowEpochMillis = now,
      )
    )
    assertTrue(
      shouldOffer(
        m,
        manualCheck = true,
        snoozedVersionTag = "v1.4.35",
        snoozedUntilEpochMillis = now + 1_000L,
        nowEpochMillis = now,
      )
    )
  }

  @Test
  fun rolloutGateHidesNonForcedOffersOutsideBucket() {
    val bucket = OtaPolicy.rolloutBucket("install-1", 196L, "v1.4.35")
    assertFalse(shouldOffer(manifest(rolloutPercent = bucket)))
    assertTrue(shouldOffer(manifest(rolloutPercent = bucket + 1)))
    assertFalse(shouldOffer(manifest(rolloutPercent = 0)))
    assertTrue(shouldOffer(manifest(rolloutPercent = 100)))
  }

  @Test
  fun legacyManifestWithoutVersionCodeSkipsRolloutGate() {
    // v1 manifests carry versionCode 0: policy falls back to tag ordering.
    val legacy = manifest(versionCode = 0L, rolloutPercent = 0)
    assertTrue(shouldOffer(legacy))
  }
}

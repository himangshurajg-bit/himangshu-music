package echo.music.iad1tya.echomusic.updater

import java.security.MessageDigest

/**
 * Pure release-policy decisions for OTA offers.
 *
 * This object deliberately has no Android dependencies so the rollout, force,
 * skip, snooze and throttle rules can be unit-tested directly. Persistence and
 * network fetching stay in `echomusicupdater.kt`.
 */
object OtaPolicy {
  /** Minimum gap between automatic (non-manual) update checks. */
  const val AUTO_CHECK_THROTTLE_MS: Long = 6L * 60L * 60L * 1000L

  /** How long dismissing the update prompt hides that same offer. */
  const val SNOOZE_DURATION_MS: Long = 3L * 24L * 60L * 60L * 1000L

  /** Stable bucket in `0..99` for one install + one target release. */
  fun rolloutBucket(installId: String, versionCode: Long, versionTag: String): Int {
    val seed = "$installId:$versionCode:$versionTag"
    val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
    var value = 0L
    for (i in 0 until 4) {
      value = (value shl 8) or (digest[i].toLong() and 0xffL)
    }
    return (value % 100L).toInt()
  }

  fun isInRollout(
    installId: String,
    versionCode: Long,
    versionTag: String,
    rolloutPercent: Int
  ): Boolean {
    val percent = rolloutPercent.coerceIn(0, 100)
    if (percent >= 100) return true
    if (percent <= 0) return false
    return rolloutBucket(installId, versionCode, versionTag) < percent
  }

  fun isForcedUpdate(manifest: UpdateManifest?, currentVersionCode: Long): Boolean {
    if (manifest == null) return false
    if (manifest.forceUpdate) return true
    return manifest.minVersionCode > 0L && currentVersionCode < manifest.minVersionCode
  }

  fun shouldThrottle(
    lastCheckEpochMillis: Long,
    nowEpochMillis: Long,
    manualCheck: Boolean
  ): Boolean {
    if (manualCheck) return false
    if (lastCheckEpochMillis <= 0L) return false
    val elapsed = nowEpochMillis - lastCheckEpochMillis
    return elapsed in 0 until AUTO_CHECK_THROTTLE_MS
  }

  fun shouldOfferUpdate(
    isNewerByTag: Boolean,
    versionTag: String,
    manifest: UpdateManifest?,
    currentVersionCode: Long,
    installId: String,
    manualCheck: Boolean,
    skippedVersionTag: String,
    skippedVersionCode: Long,
    snoozedVersionTag: String,
    snoozedVersionCode: Long,
    snoozedUntilEpochMillis: Long,
    nowEpochMillis: Long
  ): Boolean {
    if (!isNewerByTag) return false

    val targetVersionCode = manifest?.versionCode ?: 0L
    // A v2 manifest with a real versionCode wins over tag ordering: never offer
    // a build whose code is not ahead of the installed app.
    if (targetVersionCode > 0L && targetVersionCode <= currentVersionCode) return false

    if (isForcedUpdate(manifest, currentVersionCode)) return true

    if (!manualCheck) {
      val skippedByTag = skippedVersionTag.isNotBlank() && skippedVersionTag == versionTag
      val skippedByCode = targetVersionCode > 0L && skippedVersionCode == targetVersionCode
      if (skippedByTag || skippedByCode) return false

      val snoozedByTag = snoozedVersionTag.isBlank() || snoozedVersionTag == versionTag
      val snoozedByCode =
        targetVersionCode <= 0L || snoozedVersionCode <= 0L || snoozedVersionCode == targetVersionCode
      if (snoozedByTag && snoozedByCode && nowEpochMillis < snoozedUntilEpochMillis) return false
    }

    if (targetVersionCode > 0L && manifest != null) {
      val bucketTag = manifest.version.takeIf { it.isNotBlank() } ?: versionTag
      if (!isInRollout(installId, targetVersionCode, bucketTag, manifest.rolloutPercent)) {
        return false
      }
    }

    return true
  }
}

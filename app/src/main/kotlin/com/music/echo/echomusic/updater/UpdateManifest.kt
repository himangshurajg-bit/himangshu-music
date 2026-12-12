package echo.music.iad1tya.echomusic.updater

import java.net.URL
import org.json.JSONObject

/** One downloadable artifact of a split release (the base APK or a config split). */
data class ManifestSplitAsset(
  val name: String,
  val abi: String?,
  val url: String,
  val sizeBytes: Long,
  val sha256: String
)

/**
 * The `update-manifest.json` published next to every split release. The base APK
 * carries the app code, resources and assets; each entry of [splits] carries only
 * the native libraries for one ABI, so an update only needs to re-download the
 * artifacts whose sha256 changed.
 */
data class UpdateManifest(
  val version: String,
  val base: ManifestSplitAsset,
  val splits: Map<String, ManifestSplitAsset>,
  val fallbackApk: ManifestSplitAsset?,
  // Schema v2 release-policy fields. Older manifests omit them and get the
  // defaults below (full rollout, never forced, stable channel), so v1 and v2
  // manifests stay readable by both old and new apps.
  val schemaVersion: Int = 1,
  val versionName: String = "",
  val versionCode: Long = 0L,
  val packageName: String = "",
  val channel: String = "stable",
  val rolloutPercent: Int = 100,
  val forceUpdate: Boolean = false,
  val minVersionCode: Long = 0L,
  val publishedAt: String = ""
)

/** sha256 of the artifacts that are currently installed on the device. */
data class InstalledSplitHashes(
  val baseSha256: String?,
  /** ABI -> sha256 of the installed config split for that ABI (empty on a legacy universal install). */
  val abiSha256: Map<String, String>
)

/**
 * ABIs the release workflow builds config splits for, in build order.
 */
val SPLIT_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

/** Normalizes a split name ("config.arm64_v8a") to a comparable lowercase form ("arm64-v8a"). */
fun normalizeSplitName(splitName: String): String {
  return splitName.trim().lowercase().removePrefix("config.").replace('_', '-')
}

/** Normalizes an ABI string ("x86_64") to the same form as [normalizeSplitName] output. */
fun abiKey(abi: String): String = abi.trim().lowercase().replace('_', '-')

private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")

/** True when [sha256] is a full 64-hex-digit SHA-256 digest. */
fun isValidSha256(sha256: String): Boolean = SHA256_REGEX.matches(sha256.trim())

/**
 * True when [url] is an https GitHub release-asset download URL. Manifest URLs
 * are only ever used to fetch executable APKs, so anything else (a different
 * host, plain http, a non-download path) is rejected at parse time.
 */
fun isAllowedReleaseAssetUrl(url: String): Boolean =
  runCatching {
    val parsed = URL(url)
    parsed.protocol == "https" &&
      parsed.host.equals("github.com", ignoreCase = true) &&
      parsed.path.contains("/releases/download/")
  }.getOrDefault(false)

/** Parses the release's `update-manifest.json`; returns null when it is malformed or incomplete. */
fun parseUpdateManifest(jsonText: String): UpdateManifest? {
  return try {
    val root = JSONObject(jsonText)
    val base = root.optJSONObject("base")?.let { parseManifestAsset(it, abi = null) } ?: return null
    val splitsObject = root.optJSONObject("splits") ?: return null
    val splits = mutableMapOf<String, ManifestSplitAsset>()
    val keys = splitsObject.keys()
    while (keys.hasNext()) {
      val abi = keys.next()
      val asset = parseManifestAsset(splitsObject.getJSONObject(abi), abi) ?: return null
      splits[abi] = asset
    }
    if (splits.isEmpty()) return null
    val fallback = root.optJSONObject("fallbackApk")?.let { parseManifestAsset(it, abi = null) }
    val versionName = root.optString("versionName", "")
    UpdateManifest(
      version = root.optString("version", "").ifBlank { versionName },
      base = base,
      splits = splits,
      fallbackApk = fallback,
      schemaVersion = root.optInt("schemaVersion", 1),
      versionName = versionName,
      versionCode = root.optLong("versionCode", 0L),
      packageName = root.optString("package", ""),
      channel = root.optString("channel", "stable").takeIf { it.isNotBlank() } ?: "stable",
      rolloutPercent = root.optInt("rolloutPercent", 100).coerceIn(0, 100),
      forceUpdate = root.optBoolean("forceUpdate", false),
      minVersionCode = root.optLong("minVersionCode", 0L),
      publishedAt = root.optString("publishedAt", "")
    )
  } catch (_: Exception) {
    null
  }
}

private fun parseManifestAsset(obj: JSONObject, abi: String?): ManifestSplitAsset? {
  val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
  val url = obj.optString("url").takeIf { it.isNotBlank() } ?: return null
  if (!isAllowedReleaseAssetUrl(url)) return null
  val sha = obj.optString("sha256").takeIf { it.isNotBlank() } ?: return null
  if (!isValidSha256(sha)) return null
  val size = obj.optLong("size", -1L).takeIf { it >= 0 } ?: return null
  return ManifestSplitAsset(name = name, abi = abi, url = url, sizeBytes = size, sha256 = sha.lowercase())
}

/**
 * Decides which split-release artifacts the device must download.
 *
 * - the base APK is downloaded when its sha256 differs from the installed base;
 * - the device-ABI split is downloaded when it is missing (a legacy universal
 *   install has no splits, so one full split set is fetched once) or when its
 *   sha256 differs;
 * - when nothing differs but the release is still newer, the full set is
 *   reinstalled;
 * - returns null when the manifest carries no split for [deviceAbi], so the
 *   caller can fall back to the legacy single-APK flow.
 */
fun planSplitUpdate(
  manifest: UpdateManifest,
  deviceAbi: String?,
  installed: InstalledSplitHashes
): List<ManifestSplitAsset>? {
  val abi = deviceAbi ?: return null
  val abiAsset = manifest.splits[abi] ?: return null
  val selected = mutableListOf<ManifestSplitAsset>()
  val baseChanged =
    installed.baseSha256 == null ||
      !installed.baseSha256.equals(manifest.base.sha256, ignoreCase = true)
  if (baseChanged) {
    selected += manifest.base
  }
  val installedAbiHash = installed.abiSha256[abiKey(abi)]
  val splitMissingOrChanged =
    installedAbiHash == null || !installedAbiHash.equals(abiAsset.sha256, ignoreCase = true)
  // Coherence: a new base carries a new versionCode, so always pair it with the
  // device split built for that same versionCode instead of inheriting a split
  // from the previous version inside the same MODE_INHERIT_EXISTING session.
  // A split-only download happens only when the installed base already matches.
  if (baseChanged || splitMissingOrChanged) {
    selected += abiAsset
  }
  if (selected.isEmpty()) {
    selected += manifest.base
    selected += abiAsset
  }
  return selected
}

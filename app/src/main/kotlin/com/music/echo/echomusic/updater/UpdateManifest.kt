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
 *
 * [versionCode], [packageName] and [variant] are optional so manifests published
 * before those fields existed keep parsing; when they are present the client
 * refuses a release it could not install over the running build.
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
  /** Build number of the published artifacts; null on older manifests. */
  val versionCode: Long? = null,
  /** applicationId the artifacts were built for; null on older manifests. */
  val packageName: String? = null,
  /** Published build flavor, "gms" or "foss"; null on older manifests. */
  val variant: String? = null,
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

/**
 * Which descriptive bucket an updater changelog section belongs to.
 *
 * The updater shows only the new features added and the bug fixes included in
 * an update. A section whose title has bug-fix wording is [BUG_FIXES];
 * known non-feature sections (preserved, validation, verification,
 * check-on-your-phone, translations, documentation, other changes, known
 * issues, deliberately-excluded and removed-from notes, bare
 * download/install/limitations/notes headings, and blank/untitled sections)
 * are [OTHER] and never shown; every other section — including custom
 * feature headings such as "Highlights" or "Video intro" — is
 * [NEW_FEATURES], the same bucketing the release workflow applies when it
 * generates changelog.json, so every updater surface shows the same content.
 */
enum class UpdaterSectionKind { NEW_FEATURES, BUG_FIXES, OTHER }

/** Classifies one changelog section title; see [UpdaterSectionKind]. */
fun classifyUpdaterSection(title: String): UpdaterSectionKind {
  val normalized = title.trim().lowercase()
  if (normalized.isBlank()) return UpdaterSectionKind.OTHER
  // Sections that are never features or bug fixes, whatever surface parsed
  // them (workflow-generated changelog.json, a cached copy, or a GitHub
  // release-notes fallback). Mirrors the release workflow's drop list.
  val dropPhrases =
    listOf(
      "preserved",
      "validation",
      "verification",
      "still yours",
      "check on your phone",
      "translation",
      "documentation",
      "other changes",
      "full changelog",
      "known issue",
      "deliberately excluded",
      "removed from",
      "honest limit"
    )
  if (dropPhrases.any { it in normalized }) return UpdaterSectionKind.OTHER
  // Bare download/install instruction headings are not features, but a
  // feature heading that merely mentions downloads (e.g. "New download
  // progress bars", "Download status chip fixed") must not be dropped.
  if (
    normalized in
      setOf("download", "downloads", "install", "installation", "limitations", "notes")
  ) {
    return UpdaterSectionKind.OTHER
  }
  val words = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
  return when {
    words.any {
      it == "bug" || it == "bugs" || it == "hotfix" || it == "hotfixes" || it.startsWith("fix")
    } ->
      UpdaterSectionKind.BUG_FIXES
    else -> UpdaterSectionKind.NEW_FEATURES
  }
}

/**
 * Keeps only the new-feature and bug-fix sections of [this], normalised to
 * the titles "New features" / "Bug fixes" (the same titles the release
 * workflow generates), merging sections that map to the same bucket and
 * dropping blank or duplicate items. Every other section is dropped.
 */
fun List<ChangelogSection>.onlyNewFeaturesAndBugFixes(): List<ChangelogSection> {
  val grouped = linkedMapOf<UpdaterSectionKind, MutableList<String>>()
  forEach { section ->
    val kind = classifyUpdaterSection(section.title)
    if (kind == UpdaterSectionKind.OTHER) return@forEach
    val bucket = grouped.getOrPut(kind) { mutableListOf() }
    section.items
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .forEach { item -> if (item !in bucket) bucket.add(item) }
  }
  return grouped.mapNotNull { (kind, items) ->
    if (items.isEmpty()) {
      null
    } else {
      ChangelogSection(
        title = if (kind == UpdaterSectionKind.NEW_FEATURES) "New features" else "Bug fixes",
        items = items
      )
    }
  }
}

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
      versionCode = root.optLong("versionCode", -1L).takeIf { it > 0L },
      packageName = root.optString("package").takeIf { it.isNotBlank() },
      variant = root.optString("variant").takeIf { it.isNotBlank() }?.trim()?.lowercase(),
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
 * The ABI the installed package actually runs on.
 *
 * The ABI split that is already installed is authoritative: a device that
 * advertises arm64-v8a can still be running a 32-bit install, and staging a
 * split for the wrong ABI would install a native set the app never loads. A
 * legacy universal install has no splits, so the device's preferred ABI is used.
 */
fun installedAbi(installed: InstalledSplitHashes, supportedAbis: List<String>): String? {
  for (abi in supportedAbis) {
    if (installed.abiSha256.containsKey(abiKey(abi))) return abi
  }
  installed.abiSha256.keys.firstOrNull()?.let { return it }
  return supportedAbis.firstOrNull()
}

/**
 * True when [manifest]'s build number can be installed over [installedVersionCode].
 * Android rejects a same-or-older versionCode, so offering that download would only
 * waste the user's data on an install that cannot succeed. Manifests without a
 * versionCode (older releases) are trusted.
 */
fun manifestCanInstallOver(manifest: UpdateManifest, installedVersionCode: Long): Boolean {
  val code = manifest.versionCode ?: return true
  return code > installedVersionCode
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
  val wanted = abiKey(abi)
  val abiAsset =
    manifest.splits.entries.firstOrNull { abiKey(it.key) == wanted }?.value ?: return null
  val selected = mutableListOf<ManifestSplitAsset>()
  val baseChanged =
    installed.baseSha256 == null ||
      !installed.baseSha256.equals(manifest.base.sha256, ignoreCase = true)
  if (baseChanged) {
    selected += manifest.base
  }
  val installedAbiHash = installed.abiSha256[wanted]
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

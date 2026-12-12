package echo.music.iad1tya.echomusic.updater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import echo.music.iad1tya.echomusic.updater.downloadmanager.DownloadNotificationManager
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Outcome of handing downloaded splits to a PackageInstaller session. */
sealed interface SplitInstallOutcome {
  /** The session was committed; the system install prompt is now in charge. */
  object Started : SplitInstallOutcome

  /** The session could not be written or committed, or the files failed verification. */
  data class Failed(val message: String) : SplitInstallOutcome
}

/** sha256 hex of [file]; used for verifying downloads and for the installed-split hashes. */
fun sha256Hex(file: File): String {
  val digest = MessageDigest.getInstance("SHA-256")
  file.inputStream().use { input ->
    val buffer = ByteArray(64 * 1024)
    while (true) {
      val read = input.read(buffer)
      if (read == -1) break
      digest.update(buffer, 0, read)
    }
  }
  return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Package identity read from an APK file before it is handed to an installer. */
data class ApkIdentity(val packageName: String, val versionCode: Long)

/** Installed versionCode without relying on BuildConfig (flavor-dependent). */
fun getCurrentVersionCode(context: Context): Long {
  val info: PackageInfo =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
      ?: return 0L
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    info.longVersionCode
  } else {
    @Suppress("DEPRECATION") info.versionCode.toLong()
  }
}

/**
 * Verifies every file belongs to [expectedPackageName] (blank means this app)
 * and, when [expectedVersionCode] is positive, to exactly that versionCode.
 */
fun verifyApkFiles(
  context: Context,
  files: List<File>,
  expectedPackageName: String = "",
  expectedVersionCode: Long = 0L
): Boolean {
  if (files.isEmpty()) return false
  val wantedPackage = expectedPackageName.takeIf { it.isNotBlank() } ?: context.packageName
  return files.all { file ->
    val identity = inspectApkIdentity(context, file)
    identity != null &&
      identity.packageName == wantedPackage &&
      (expectedVersionCode <= 0L || identity.versionCode == expectedVersionCode)
  }
}

/** Reads package/version from [file] using [context]'s PackageManager. */
fun inspectApkIdentity(context: Context, file: File): ApkIdentity? {
  if (!file.isFile || file.length() == 0L) return null
  val info =
    runCatching {
      context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
    }.getOrNull()
      ?: return null
  val versionCode =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info.longVersionCode
    } else {
      @Suppress("DEPRECATION") info.versionCode.toLong()
    }
  return ApkIdentity(info.packageName.orEmpty(), versionCode)
}

/**
 * SHA-256 with a small persistent cache keyed by path + length + mtime.
 * Installed APK paths are stable until the next install, so repeat update
 * checks no longer re-hash roughly 100 MB every launch.
 */
fun sha256HexCached(context: Context, file: File): String {
  if (!file.isFile) return ""
  val prefs = context.getSharedPreferences("ota_hash_cache", Context.MODE_PRIVATE)
  val key = "sha256:${file.absolutePath}:${file.length()}:${file.lastModified()}"
  prefs.getString(key, null)?.takeIf { isValidSha256(it) }?.let { return it }
  val computed = sha256Hex(file)
  prefs.edit().putString(key, computed).apply()
  return computed
}

/** sha256 hex of [bytes]; used to compare signing certificates. */
fun sha256Hex(bytes: ByteArray): String =
  MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private const val HASH_CACHE_PREFS = "update_settings"
private const val HASH_CACHE_KEY = "installed_split_hashes"

/**
 * Hashes of the base APK and every installed config split, for the update planner.
 *
 * Hashing the installed set reads ~100 MB, and the update check runs on every app
 * start while an update is pending, so the result is cached and invalidated by the
 * install's versionCode and lastUpdateTime: those change on every install and
 * cannot change without one.
 */
@Suppress("DEPRECATION")
fun collectInstalledSplitHashes(context: Context): InstalledSplitHashes {
  val appInfo =
    runCatching { context.packageManager.getApplicationInfo(context.packageName, 0) }.getOrNull()
      ?: return InstalledSplitHashes(null, emptyMap())
  val packageInfo =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
      ?: return InstalledSplitHashes(null, emptyMap())
  val versionCode = versionCodeOf(packageInfo)
  val stamp = "$versionCode:${packageInfo.lastUpdateTime}"
  val prefs = context.getSharedPreferences(HASH_CACHE_PREFS, Context.MODE_PRIVATE)
  readCachedHashes(prefs.getString(HASH_CACHE_KEY, null), stamp)?.let { return it }

  val baseHash =
    appInfo.sourceDir?.let { path -> runCatching { sha256HexCached(context, File(path)) }.getOrNull() }
  val splitNames = appInfo.splitNames ?: emptyArray()
  val splitDirs = appInfo.splitSourceDirs ?: emptyArray()
  val abiHashes = mutableMapOf<String, String>()
  for (i in splitNames.indices) {
    val dir = splitDirs.getOrNull(i) ?: continue
    val hash = runCatching { sha256HexCached(context, File(dir)) }.getOrNull() ?: continue
    abiHashes[normalizeSplitName(splitNames[i])] = hash
  }
  val hashes = InstalledSplitHashes(baseHash, abiHashes)
  runCatching { prefs.edit().putString(HASH_CACHE_KEY, encodeHashes(stamp, hashes)).apply() }
  return hashes
}

private fun encodeHashes(stamp: String, hashes: InstalledSplitHashes): String {
  val root = JSONObject()
  root.put("stamp", stamp)
  hashes.baseSha256?.let { root.put("base", it) }
  val splits = JSONObject()
  hashes.abiSha256.forEach { (abi, hash) -> splits.put(abi, hash) }
  root.put("splits", splits)
  return root.toString()
}

private fun readCachedHashes(raw: String?, stamp: String): InstalledSplitHashes? {
  if (raw.isNullOrBlank()) return null
  return runCatching {
    val root = JSONObject(raw)
    if (root.optString("stamp") != stamp) return null
    val splitsObject = root.optJSONObject("splits") ?: return null
    val splits = mutableMapOf<String, String>()
    val keys = splitsObject.keys()
    while (keys.hasNext()) {
      val abi = keys.next()
      splits[abi] = splitsObject.getString(abi)
    }
    InstalledSplitHashes(root.optString("base").takeIf { it.isNotBlank() }, splits)
  }.getOrNull()
}

@Suppress("DEPRECATION")
private fun versionCodeOf(info: PackageInfo): Long =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

/** Reads a downloaded APK's package metadata without installing it. */
@Suppress("DEPRECATION")
fun archivePackageInfo(context: Context, file: File): PackageInfo? =
  runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.packageManager.getPackageArchiveInfo(
          file.absolutePath,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
      } else {
        context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
      }
    }
    .getOrNull()

@Suppress("DEPRECATION")
private fun signerDigests(info: PackageInfo): Set<String> {
  val signatures =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info.signingInfo?.apkContentsSigners
    } else {
      info.signatures
    } ?: return emptySet()
  return signatures.mapNotNull { runCatching { sha256Hex(it.toByteArray()) }.getOrNull() }.toSet()
}

/**
 * Checks that [files] can actually replace the running app before any of them is
 * handed to the installer: same applicationId, one shared build number, a newer
 * build number than the installed one, and the same signing certificate.
 *
 * Every condition here is one Android enforces at install time, so failing early
 * turns an opaque "App not installed" after a 100 MB download into a message that
 * says what is wrong with the release.
 *
 * @return null when the files are installable, otherwise a user-readable reason.
 */
@Suppress("DEPRECATION")
fun verifyDownloadedApks(context: Context, files: List<File>): String? {
  if (files.isEmpty()) return "No downloaded files to install."
  val installedInfo =
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
          )
        } else {
          context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
      }
      .getOrNull() ?: return "Could not read the installed app's details."
  val installedCode = versionCodeOf(installedInfo)
  val installedSigners = signerDigests(installedInfo)
  var releaseCode: Long? = null
  for (file in files) {
    val info = archivePackageInfo(context, file)
      ?: return "The downloaded file ${file.name} is not a readable APK."
    if (info.packageName != context.packageName) {
      return "The downloaded file ${file.name} belongs to ${info.packageName}, not to this app."
    }
    val code = versionCodeOf(info)
    val seen = releaseCode
    if (seen == null) {
      releaseCode = code
    } else if (seen != code) {
      return "The downloaded files come from different builds ($seen and $code)."
    }
    val signers = signerDigests(info)
    if (signers.isNotEmpty() && installedSigners.isNotEmpty() && signers != installedSigners) {
      return "The downloaded update is signed with a different key than the installed app."
    }
  }
  val code = releaseCode ?: return "Could not read the downloaded update's build number."
  if (code <= installedCode) {
    return "The downloaded update is build $code, which is not newer than the installed build " +
      "$installedCode. This release was published without a version bump, so Android will not " +
      "install it."
  }
  return null
}

object SplitInstaller {
  /**
   * Writes [files] (a base APK and/or config splits) into a PackageInstaller
   * session and commits it; the system then shows its own install prompt.
   *
   * MODE_INHERIT_EXISTING merges whole APK files: artifacts that were not
   * downloaded stay installed, so a native-only update only writes the
   * device's ABI split. Returns [SplitInstallOutcome.Failed] (the caller falls
   * back to the legacy full-APK flow) when anything about the session fails,
   * when the files do not match the running app, or on API < 26.
   */
  suspend fun installSplits(
    context: Context,
    files: List<File>,
    version: String
  ): SplitInstallOutcome {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return SplitInstallOutcome.Failed("Split installs need Android 8.0 or newer.")
    }
    if (files.isEmpty() || files.any { !it.isFile || it.length() == 0L }) {
      return SplitInstallOutcome.Failed(
        "The downloaded update is no longer available. Download it again."
      )
    }
    verifyDownloadedApks(context, files)?.let { return SplitInstallOutcome.Failed(it) }
    return withContext(Dispatchers.IO) {
      val requiredBytes = files.sumOf { it.length() }
      val usableBytes = runCatching { context.filesDir.usableSpace }.getOrNull() ?: 0L
      if (usableBytes > 0L && usableBytes < requiredBytes + (64L * 1024L * 1024L)) {
        return@withContext SplitInstallOutcome.Failed(
          "Not enough free storage to install the update. Free up some space and try again."
        )
      }
      var sessionId = -1
      try {
        val installer = context.packageManager.packageInstaller
        val params =
          PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_INHERIT_EXISTING).apply {
            // Tells the platform which installed package this session inherits and
            // lets package observers attribute the install.
            setAppPackageName(context.packageName)
            setSize(requiredBytes)
          }
        sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
          for (file in files) {
            session.openWrite(file.name, 0, file.length()).use { out ->
              file.inputStream().use { it.copyTo(out) }
              session.fsync(out)
            }
          }
          val resultIntent =
            Intent(context, UpdateSplitInstallReceiver::class.java).putExtra("version", version)
          val pendingIntent =
            PendingIntent.getBroadcast(
              context,
              1,
              resultIntent,
              PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
          session.commit(pendingIntent.intentSender)
        }
        SplitInstallOutcome.Started
      } catch (e: Exception) {
        Log.e("SplitInstaller", "Split install session failed: ${e.message}", e)
        if (sessionId >= 0) {
          runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        }
        SplitInstallOutcome.Failed(
          e.message?.takeIf { it.isNotBlank() }
            ?: "The update could not be handed to the Android installer."
        )
      }
    }
  }
}

/**
 * Receives the result of a committed split-install session.
 *
 * The platform's contract is that a non-success status is reported here and that
 * STATUS_PENDING_USER_ACTION carries an Intent the installer must launch: without
 * that, a session that needs the user's confirmation never completes and the app
 * would report a plain failure instead. A user who cancels the prompt is not an
 * error and is not notified.
 */
class UpdateSplitInstallReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val version = intent.getStringExtra("version").orEmpty()
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    when (status) {
      PackageInstaller.STATUS_SUCCESS -> Unit
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        val confirmation = pendingUserActionIntent(intent)
        if (confirmation == null) {
          notifyFailure(context, version, "The update could not be confirmed with Android.")
          return
        }
        confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(confirmation) }
          .onFailure {
            Log.w("SplitInstaller", "Could not show the install prompt: ${it.message}")
            notifyFailure(context, version, "The Android install prompt could not be opened.")
          }
      }
      PackageInstaller.STATUS_FAILURE_ABORTED -> {
        // The user cancelled the install prompt; the Update screen stays the
        // source of truth, so there is nothing to report.
        Log.i("SplitInstaller", "Split install cancelled by the user")
      }
      else -> {
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        Log.w("SplitInstaller", "Split install failed ($status): $message")
        notifyFailure(context, version, describeStatus(status, message))
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun pendingUserActionIntent(intent: Intent): Intent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    } else {
      intent.getParcelableExtra(Intent.EXTRA_INTENT)
    }

  private fun describeStatus(status: Int, systemMessage: String): String =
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

  private fun notifyFailure(context: Context, version: String, message: String) {
    try {
      DownloadNotificationManager.initialize(context)
      DownloadNotificationManager.showDownloadFailed(version, message)
    } catch (_: Exception) {
      // Notification is best-effort; the update screen remains the source of truth.
    }
  }
}

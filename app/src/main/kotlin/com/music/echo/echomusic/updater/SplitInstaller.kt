package echo.music.iad1tya.echomusic.updater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInfo
import android.os.Build
import android.util.Log
import echo.music.iad1tya.echomusic.updater.downloadmanager.DownloadNotificationManager
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of handing downloaded splits to a PackageInstaller session. */
enum class SplitInstallOutcome {
  /** The session was committed; the system install prompt is now in charge. */
  STARTED,

  /** The session could not be written or committed; the caller must fall back. */
  FAILED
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

/** Hashes of the base APK and every installed config split, for the update planner. */
fun collectInstalledSplitHashes(context: Context): InstalledSplitHashes {
  val appInfo =
    runCatching { context.packageManager.getApplicationInfo(context.packageName, 0) }.getOrNull()
      ?: return InstalledSplitHashes(null, emptyMap())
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
  return InstalledSplitHashes(baseHash, abiHashes)
}

object SplitInstaller {
  /**
   * Writes [files] (a base APK and/or config splits) into a PackageInstaller
   * session and commits it; the system then shows its own install prompt.
   *
   * MODE_INHERIT_EXISTING merges whole APK files: artifacts that were not
   * downloaded stay installed, so a native-only update only writes the
   * device's ABI split. Returns FAILED (the caller falls back to the legacy
   * full-APK flow) when anything about the session fails or on API < 26.
   */
  suspend fun installSplits(
    context: Context,
    files: List<File>,
    version: String
  ): SplitInstallOutcome {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return SplitInstallOutcome.FAILED
    if (files.isEmpty() || files.any { !it.isFile || it.length() == 0L }) {
      return SplitInstallOutcome.FAILED
    }
    return withContext(Dispatchers.IO) {
      var sessionId = -1
      try {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_INHERIT_EXISTING)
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
              0,
              resultIntent,
              PendingIntent.FLAG_MUTABLE
            )
          session.commit(pendingIntent.intentSender)
        }
        SplitInstallOutcome.STARTED
      } catch (e: Exception) {
        Log.e("SplitInstaller", "Split install session failed: ${e.message}", e)
        if (sessionId >= 0) {
          runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        }
        SplitInstallOutcome.FAILED
      }
    }
  }
}

/**
 * Receives the result of a committed split-install session. On success the
 * system UI already confirmed the install and the app restarts into the new
 * version, so nothing to do. On failure the user is told to retry from the
 * Update screen (which then offers the legacy full-APK flow).
 */
class UpdateSplitInstallReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val version = intent.getStringExtra("version").orEmpty()
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    if (status == PackageInstaller.STATUS_SUCCESS) return
    val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
    Log.w("SplitInstaller", "Split install failed: $message")
    try {
      DownloadNotificationManager.initialize(context)
      DownloadNotificationManager.showDownloadFailed(
        version,
        message.ifBlank {
          "Split update failed. Please update again from the Update screen."
        }
      )
    } catch (_: Exception) {
      // Notification is best-effort; the update screen remains the source of truth.
    }
  }
}

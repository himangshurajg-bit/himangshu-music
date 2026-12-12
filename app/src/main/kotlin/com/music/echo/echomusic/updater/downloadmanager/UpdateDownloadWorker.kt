package echo.music.iad1tya.echomusic.updater.downloadmanager

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import echo.music.iad1tya.R
import echo.music.iad1tya.echomusic.updater.isValidSha256
import echo.music.iad1tya.echomusic.updater.sha256Hex
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads a full universal APK or a selected split set.
 *
 * Downloads land in `<file>.part` first and resume across WorkManager retries
 * with an HTTP Range request when the server honours it (206). A `.part` file
 * is renamed to its final name only after size and (when supplied) SHA-256
 * verification pass. Universal downloads accept `expected_sha256` /
 * `expected_size` inputs from the release manifest; split downloads always
 * carry per-artifact hashes. Attempts are capped so a persistently failing
 * download cannot retry forever.
 */
class UpdateDownloadWorker(private val context: Context, workerParams: WorkerParameters) :
  CoroutineWorker(context, workerParams) {

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val version = inputData.getString("version") ?: "unknown"
      val fileSize = inputData.getString("file_size") ?: ""
      val splitUrls = inputData.getStringArray("split_urls")
      val isSplitWork = !splitUrls.isNullOrEmpty()

      if (runAttemptCount >= MAX_ATTEMPTS) {
        DownloadNotificationManager.showDownloadFailed(
          version,
          context.getString(R.string.download_failed)
        )
        return@withContext if (isSplitWork) {
          Result.failure(workDataOf("split_error" to "MAX_ATTEMPTS", "version" to version))
        } else {
          Result.failure(workDataOf("version" to version))
        }
      }

      try {
        DownloadNotificationManager.initialize(context)
        val startingNotification =
          DownloadNotificationManager.getDownloadStartingNotification(version, fileSize)
        val foregroundInfo =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
              DownloadNotificationManager.NOTIFICATION_ID,
              startingNotification,
              ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
          } else {
            ForegroundInfo(DownloadNotificationManager.NOTIFICATION_ID, startingNotification)
          }
        setForeground(foregroundInfo)
      } catch (_: Exception) {
      }

      // Split work carries no apk_url; check it before requiring one.
      if (isSplitWork) {
        return@withContext downloadSplits(
          version = version,
          urls = splitUrls!!,
          names = inputData.getStringArray("split_names"),
          expectedSha256 = inputData.getStringArray("split_sha256"),
          expectedSizes = inputData.getLongArray("split_sizes")
        )
      }

      val apkUrl = inputData.getString("apk_url") ?: return@withContext Result.failure()
      downloadUniversal(
        version = version,
        apkUrl = apkUrl,
        expectedSha256 = inputData.getString("expected_sha256"),
        expectedSize = inputData.getLong("expected_size", 0L)
      )
    }

  private suspend fun downloadUniversal(
    version: String,
    apkUrl: String,
    expectedSha256: String?,
    expectedSize: Long
  ): Result {
    val externalDownloadsDir =
      context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: return Result.failure(workDataOf("version" to version))
    val downloadDir = File(externalDownloadsDir, "echo_updates")
    if (!downloadDir.exists() && !downloadDir.mkdirs()) {
      return Result.failure(workDataOf("version" to version))
    }
    val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val isZip =
      apkUrl.contains("nightly.link", ignoreCase = true) ||
        apkUrl.endsWith(".zip", ignoreCase = true)
    val finalFile =
      if (isZip) File(downloadDir, "update-$safeVersion.zip")
      else File(downloadDir, "update-$safeVersion.apk")
    val partFile = File(finalFile.path + ".part")

    try {
      var existing = if (partFile.isFile) partFile.length() else 0L
      if (expectedSize > 0 && existing > expectedSize) {
        partFile.delete()
        existing = 0L
      }
      val opened =
        openGetFollowingRedirects(URL(apkUrl), readTimeoutMs = 30000, rangeStart = existing)
      val connection = opened.connection
      if (connection == null) {
        val code = opened.httpCode
        if (code == 416) { // Range Not Satisfiable: stale .part, restart fresh
          partFile.delete()
          return Result.retry()
        }
        if (code >= 500) return Result.retry()
        if (code > 0) {
          DownloadNotificationManager.showDownloadFailed(
            version,
            context.getString(R.string.server_error, code)
          )
        }
        return Result.failure(workDataOf("version" to version))
      }

      val append = existing > 0 && connection.responseCode == HttpURLConnection.HTTP_PARTIAL_CONTENT
      if (!append) existing = 0L
      val contentLength = connection.contentLengthLong
      val totalBytes =
        when {
          expectedSize > 0 -> expectedSize
          append && contentLength > 0 -> existing + contentLength
          contentLength > 0 -> contentLength
          else -> -1L
        }
      var bytesReadTotal = existing
      var lastProgress = -1
      var lastNotificationTime = 0L
      val buffer = ByteArray(64 * 1024)
      connection.inputStream.use { inputStream ->
        FileOutputStream(partFile, append).use { outputStream ->
          while (true) {
            val bytesRead = inputStream.read(buffer)
            if (bytesRead == -1) break
            if (isStopped) {
              outputStream.flush()
              return Result.retry()
            }
            outputStream.write(buffer, 0, bytesRead)
            bytesReadTotal += bytesRead
            if (totalBytes > 0) {
              val progress =
                (bytesReadTotal.toFloat() / totalBytes.toFloat() * 100).toInt().coerceIn(0, 100)
              val currentTime = System.currentTimeMillis()
              if (progress > lastProgress && currentTime - lastNotificationTime >= 1000) {
                lastProgress = progress
                lastNotificationTime = currentTime
                val progressNotification =
                  DownloadNotificationManager.getDownloadProgressNotification(progress, version)
                val notificationManager =
                  context.getSystemService(Context.NOTIFICATION_SERVICE) as
                    android.app.NotificationManager
                notificationManager.notify(
                  DownloadNotificationManager.NOTIFICATION_ID,
                  progressNotification
                )
                setProgress(
                  workDataOf(
                    "progress" to progress.toFloat() / 100f,
                    "bytes_downloaded" to bytesReadTotal,
                    "total_bytes" to totalBytes
                  )
                )
              }
            }
          }
          outputStream.flush()
        }
      }
      connection.disconnect()

      if (!partFile.isFile || partFile.length() == 0L) {
        partFile.delete()
        DownloadNotificationManager.showDownloadFailed(
          version,
          context.getString(R.string.download_failed)
        )
        return Result.failure(workDataOf("version" to version))
      }
      if (expectedSize > 0 && partFile.length() != expectedSize) {
        partFile.delete()
        DownloadNotificationManager.showDownloadFailed(version, "Downloaded file size mismatch")
        return Result.failure(workDataOf("version" to version))
      }
      if (totalBytes > 0 && expectedSize <= 0 && partFile.length() < totalBytes) {
        // Truncated stream: keep the partial file so the retry resumes it.
        return Result.retry()
      }
      val expectedHash = expectedSha256?.takeIf { isValidSha256(it) }
      if (expectedHash != null && !sha256Hex(partFile).equals(expectedHash, ignoreCase = true)) {
        partFile.delete()
        DownloadNotificationManager.showDownloadFailed(
          version,
          context.getString(R.string.download_failed)
        )
        return Result.failure(workDataOf("version" to version))
      }
      if (!moveFile(partFile, finalFile)) {
        return Result.failure(workDataOf("version" to version))
      }

      val completedFile =
        if (isZip) {
          val targetApkFile = File(downloadDir, "update-$safeVersion.apk")
          var extracted = false
          try {
            ZipInputStream(finalFile.inputStream()).use { zis ->
              var entry = zis.nextEntry
              while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                  FileOutputStream(targetApkFile).use { fos -> zis.copyTo(fos) }
                  extracted = true
                  break
                }
                entry = zis.nextEntry
              }
            }
          } catch (e: Exception) {
            finalFile.delete()
            DownloadNotificationManager.showDownloadFailed(
              version,
              e.message ?: "Failed to extract zip file"
            )
            return Result.failure(workDataOf("version" to version))
          } finally {
            if (finalFile.exists()) finalFile.delete()
          }
          if (!extracted) {
            DownloadNotificationManager.showDownloadFailed(version, "Could not find APK in zip")
            return Result.failure(workDataOf("version" to version))
          }
          targetApkFile
        } else {
          finalFile
        }

      val isValidApk =
        runCatching {
          ZipFile(completedFile).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
        }.getOrDefault(false)
      if (!isValidApk) {
        completedFile.delete()
        DownloadNotificationManager.showDownloadFailed(
          version,
          "The downloaded file is not a valid APK"
        )
        return Result.failure(workDataOf("version" to version))
      }

      if (version.startsWith("nightly-r")) {
        val runNumber = version.removePrefix("nightly-r").toIntOrNull()
        if (runNumber != null) {
          context
            .getSharedPreferences("update_settings", Context.MODE_PRIVATE)
            .edit()
            .putInt("last_installed_nightly_run", runNumber)
            .apply()
        }
      }

      DownloadNotificationManager.showDownloadComplete(version, completedFile.absolutePath)
      return Result.success(
        workDataOf(
          "file_path" to completedFile.absolutePath,
          "version" to version,
          "bytes_downloaded" to bytesReadTotal
        )
      )
    } catch (e: IOException) {
      // Keep the .part file: the next attempt resumes from it.
      if (runAttemptCount < MAX_ATTEMPTS - 1) {
        return Result.retry()
      }
      DownloadNotificationManager.showDownloadFailed(
        version,
        e.message ?: context.getString(R.string.download_failed)
      )
      return Result.failure(workDataOf("version" to version))
    } catch (e: Exception) {
      partFile.delete()
      DownloadNotificationManager.showDownloadFailed(
        version,
        e.message ?: context.getString(R.string.download_failed)
      )
      return Result.failure(workDataOf("version" to version))
    }
  }

  private data class Opened(val connection: HttpURLConnection?, val httpCode: Int)

  /**
   * Opens a GET request and follows redirects manually (up to 10 hops).
   *
   * GitHub release download URLs (github.com/releases/download/...) answer
   * with a 302 redirect to release-assets.githubusercontent.com, which
   * HttpURLConnection does not follow automatically (it only follows
   * redirects within the same host). Without this, every release-asset
   * download fails with HTTP 302. Every hop is validated: https only and an
   * allow-listed host, so a stray Location header cannot turn the
   * downloader into an open fetcher.
   *
   * When [rangeStart] is positive a Range header is sent on every hop so a
   * resumed download gets HTTP 206 from the CDN; a server that ignores the
   * header answers 200 and the caller restarts from byte zero.
   */
  private fun openGetFollowingRedirects(
    startUrl: URL,
    readTimeoutMs: Int,
    rangeStart: Long = 0L
  ): Opened {
    val allowedHosts =
      setOf(
        "github.com",
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
        "objects-origin.githubusercontent.com",
        "nightly.link"
      )
    var current = startUrl
    var lastCode = -1
    var hops = 0
    while (hops < 10) {
      hops++
      if (current.protocol != "https" || current.host !in allowedHosts) {
        return Opened(null, lastCode)
      }
      val conn = current.openConnection() as HttpURLConnection
      conn.requestMethod = "GET"
      conn.connectTimeout = 15000
      conn.readTimeout = readTimeoutMs
      if (rangeStart > 0) {
        conn.setRequestProperty("Range", "bytes=$rangeStart-")
      }
      conn.connect()
      val code = conn.responseCode
      lastCode = code
      if (code == HttpURLConnection.HTTP_OK ||
          code == HttpURLConnection.HTTP_PARTIAL_CONTENT) {
        return Opened(conn, code)
      }
      if (code in 300..399) {
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        if (location.isNullOrBlank()) return Opened(null, code)
        current =
          try {
            URL(current, location)
          } catch (_: Exception) {
            return Opened(null, code)
          }
        continue
      }
      conn.disconnect()
      return Opened(null, code)
    }
    return Opened(null, lastCode)
  }

  private fun isVerifiedFile(file: File, expectedSize: Long, expectedSha256: String?): Boolean {
    if (!file.isFile || file.length() == 0L) return false
    if (expectedSize > 0 && file.length() != expectedSize) return false
    val expectedHash = expectedSha256?.takeIf { isValidSha256(it) }
    if (expectedHash != null &&
        !sha256Hex(file).equals(expectedHash, ignoreCase = true)) {
      return false
    }
    return true
  }

  private fun moveFile(source: File, target: File): Boolean {
    if (target.exists()) target.delete()
    if (source.renameTo(target)) return true
    return runCatching {
      source.copyTo(target, overwrite = true)
      source.delete()
      true
    }.getOrDefault(false)
  }

  /**
   * Downloads every selected split artifact, verifies each file's size and
   * sha256 against the manifest, and succeeds with their paths.
   *
   * Each artifact downloads to `<target>.part` and resumes with Range on
   * retry. An already-verified target (or a verified .part) is reused, so a
   * retry only fetches what is missing. A size/hash mismatch deletes only
   * that artifact's files and fails immediately; a network failure keeps
   * verified targets and partials so WorkManager can retry.
   */
  private suspend fun downloadSplits(
    version: String,
    urls: Array<String>,
    names: Array<String>?,
    expectedSha256: Array<String>?,
    expectedSizes: LongArray?
  ): Result {
    val externalDownloadsDir =
      context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: return Result.failure(workDataOf("split_error" to "IO", "version" to version))
    val downloadDir = File(externalDownloadsDir, "echo_updates")
    if (!downloadDir.exists() && !downloadDir.mkdirs()) {
      return Result.failure(workDataOf("split_error" to "IO", "version" to version))
    }
    val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val totalPlanned =
      expectedSizes?.takeIf { it.size == urls.size }?.sum()?.takeIf { it > 0 } ?: 0L
    var cumulative = 0L

    try {
      val completed = mutableListOf<File>()
      for (i in urls.indices) {
        val rawName = names?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "split-$i.apk"
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(downloadDir, "update-$safeVersion-$safeName")
        val partFile = File(target.path + ".part")
        val expectedSize = expectedSizes?.getOrNull(i) ?: 0L
        val expectedHash = expectedSha256?.getOrNull(i)?.takeIf { isValidSha256(it) }

        // Reuse a fully verified target, or promote a verified .part.
        if (isVerifiedFile(target, expectedSize, expectedHash)) {
          completed += target
          cumulative += target.length()
          continue
        }
        if (isVerifiedFile(partFile, expectedSize, expectedHash) && moveFile(partFile, target)) {
          completed += target
          cumulative += target.length()
          continue
        }

        var existing = if (partFile.isFile) partFile.length() else 0L
        if (expectedSize > 0 && existing > expectedSize) {
          partFile.delete()
          existing = 0L
        }
        val opened =
          openGetFollowingRedirects(URL(urls[i]), readTimeoutMs = 30000, rangeStart = existing)
        val connection = opened.connection
        if (connection == null) {
          val code = opened.httpCode
          if (code == 416) {
            partFile.delete()
            return Result.retry()
          }
          if (code >= 500) return Result.retry()
          val reason = if (code > 0) "HTTP_$code" else "INVALID_URL"
          return Result.failure(workDataOf("split_error" to reason, "version" to version))
        }

        val append =
          existing > 0 && connection.responseCode == HttpURLConnection.HTTP_PARTIAL_CONTENT
        if (!append) existing = 0L
        val contentLength = connection.contentLengthLong
        val artifactTotal =
          when {
            expectedSize > 0 -> expectedSize
            append && contentLength > 0 -> existing + contentLength
            contentLength > 0 -> contentLength
            else -> 0L
          }
        var artifactBytes = existing
        var streamedBytes = 0L
        val buffer = ByteArray(64 * 1024)
        connection.inputStream.use { inputStream ->
          FileOutputStream(partFile, append).use { outputStream ->
            while (true) {
              val bytesRead = inputStream.read(buffer)
              if (bytesRead == -1) break
              if (isStopped) {
                outputStream.flush()
                // Keep .part + verified targets: a retry resumes this artifact.
                return Result.retry()
              }
              outputStream.write(buffer, 0, bytesRead)
              artifactBytes += bytesRead
              streamedBytes += bytesRead
              cumulative += bytesRead
              if (totalPlanned > 0) {
                val progress =
                  (cumulative.toFloat() / totalPlanned.toFloat()).coerceIn(0f, 1f)
                setProgress(
                  workDataOf(
                    "progress" to progress,
                    "bytes_downloaded" to cumulative,
                    "total_bytes" to totalPlanned
                  )
                )
              }
            }
            outputStream.flush()
          }
        }
        connection.disconnect()

        // If we resumed the wrong slice, drop the cumulative excess accounting
        // is intentionally not trusted; final verification below decides.
        if (!partFile.isFile || partFile.length() == 0L) {
          return Result.retry()
        }
        if (expectedSize > 0 && partFile.length() != expectedSize) {
          if (partFile.length() < expectedSize) {
            // Short read / truncated stream: resume on retry.
            cumulative -= streamedBytes
            return Result.retry()
          }
          partFile.delete()
          target.delete()
          DownloadNotificationManager.showDownloadFailed(
            version,
            context.getString(R.string.download_failed)
          )
          return Result.failure(
            workDataOf("split_error" to "SIZE_MISMATCH", "version" to version)
          )
        }
        if (artifactTotal > 0 && expectedSize <= 0L && partFile.length() < artifactTotal) {
          cumulative -= streamedBytes
          return Result.retry()
        }
        if (expectedHash != null &&
            !sha256Hex(partFile).equals(expectedHash, ignoreCase = true)) {
          partFile.delete()
          target.delete()
          DownloadNotificationManager.showDownloadFailed(
            version,
            "Integrity check failed for $rawName"
          )
          return Result.failure(
            workDataOf("split_error" to "HASH_MISMATCH", "version" to version)
          )
        }
        if (!moveFile(partFile, target)) {
          return Result.failure(workDataOf("split_error" to "IO", "version" to version))
        }
        completed += target
      }

      val allValid =
        completed.isNotEmpty() &&
          completed.all { candidate ->
            runCatching {
              ZipFile(candidate).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
            }.getOrDefault(false)
          }
      if (!allValid) {
        DownloadNotificationManager.showDownloadFailed(
          version,
          "The downloaded files are not valid APKs"
        )
        return Result.failure(workDataOf("split_error" to "INVALID_APK", "version" to version))
      }

      DownloadNotificationManager.showDownloadComplete(
        version,
        completed.firstOrNull()?.absolutePath.orEmpty()
      )
      return Result.success(
        workDataOf(
          "file_paths" to completed.map { it.absolutePath }.toTypedArray(),
          "version" to version,
          "bytes_downloaded" to cumulative
        )
      )
    } catch (e: IOException) {
      if (runAttemptCount < MAX_ATTEMPTS - 1) return Result.retry()
      DownloadNotificationManager.showDownloadFailed(
        version,
        e.message ?: context.getString(R.string.download_failed)
      )
      return Result.failure(workDataOf("split_error" to "IO", "version" to version))
    } catch (e: Exception) {
      DownloadNotificationManager.showDownloadFailed(
        version,
        e.message ?: context.getString(R.string.download_failed)
      )
      return Result.failure(workDataOf("split_error" to "ERROR", "version" to version))
    }
  }

  companion object {
    /** Hard cap on WorkManager attempts for one download request. */
    const val MAX_ATTEMPTS: Int = 5
  }
}

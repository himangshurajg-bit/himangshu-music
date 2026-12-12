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
import echo.music.iad1tya.echomusic.updater.sha256Hex
import echo.music.iad1tya.echomusic.updater.verifyDownloadedApks
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UpdateDownloadWorker(private val context: Context, workerParams: WorkerParameters) :
  CoroutineWorker(context, workerParams) {

  /**
   * Attempts per download before giving up. WorkManager retries with exponential
   * backoff and no built-in limit, so without a cap a permanently failing download
   * (a stalled network on a 100+ MB file, a proxy that keeps answering 5xx) would
   * retry forever, re-posting a failure notification each time.
   */
  private val maxAttempts = 3

  private fun failure(message: String, version: String): Result =
    Result.failure(workDataOf("error_message" to message, "version" to version))

  private fun splitFailure(message: String, version: String): Result =
    Result.failure(
      workDataOf("split_error" to message, "error_message" to message, "version" to version)
    )

  private fun retryOrFail(message: String, version: String): Result =
    if (runAttemptCount + 1 >= maxAttempts) failure(message, version) else Result.retry()

  override suspend fun doWork(): Result =
    withContext(Dispatchers.IO) {
      val apkUrl = inputData.getString("apk_url") ?: return@withContext Result.failure()
      val version = inputData.getString("version") ?: "unknown"
      val fileSize = inputData.getString("file_size") ?: ""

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
      } catch (e: Exception) {}

      val splitUrls = inputData.getStringArray("split_urls")
      if (splitUrls != null && splitUrls.isNotEmpty()) {
        return@withContext downloadSplits(
          version = version,
          urls = splitUrls,
          names = inputData.getStringArray("split_names"),
          expectedSha256 = inputData.getStringArray("split_sha256"),
          expectedSizes = inputData.getLongArray("split_sizes")
        )
      }

      var partialDownload: File? = null
      try {
        val url = URL(apkUrl)
        val opened = openGetFollowingRedirects(url, readTimeoutMs = 15000)
        val connection = opened.connection
        if (connection == null) {
          val code = opened.httpCode
          val reason =
            if (code > 0) context.getString(R.string.server_error, code)
            else "The update download URL was rejected."
          if (code > 0) DownloadNotificationManager.showDownloadFailed(version, reason)
          if (code >= 500) return@withContext retryOrFail(reason, version)
          return@withContext failure(reason, version)
        }

        val fileLength = connection.contentLengthLong
        val inputStream = connection.inputStream

        val downloadDir = requireDownloadDir()
        val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        clearStaleUpdateFiles(downloadDir, safeVersion)
        val isZip = apkUrl.contains("nightly.link", ignoreCase = true) || apkUrl.endsWith(".zip", ignoreCase = true)
        val downloadFile = if (isZip) File(downloadDir, "update-$safeVersion.zip")
          else File(downloadDir, "update-$safeVersion.apk")
        partialDownload = downloadFile
        val buffer = ByteArray(8192)
        var totalBytesRead = 0L
        var lastProgress = -1
        var lastNotificationTime = 0L
        connection.inputStream.use { inputStream ->
          FileOutputStream(downloadFile, false).use { outputStream ->
            while (true) {
              val bytesRead = inputStream.read(buffer)
              if (bytesRead == -1) break
              if (isStopped) {
                downloadFile.delete()
                partialDownload = null
                return@withContext Result.retry()
              }

              outputStream.write(buffer, 0, bytesRead)
              totalBytesRead += bytesRead
              if (fileLength > 0) {
                val progress = (totalBytesRead.toFloat() / fileLength.toFloat() * 100).toInt()
                val currentTime = System.currentTimeMillis()
                if (progress > lastProgress && currentTime - lastNotificationTime >= 1000) {
                  lastProgress = progress
                  lastNotificationTime = currentTime
                  val progressNotification =
                    DownloadNotificationManager.getDownloadProgressNotification(progress, version)
                  val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                  notificationManager.notify(DownloadNotificationManager.NOTIFICATION_ID, progressNotification)
                  setProgress(
                    workDataOf(
                      "progress" to progress.toFloat() / 100f,
                      "bytes_downloaded" to totalBytesRead,
                      "total_bytes" to fileLength,
                    )
                  )
                }
              }
            }
            outputStream.flush()
          }
        }
        connection.disconnect()
        if (downloadFile.length() == 0L || (fileLength > 0 && downloadFile.length() != fileLength)) {
          downloadFile.delete()
          throw IOException("Downloaded update is incomplete")
        }

        val finalFile =
          if (isZip) {
            val targetApkFile = File(downloadDir, "update-$safeVersion.apk")
            var extracted = false
            try {
              ZipInputStream(downloadFile.inputStream()).use { zis ->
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
              if (downloadFile.exists()) downloadFile.delete()
              val message = e.message ?: "Failed to extract zip file"
              DownloadNotificationManager.showDownloadFailed(version, message)
              return@withContext failure(message, version)
            } finally {
              if (downloadFile.exists()) {
                downloadFile.delete()
              }
            }
            if (!extracted) {
              val message = "The downloaded archive did not contain an APK."
              DownloadNotificationManager.showDownloadFailed(version, message)
              return@withContext failure(message, version)
            }
            targetApkFile
          } else {
            downloadFile
          }

        // The release manifest publishes the universal APK's sha256 and size, so a
        // truncated or swapped file is caught here instead of at the installer.
        val expectedSha = inputData.getString("apk_sha256")?.takeIf { it.isNotBlank() }
        if (expectedSha != null) {
          val actual = sha256Hex(finalFile)
          if (!actual.equals(expectedSha, ignoreCase = true)) {
            finalFile.delete()
            partialDownload = null
            val message = "The downloaded update failed its integrity check. Try again."
            DownloadNotificationManager.showDownloadFailed(version, message)
            return@withContext failure(message, version)
          }
        }
        val expectedBytes = inputData.getLong("apk_expected_bytes", 0L)
        if (!isZip && expectedBytes > 0L && finalFile.length() != expectedBytes) {
          finalFile.delete()
          partialDownload = null
          val message = "The downloaded update is the wrong size. Try again."
          DownloadNotificationManager.showDownloadFailed(version, message)
          return@withContext failure(message, version)
        }

        val isValidApk = runCatching {
          ZipFile(finalFile).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
        }.getOrDefault(false)
        if (!isValidApk) {
          finalFile.delete()
          partialDownload = null
          val message = "The downloaded file is not a valid APK."
          DownloadNotificationManager.showDownloadFailed(version, message)
          return@withContext failure(message, version)
        }

        // Refuse a file Android would refuse anyway, before the user taps Install:
        // wrong app, same or older build number, or a different signing key.
        val identityProblem = verifyDownloadedApks(context, listOf(finalFile))
        if (identityProblem != null) {
          finalFile.delete()
          partialDownload = null
          DownloadNotificationManager.showDownloadFailed(version, identityProblem)
          return@withContext failure(identityProblem, version)
        }

        if (version.startsWith("nightly-r")) {
          val runNumberString = version.removePrefix("nightly-r")
          val runNumber = runNumberString.toIntOrNull()
          if (runNumber != null) {
            val sharedPreferences =
              context.getSharedPreferences("update_settings", Context.MODE_PRIVATE)
            sharedPreferences.edit().putInt("last_installed_nightly_run", runNumber).apply()
          }
        }

        partialDownload = null
        DownloadNotificationManager.showDownloadComplete(version, finalFile.absolutePath)

        Result.success(workDataOf("file_path" to finalFile.absolutePath, "version" to version))
      } catch (e: IOException) {
        partialDownload?.delete()
        val message = e.message ?: context.getString(R.string.download_failed)
        DownloadNotificationManager.showDownloadFailed(version, message)
        retryOrFail(message, version)
      } catch (e: Exception) {
        partialDownload?.delete()
        val message = e.message ?: context.getString(R.string.download_failed)
        DownloadNotificationManager.showDownloadFailed(version, message)
        failure(message, version)
      }
    }

  private fun requireDownloadDir(): File {
    val externalDownloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
      ?: throw IOException("App storage is unavailable")
    val downloadDir = File(externalDownloadsDir, "echo_updates")
    if (!downloadDir.exists() && !downloadDir.mkdirs()) {
      throw IOException("App storage is unavailable")
    }
    return downloadDir
  }

  /**
   * Deletes update files left behind by earlier versions so a long-lived install
   * cannot accumulate several hundred megabytes of dead APKs.
   */
  private fun clearStaleUpdateFiles(downloadDir: File, safeVersion: String) {
    val keepPrefixes = listOf("update-$safeVersion.", "update-$safeVersion-")
    runCatching {
      downloadDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.startsWith("update-") &&
          keepPrefixes.none { file.name.startsWith(it) }
        ) {
          file.delete()
        }
      }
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
   */
  private fun openGetFollowingRedirects(startUrl: URL, readTimeoutMs: Int): Opened {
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
      conn.connect()
      val code = conn.responseCode
      lastCode = code
      if (code == HttpURLConnection.HTTP_OK) return Opened(conn, code)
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

  /**
   * Downloads every selected split artifact, verifies each file's size and
   * sha256 against the manifest, and succeeds with their paths. Any failure
   * deletes every downloaded file so the UI falls back to a fresh attempt
   * (and then to the legacy full-APK flow).
   */
  private suspend fun downloadSplits(
    version: String,
    urls: Array<String>,
    names: Array<String>?,
    expectedSha256: Array<String>?,
    expectedSizes: LongArray?
  ): Result {
    val downloaded = mutableListOf<File>()
    try {
      val downloadDir = requireDownloadDir()
      val safeVersion = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
      clearStaleUpdateFiles(downloadDir, safeVersion)
      val totalPlanned = expectedSizes?.takeIf { it.size == urls.size }?.sum() ?: 0L
      var bytesSoFar = 0L

      for (i in urls.indices) {
        val rawName = names?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "split-$i.apk"
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(downloadDir, "update-$safeVersion-$safeName")

        val url = URL(urls[i])
        val opened = openGetFollowingRedirects(url, readTimeoutMs = 30000)
        val connection = opened.connection
        if (connection == null) {
          val code = opened.httpCode
          downloaded.forEach { it.delete() }
          target.delete()
          val reason =
            if (code > 0) context.getString(R.string.server_error, code)
            else "The update download URL was rejected."
          if (code >= 500) {
            return if (runAttemptCount + 1 >= maxAttempts) splitFailure(reason, version)
            else Result.retry()
          }
          return splitFailure(reason, version)
        }
        val buffer = ByteArray(64 * 1024)
        connection.inputStream.use { inputStream ->
          FileOutputStream(target, false).use { outputStream ->
            while (true) {
              val bytesRead = inputStream.read(buffer)
              if (bytesRead == -1) break
              if (isStopped) {
                outputStream.close()
                connection.disconnect()
                downloaded.forEach { it.delete() }
                target.delete()
                return Result.retry()
              }
              outputStream.write(buffer, 0, bytesRead)
              bytesSoFar += bytesRead
              if (totalPlanned > 0) {
                val progress = (bytesSoFar.toFloat() / totalPlanned.toFloat()).coerceIn(0f, 1f)
                setProgress(
                  workDataOf(
                    "progress" to progress,
                    "bytes_downloaded" to bytesSoFar,
                    "total_bytes" to totalPlanned
                  )
                )
              }
            }
            outputStream.flush()
          }
        }
        connection.disconnect()

        val expectedSize = expectedSizes?.getOrNull(i) ?: 0L
        if (target.length() == 0L || (expectedSize > 0 && target.length() != expectedSize)) {
          downloaded.forEach { it.delete() }
          target.delete()
          val reason = "The downloaded update is the wrong size. Try again."
          return splitFailure(reason, version)
        }
        val expectedHash = expectedSha256?.getOrNull(i)?.takeIf { it.isNotBlank() }
        if (expectedHash != null) {
          val actual = sha256Hex(target)
          if (!actual.equals(expectedHash, ignoreCase = true)) {
            downloaded.forEach { it.delete() }
            target.delete()
            val reason = "The downloaded update failed its integrity check. Try again."
            DownloadNotificationManager.showDownloadFailed(version, reason)
            return splitFailure(reason, version)
          }
        }
        downloaded += target
      }

      val isAnyValidApk = downloaded.isNotEmpty() &&
        downloaded.all { candidate ->
          runCatching { ZipFile(candidate).use { zip -> zip.getEntry("AndroidManifest.xml") != null } }
            .getOrDefault(false)
        }
      if (!isAnyValidApk) {
        downloaded.forEach { it.delete() }
        val reason = "The downloaded files are not valid APKs."
        DownloadNotificationManager.showDownloadFailed(version, reason)
        return splitFailure(reason, version)
      }

      // Same pre-flight the installer runs, so a release that could never install
      // fails here with a reason instead of at the system prompt.
      val identityProblem = verifyDownloadedApks(context, downloaded)
      if (identityProblem != null) {
        downloaded.forEach { it.delete() }
        DownloadNotificationManager.showDownloadFailed(version, identityProblem)
        return splitFailure(identityProblem, version)
      }

      return Result.success(
        workDataOf(
          "file_paths" to downloaded.map { it.absolutePath }.toTypedArray(),
          "version" to version
        )
      )
    } catch (e: IOException) {
      downloaded.forEach { it.delete() }
      val message = e.message ?: context.getString(R.string.download_failed)
      DownloadNotificationManager.showDownloadFailed(version, message)
      return if (runAttemptCount + 1 >= maxAttempts) splitFailure(message, version)
      else Result.retry()
    } catch (e: Exception) {
      downloaded.forEach { it.delete() }
      val message = e.message ?: context.getString(R.string.download_failed)
      DownloadNotificationManager.showDownloadFailed(version, message)
      return splitFailure(message, version)
    }
  }
  }

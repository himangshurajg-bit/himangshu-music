package echo.music.iad1tya.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import dagger.hilt.android.AndroidEntryPoint
import echo.music.iad1tya.R
import echo.music.iad1tya.constants.shouldPromoteLiveDownloadStatusChip
import echo.music.iad1tya.echomusic.updater.downloadmanager.PremiumDownloadProgress
import javax.inject.Inject

@AndroidEntryPoint
class ExoDownloadService :
  DownloadService(NOTIFICATION_ID, 1000L, CHANNEL_ID, R.string.downloading, 0) {
  @Inject lateinit var downloadUtil: DownloadUtil

  // Anchors for the smoothed song-download speed shown in the premium bar's
  // live detail text. Guarded by the service's single-threaded callbacks.
  private var lastKnownBytes = -1L
  private var lastKnownTimeMs = 0L
  private var smoothedSpeedBps = 0.0

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == REMOVE_ALL_PENDING_DOWNLOADS) {
      downloadManager.currentDownloads.forEach { download ->
        downloadManager.removeDownload(download.request.id)
      }
    }
    return super.onStartCommand(intent, flags, startId)
  }

  override fun getDownloadManager() = downloadUtil.downloadManager

  override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

  override fun getForegroundNotification(
    downloads: MutableList<Download>,
    notMetRequirements: Int,
  ): Notification {
    val builder =
      Notification.Builder.recoverBuilder(
        this,
        downloadUtil.downloadNotificationHelper.buildProgressNotification(
          this,
          R.drawable.download,
          null,
          if (downloads.size == 1) DownloadUtil.decodeDownloadTitle(downloads[0].request.data)
          else resources.getQuantityString(R.plurals.n_song, downloads.size, downloads.size),
          downloads,
          notMetRequirements,
        ),
      )

    // Premium segmented bar on the expanded notification (API 36+): the same
    // RajTune gradient language as the app-update bar, applied through the
    // recovered builder. Title, ongoing flag and the Cancel action added below
    // are untouched; any failure falls back to the stock Media3 notification.
    // Real size/speed/ETA text is used only when every active download reports
    // a positive content length, so the numbers are never guessed.
    try {
      val allKnown = downloads.isNotEmpty() && downloads.all { it.contentLength > 0 }
      val totalBytes =
        if (allKnown) downloads.sumOf { it.contentLength } else -1L
      val downloadedBytes =
        if (allKnown) downloads.sumOf { it.bytesDownloaded.coerceAtLeast(0L) } else -1L
      val knownPercents = downloads.map { it.percentDownloaded }.filter { it >= 0 }
      val premiumPercent: Int? =
        when {
          allKnown -> PremiumDownloadProgress.weightedPercent(downloadedBytes, totalBytes)
          knownPercents.isNotEmpty() ->
            knownPercents.average().toInt().coerceIn(0, 100)
          else -> null
        }
      var premiumDetail: String? = null
      if (allKnown && totalBytes > 0) {
        val now = System.currentTimeMillis()
        if (lastKnownBytes < 0 || downloadedBytes < lastKnownBytes) {
          smoothedSpeedBps = 0.0
          lastKnownBytes = downloadedBytes
          lastKnownTimeMs = now
        }
        val speed =
          PremiumDownloadProgress.estimateSpeed(
            lastKnownBytes,
            lastKnownTimeMs,
            downloadedBytes,
            now,
            smoothedSpeedBps,
          )
        smoothedSpeedBps = speed
        lastKnownBytes = downloadedBytes
        lastKnownTimeMs = now
        premiumDetail =
          PremiumDownloadProgress.buildDetail(downloadedBytes, totalBytes, speed)
      } else {
        smoothedSpeedBps = 0.0
        lastKnownBytes = -1L
        lastKnownTimeMs = 0L
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        builder.setStyle(
          PremiumDownloadProgress.buildProgressStyle(
            this,
            premiumPercent,
            R.drawable.download,
          ),
        )
      }
      premiumDetail?.let { builder.setContentText(it) }
    } catch (e: Exception) {
      // Promotion/progress cosmetics are best-effort: never break a download.
    }

    // Android 16 Live Updates: Media3 owns the progress notification, so promotion
    // is requested through the recovered builder's extras (the safe fallback where
    // no accessible builder is handed to us). Below API 36, and when the user turns
    // "Show live download status on the Android 16 status chip" off, nothing is
    // added and the legacy Media3 notification stands as it always has.
    if (
      shouldPromoteLiveDownloadStatusChip(
        downloadUtil.liveDownloadStatusChipEnabled,
        Build.VERSION.SDK_INT,
      )
    ) {
      try {
        builder.getExtras().putBoolean("android.requestPromotedOngoing", true)
        val percents = downloads.map { it.percentDownloaded }.filter { it >= 0 }
        if (percents.isNotEmpty()) {
          val percent = percents.average().toInt().coerceIn(0, 100)
          builder.getExtras().putCharSequence("android.shortCriticalText", "$percent%")
        }
      } catch (e: Exception) {
        // Promotion is best-effort: a rejected extra must never break a download.
      }
    }

    return builder
      .addAction(
        Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.close),
            getString(android.R.string.cancel),
            PendingIntent.getService(
              this,
              0,
              Intent(this, ExoDownloadService::class.java).setAction(REMOVE_ALL_PENDING_DOWNLOADS),
              PendingIntent.FLAG_IMMUTABLE,
            ),
          )
          .build(),
      )
      .build()
  }

  class TerminalStateNotificationHelper(
    private val context: Context,
    private val notificationHelper: DownloadNotificationHelper,
    private var nextNotificationId: Int,
  ) : DownloadManager.Listener {
    override fun onDownloadChanged(
      downloadManager: DownloadManager,
      download: Download,
      finalException: Exception?,
    ) {
      if (download.state == Download.STATE_FAILED) {
        val notification =
          notificationHelper.buildDownloadFailedNotification(
            context,
            R.drawable.error,
            null,
            DownloadUtil.decodeDownloadTitle(download.request.data)
          )
        NotificationUtil.setNotification(context, nextNotificationId++, notification)
      }
    }
  }

  companion object {
    const val CHANNEL_ID = "download"
    const val NOTIFICATION_ID = 1
    const val JOB_ID = 1
    const val REMOVE_ALL_PENDING_DOWNLOADS = "REMOVE_ALL_PENDING_DOWNLOADS"
  }
}

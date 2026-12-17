package echo.music.iad1tya.echomusic.updater.downloadmanager

import android.app.Notification
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Shared premium styling for every download progress bar RajTune renders itself:
 * the Android 16 [Notification.ProgressStyle] segmented bar on the app-update and
 * song-download notifications, plus the pure size/speed/ETA formatting behind the
 * richer live text.
 *
 * The palette is anchored on RajTune's brand colour (`DefaultThemeColor`
 * 0xFFED5564 in Theme.kt) and gradients coral-red -> magenta -> violet ->
 * electric indigo, replacing the old sample segments (#4285F4 / #8E24AA). The
 * system still renders the status chip itself (small icon + short critical
 * text) and owns the expanded notification's motion; the app supplies the
 * segments, milestone points, tracker icon, colours and progress values.
 */
object PremiumDownloadProgress {

  /** RajTune brand colour, matching `DefaultThemeColor` in Theme.kt. */
  val BRAND_COLOR: Int = 0xFFED5564.toInt()

  private val GRADIENT_STOPS =
    listOf(
      0xFFED5564.toInt(),
      0xFFF06292.toInt(),
      0xFFBA68C8.toInt(),
      0xFF7C4DFF.toInt(),
    )

  /** Segment lengths in ProgressStyle units; must always sum to [TOTAL_UNITS]. */
  val SEGMENT_LENGTHS: IntArray = intArrayOf(14, 13, 13, 12, 12, 12, 12, 12)

  const val TOTAL_UNITS: Int = 100

  /** Milestone points at the quartiles of the bar. */
  val MILESTONE_POSITIONS: IntArray = intArrayOf(25, 50, 75)

  val MILESTONE_COLOR: Int = 0xFFFFFFFF.toInt()

  fun clampPercent(percent: Int): Int = percent.coerceIn(0, TOTAL_UNITS)

  /** One gradient colour per segment, sampled at each segment's centre. */
  fun segmentColors(): List<Int> {
    val colors = mutableListOf<Int>()
    var consumed = 0
    for (length in SEGMENT_LENGTHS) {
      val centre = (consumed + length / 2f) / TOTAL_UNITS
      colors.add(gradientColorAt(centre))
      consumed += length
    }
    return colors
  }

  fun lerpColor(start: Int, end: Int, fraction: Float): Int {
    val t = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
      val from = (start shr shift) and 0xFF
      val to = (end shr shift) and 0xFF
      return (from + (to - from) * t).roundToInt().coerceIn(0, 255)
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
  }

  private fun gradientColorAt(position: Float): Int {
    val stops = GRADIENT_STOPS
    if (stops.size == 1) return stops.first()
    val scaled = position.coerceIn(0f, 1f) * (stops.size - 1)
    val index = scaled.toInt().coerceIn(0, stops.size - 2)
    return lerpColor(stops[index], stops[index + 1], scaled - index)
  }

  fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kib = 1024.0
    val mib = kib * 1024
    val gib = mib * 1024
    return when {
      bytes < 1024L -> "$bytes B"
      bytes < mib.toLong() -> String.format(Locale.US, "%.1f KiB", bytes / kib)
      bytes < gib.toLong() -> String.format(Locale.US, "%.1f MiB", bytes / mib)
      else -> String.format(Locale.US, "%.1f GiB", bytes / gib)
    }
  }

  fun formatSpeed(bytesPerSecond: Double): String? {
    if (!bytesPerSecond.isFinite() || bytesPerSecond <= 0) return null
    return formatSize(bytesPerSecond.toLong().coerceAtLeast(1)) + "/s"
  }

  fun formatEta(totalBytes: Long, downloadedBytes: Long, bytesPerSecond: Double): String? {
    if (totalBytes <= 0 || downloadedBytes < 0 || downloadedBytes >= totalBytes) return null
    if (!bytesPerSecond.isFinite() || bytesPerSecond <= 0) return null
    val seconds = ((totalBytes - downloadedBytes).toDouble() / bytesPerSecond).roundToLong()
    return if (seconds < 60) {
      "${seconds}s"
    } else if (seconds < 3600) {
      val minutes = seconds / 60
      val rest = seconds % 60
      if (rest == 0L) "${minutes}m" else "${minutes}m ${rest}s"
    } else {
      val hours = seconds / 3600
      val minutes = (seconds % 3600) / 60
      if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
    }
  }

  /**
   * One-line live detail from real counters only, e.g.
   * "42.0 MiB / 100.0 MiB \u2022 1.2 MiB/s \u2022 30s left". Unknown parts are
   * omitted; returns null when nothing is reliably known.
   */
  fun buildDetail(downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Double): String? {
    val parts = mutableListOf<String>()
    if (totalBytes > 0 && downloadedBytes >= 0) {
      val shown = downloadedBytes.coerceAtMost(totalBytes)
      parts.add(formatSize(shown) + " / " + formatSize(totalBytes))
    }
    formatSpeed(bytesPerSecond)?.let { parts.add(it) }
    formatEta(totalBytes, downloadedBytes, bytesPerSecond)?.let { parts.add("$it left") }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" \u2022 ")
  }

  /**
   * Exponentially smoothed speed from two counter anchors. Non-positive time
   * deltas and counter resets keep the previous estimate; a stalled counter
   * decays it instead of reporting a stale speed forever.
   */
  fun estimateSpeed(
    previousBytes: Long,
    previousTimeMs: Long,
    currentBytes: Long,
    currentTimeMs: Long,
    previousSpeedBps: Double,
  ): Double {
    val safePrevious =
      if (previousSpeedBps.isFinite()) previousSpeedBps.coerceAtLeast(0.0) else 0.0
    val dtMs = currentTimeMs - previousTimeMs
    val delta = currentBytes - previousBytes
    if (dtMs <= 0 || delta < 0) return safePrevious
    if (delta == 0L) return safePrevious * 0.5
    val instant = delta.toDouble() * 1000.0 / dtMs.toDouble()
    if (safePrevious <= 0.0) return instant
    return safePrevious * 0.6 + instant * 0.4
  }

  fun weightedPercent(downloadedBytes: Long, totalBytes: Long): Int? {
    if (totalBytes <= 0 || downloadedBytes < 0) return null
    return clampPercent((downloadedBytes.toDouble() / totalBytes.toDouble() * 100).roundToInt())
  }

  /**
   * Builds the premium segmented bar. A null [percent] renders the glowing
   * indeterminate bar (exactly one segment colour, per the platform contract);
   * otherwise the finished portion is fully coloured, milestone points sit at
   * the quartiles and the tracker icon rides the progress head.
   */
  @RequiresApi(Build.VERSION_CODES.BAKLAVA)
  fun buildProgressStyle(
    context: Context,
    percent: Int?,
    trackerIconRes: Int,
  ): Notification.ProgressStyle {
    val style = Notification.ProgressStyle()
    if (percent == null) {
      style.addProgressSegment(
        Notification.ProgressStyle.Segment(TOTAL_UNITS).setColor(BRAND_COLOR),
      )
      style.setProgressIndeterminate(true)
      return style
    }
    val colors = segmentColors()
    SEGMENT_LENGTHS.forEachIndexed { index, length ->
      val color = colors.getOrElse(index) { BRAND_COLOR }
      style.addProgressSegment(Notification.ProgressStyle.Segment(length).setColor(color))
    }
    for (position in MILESTONE_POSITIONS) {
      if (position in 1 until TOTAL_UNITS) {
        style.addProgressPoint(
          Notification.ProgressStyle.Point(position).setColor(MILESTONE_COLOR),
        )
      }
    }
    style.setStyledByProgress(true)
    style.setProgress(clampPercent(percent))
    if (trackerIconRes != 0) {
      try {
        // Tracker rides the progress head; start/end icons cap the bar. Each
        // gets its own Icon instance (the platform expects distinct draws).
        style.setProgressTrackerIcon(Icon.createWithResource(context, trackerIconRes))
        style.setProgressStartIcon(Icon.createWithResource(context, trackerIconRes))
        style.setProgressEndIcon(Icon.createWithResource(context, trackerIconRes))
      } catch (e: Exception) {
        // The icons are decoration: a rejected icon must never break a download.
      }
    }
    return style
  }
}

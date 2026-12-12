package echo.music.iad1tya.echomusic.updater

import android.content.Context
import android.os.Environment
import java.io.File

fun getDownloadedApksDir(context: Context): File {
  return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "echo_updates")
}

fun getDownloadedApkCount(context: Context): Int {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return 0
  return dir
    .listFiles { file -> file.isFile && file.name.endsWith(".apk", ignoreCase = true) }
    ?.size ?: 0
}

fun clearDownloadedApks(context: Context): Boolean {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return true
  var allDeleted = true
  dir
    .listFiles { file ->
      file.isFile &&
        (file.name.endsWith(".apk", ignoreCase = true) ||
          file.name.endsWith(".part", ignoreCase = true))
    }
    ?.forEach { file ->
      if (!file.delete()) {
        allDeleted = false
      }
    }
  return allDeleted
}

fun autoClearOldApks(context: Context) {
  val dir = getDownloadedApksDir(context)
  if (!dir.exists() || !dir.isDirectory) return
  val now = System.currentTimeMillis()
  val oneDayAgo = now - (24 * 60 * 60 * 1000)
  val sevenDaysAgo = now - (7 * 24 * 60 * 60 * 1000)
  dir
    .listFiles { file ->
      file.isFile &&
        ((file.name.endsWith(".apk", ignoreCase = true) && file.lastModified() < oneDayAgo) ||
          (file.name.endsWith(".part", ignoreCase = true) && file.lastModified() < sevenDaysAgo))
    }
    ?.forEach { it.delete() }
}

package echo.music.iad1tya.echomusic.updater

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import echo.music.iad1tya.echomusic.UpdateNotificationHelper
import kotlinx.coroutines.CancellationException

/**
 * Periodic background OTA check, scheduled by [scheduleOtaChecks] (every 12 hours,
 * network required). It runs the same policy-gated [checkForUpdate] as the startup
 * check with `manualCheck = false`, so throttle/skip/snooze/rollout all apply, and
 * posts at most one notification per offer (deduped inside
 * [UpdateNotificationHelper]).
 */
class OtaCheckWorker(appContext: Context, workerParams: WorkerParameters) :
  CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val context = applicationContext
    var resultPosted = false
    try {
      checkForUpdate(
        context = context,
        manualCheck = false,
        onSuccess = { tag, isAvailable, _, _, _, _, _, _, _, _, _, versionCode, _ ->
          saveUpdateAvailableState(context, isAvailable)
          if (isAvailable && getUpdateNotificationsSetting(context)) {
            UpdateNotificationHelper.showUpdateNotification(context, tag, versionCode)
          }
          resultPosted = true
        },
        onError = { message -> Log.w("OtaCheckWorker", "Periodic check failed: $message") },
      )
      return Result.success()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w("OtaCheckWorker", "Periodic check threw: ${e.message}", e)
      return if (resultPosted) Result.success() else Result.retry()
    }
  }
}

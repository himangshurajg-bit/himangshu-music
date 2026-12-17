package echo.music.iad1tya.playback

import androidx.media3.common.PlaybackException
import java.io.FileNotFoundException
import java.io.IOException

/**
 * The error a local file fails with when it cannot be opened. A deleted file, a lost media
 * permission (revoked READ_MEDIA_AUDIO after an update, say) and any other IO failure each
 * get their own code instead of escaping the resolver as a raw exception the player's
 * network/cache recovery machinery then mishandles.
 */
internal fun localFilePlaybackException(cause: Throwable): PlaybackException =
  when (cause) {
    is FileNotFoundException ->
      PlaybackException(
        "Local file deleted",
        cause,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
      )
    is SecurityException ->
      PlaybackException(
        "Local file permission denied",
        cause,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
      )
    is IOException ->
      PlaybackException(
        "Local file could not be opened",
        cause,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
      )
    else ->
      PlaybackException(
        "Local file could not be opened",
        cause,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
      )
  }

/** What recovery a failed local file gets: never the addon/YouTube/cache-clear machinery. */
internal enum class LocalPlaybackErrorAction {
  AUDIO_RENDERER_RECOVERY,
  SKIP_NEXT,
  STOP,
}

internal fun localPlaybackErrorAction(
  isAudioRendererError: Boolean,
  autoSkipNextOnError: Boolean,
): LocalPlaybackErrorAction =
  when {
    isAudioRendererError -> LocalPlaybackErrorAction.AUDIO_RENDERER_RECOVERY
    autoSkipNextOnError -> LocalPlaybackErrorAction.SKIP_NEXT
    else -> LocalPlaybackErrorAction.STOP
  }

package echo.music.iad1tya.playback

import androidx.media3.common.PlaybackException
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class LocalPlaybackErrorsTest {

  @Test
  fun deletedLocalFileKeepsFileNotFoundCode() {
    val error = localFilePlaybackException(FileNotFoundException("gone"))
    assertEquals(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, error.errorCode)
  }

  @Test
  fun lostMediaPermissionBecomesNoPermissionNotRawSecurityException() {
    val error = localFilePlaybackException(SecurityException("no access"))
    assertEquals(PlaybackException.ERROR_CODE_IO_NO_PERMISSION, error.errorCode)
  }

  @Test
  fun otherIoFailuresBecomeIoUnspecified() {
    val error = localFilePlaybackException(IOException("disk gone"))
    assertEquals(PlaybackException.ERROR_CODE_IO_UNSPECIFIED, error.errorCode)
  }

  @Test
  fun localErrorsNeverRouteToStreamRecovery() {
    assertEquals(
      LocalPlaybackErrorAction.AUDIO_RENDERER_RECOVERY,
      localPlaybackErrorAction(isAudioRendererError = true, autoSkipNextOnError = false),
    )
    assertEquals(
      LocalPlaybackErrorAction.SKIP_NEXT,
      localPlaybackErrorAction(isAudioRendererError = false, autoSkipNextOnError = true),
    )
    assertEquals(
      LocalPlaybackErrorAction.STOP,
      localPlaybackErrorAction(isAudioRendererError = false, autoSkipNextOnError = false),
    )
  }
}

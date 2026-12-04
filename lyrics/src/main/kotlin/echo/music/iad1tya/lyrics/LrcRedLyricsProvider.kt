package echo.music.iad1tya.lyrics

import android.content.Context
import com.music.lrcred.LrcRed
import echo.music.iad1tya.constants.EnableLrcRedLyricsKey
import echo.music.iad1tya.constants.ArchiveTuneLyricsEnabledKey
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.get
import java.io.IOException

object LrcRedLyricsProvider : LyricsProvider {
  override val name = "lrc.red"

  override fun isEnabled(context: Context): Boolean =
    LyricsProviderRegistry.isEffectivelyEnabled(
      name,
      masterEnabled = context.dataStore[ArchiveTuneLyricsEnabledKey] ?: true,
      providerEnabled = context.dataStore[EnableLrcRedLyricsKey] ?: true,
    )

  override suspend fun getLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
  ): Result<String> =
    LrcRed.getLyrics(title = title, artist = artist, durationSeconds = duration)
      .mapCatching { lyrics ->
        if (!LyricsUtils.isTtml(lyrics)) throw IOException("Invalid TTML response from lrc.red")
        lyrics
      }

  override suspend fun getAllLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
    callback: (String) -> Unit,
  ) {
    LrcRed.getAllLyrics(title = title, artist = artist, durationSeconds = duration) { lyrics ->
      if (LyricsUtils.isTtml(lyrics)) callback(lyrics)
    }
  }
}

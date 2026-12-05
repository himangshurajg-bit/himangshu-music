package echo.music.iad1tya.lyrics

import android.content.Context
import com.music.binimum.BinimumLyrics
import echo.music.iad1tya.constants.EnableBinimumLyricsKey
import echo.music.iad1tya.constants.ArchiveTuneLyricsEnabledKey
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.get
import java.io.IOException

object BinimumLyricsProvider : LyricsProvider {
  override val name = "Binimum Lyrics"

  override fun isEnabled(context: Context): Boolean =
    LyricsProviderRegistry.isEffectivelyEnabled(
      name,
      masterEnabled = context.dataStore[ArchiveTuneLyricsEnabledKey] ?: true,
      providerEnabled = context.dataStore[EnableBinimumLyricsKey] ?: true,
    )

  override suspend fun getLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
  ): Result<String> =
    BinimumLyrics.getLyrics(title = title, artist = artist, album = album, durationSeconds = duration)
      .mapCatching { lyrics ->
        if (!LyricsUtils.isTtml(lyrics)) throw IOException("Invalid TTML response from Binimum Lyrics")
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
    BinimumLyrics.getAllLyrics(title = title, artist = artist, album = album, durationSeconds = duration) { lyrics ->
      if (LyricsUtils.isTtml(lyrics)) callback(lyrics)
    }
  }
}

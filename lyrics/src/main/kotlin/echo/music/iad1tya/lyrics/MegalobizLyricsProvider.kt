package echo.music.iad1tya.lyrics

import android.content.Context
import com.music.megalobiz.MegalobizLyrics
import echo.music.iad1tya.constants.EnableMegalobizLyricsKey
import echo.music.iad1tya.constants.ArchiveTuneLyricsEnabledKey
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.get

object MegalobizLyricsProvider : LyricsProvider {
  override val name = "Megalobiz"

  override fun isEnabled(context: Context): Boolean =
    LyricsProviderRegistry.isEffectivelyEnabled(
      name,
      masterEnabled = context.dataStore[ArchiveTuneLyricsEnabledKey] ?: true,
      providerEnabled = context.dataStore[EnableMegalobizLyricsKey] ?: true,
    )

  override suspend fun getLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
  ): Result<String> =
    MegalobizLyrics.getLyrics(title = title, artist = artist)
      .mapCatching { lyrics ->
        if (!LyricsUtils.isLineSyncedLrc(lyrics)) throw NoSuchElementException("Lyrics not found on Megalobiz")
        lyrics
      }
}

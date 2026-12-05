package echo.music.iad1tya.lyrics

import android.content.Context
import echo.music.iad1tya.betterlyrics.BetterLyrics
import echo.music.iad1tya.constants.EnableBetterLyricsPortatoKey
import echo.music.iad1tya.constants.ArchiveTuneLyricsEnabledKey
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.get

object BetterLyricsPortatoProvider : LyricsProvider {
  override val name = "BetterLyrics Portato"

  override fun isEnabled(context: Context): Boolean =
    LyricsProviderRegistry.isEffectivelyEnabled(
      name,
      masterEnabled = context.dataStore[ArchiveTuneLyricsEnabledKey] ?: true,
      providerEnabled = context.dataStore[EnableBetterLyricsPortatoKey] ?: true,
    )

  override suspend fun getLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
  ): Result<String> =
    BetterLyrics.getPortatoLyrics(
      title = title,
      artist = artist,
      duration = duration,
      album = album,
    )

  override suspend fun getAllLyrics(
    id: String,
    title: String,
    artist: String,
    duration: Int,
    album: String?,
    callback: (String) -> Unit,
  ) {
    BetterLyrics.getAllPortatoLyrics(
      title = title,
      artist = artist,
      duration = duration,
      album = album,
      callback = callback,
    )
  }
}

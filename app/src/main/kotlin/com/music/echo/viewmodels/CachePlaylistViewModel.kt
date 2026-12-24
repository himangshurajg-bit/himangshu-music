package echo.music.iad1tya.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import echo.music.iad1tya.constants.HideExplicitKey
import echo.music.iad1tya.constants.HideVideoSongsKey
import echo.music.iad1tya.db.MusicDatabase
import echo.music.iad1tya.db.entities.Song
import echo.music.iad1tya.di.DownloadCache
import echo.music.iad1tya.di.PlayerCache
import echo.music.iad1tya.extensions.filterExplicit
import echo.music.iad1tya.extensions.filterVideoSongs
import echo.music.iad1tya.playback.DownloadUtil
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.get
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class CachePlaylistViewModel
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val database: MusicDatabase,
  @PlayerCache private val playerCache: SimpleCache,
  @DownloadCache private val downloadCache: SimpleCache,
) : ViewModel() {

  private val _cachedSongs = MutableStateFlow<List<Song>>(emptyList())
  val cachedSongs: StateFlow<List<Song>> = _cachedSongs

  init {
    viewModelScope.launch {
      while (true) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val cachedIds = playerCache.keys.toSet()

        // Chunked: Room/SQLite bind limits are lower than a large player cache can hold.
        val songs =
          cachedIds.chunked(500).flatMap { database.getSongsByIds(it) }

        // Pure cache = fully in the player cache but not fully in the download cache. The
        // previous any-downloadCache-key subtraction also hid songs whose promotion was
        // failed/partial: they vanished here without entering Downloaded. Completeness is
        // judged against a known length: the saved format length, falling back to the
        // player-cache metadata length recorded during playback.
        val completeSongs = songs.filter { song ->
          val metadataLength =
            playerCache
              .getContentMetadata(song.song.id)
              .get(ContentMetadata.KEY_CONTENT_LENGTH, C.LENGTH_UNSET.toLong())
          val contentLength =
            DownloadUtil.knownContentLength(song.format?.contentLength, metadataLength)
          contentLength != null &&
            playerCache.isCached(song.song.id, 0, contentLength) &&
            !downloadCache.isCached(song.song.id, 0, contentLength)
        }

        if (completeSongs.isNotEmpty()) {
          database.query {
            completeSongs.forEach {
              if (it.song.dateDownload == null) {
                update(it.song.copy(dateDownload = LocalDateTime.now()))
              }
            }
          }
        }

        _cachedSongs.value =
          completeSongs
            .filter { it.song.dateDownload != null }
            .sortedByDescending { it.song.dateDownload }
            .filterExplicit(hideExplicit)
            .filterVideoSongs(hideVideoSongs)

        delay(1000)
      }
    }
  }

  fun removeSongFromCache(songId: String) {
    playerCache.removeResource(songId)
  }
}

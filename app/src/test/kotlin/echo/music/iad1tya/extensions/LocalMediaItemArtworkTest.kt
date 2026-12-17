package echo.music.iad1tya.extensions

import echo.music.iad1tya.db.entities.Song
import echo.music.iad1tya.db.entities.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class LocalMediaItemArtworkTest {

  private val localId = "content://media/external/audio/media/42"

  private fun localSong(thumbnailUrl: String?) =
    Song(
      song =
        SongEntity(
          id = localId,
          title = "Local",
          thumbnailUrl = thumbnailUrl,
          isLocal = true,
        ),
      artists = emptyList(),
    )

  @Test
  fun audioUriStoredAsThumbnailIsNotUsedAsArtwork() {
    assertNull(artworkUriOrNull(localId, localId))
    assertNull(artworkUriOrNull(localId, "content://media/external/audio/media/7"))

    val item = localSong(localId).toMediaItem()
    assertNull(item.mediaMetadata.artworkUri)
    // The file itself is still seeded for playback.
    assertEquals(localId, item.localConfiguration?.uri.toString())
    assertEquals(localId, item.localConfiguration?.customCacheKey)
  }

  @Test
  fun albumArtUriStaysAsArtwork() {
    val albumArt = "content://media/external/audio/albumart/9"
    assertEquals(albumArt, artworkUriOrNull(localId, albumArt))

    val item = localSong(albumArt).toMediaItem()
    assertEquals(albumArt, item.mediaMetadata.artworkUri.toString())
  }

  @Test
  fun remoteThumbnailsAreUntouched() {
    val remote = "https://example.com/cover.jpg"
    assertEquals(remote, artworkUriOrNull("dQw4w9WgXcQ", remote))
    assertNull(artworkUriOrNull(localId, null))
  }
}

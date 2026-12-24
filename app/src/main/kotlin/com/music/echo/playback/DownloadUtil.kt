package echo.music.iad1tya.playback

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.scheduler.Requirements
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.music.innertube.YouTube
import com.music.innertube.models.IpVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import echo.music.iad1tya.constants.AudioQuality
import echo.music.iad1tya.constants.CacheSongsOfflineKey
import echo.music.iad1tya.constants.DownloadOnWifiOnlyKey
import echo.music.iad1tya.constants.DownloadQuality
import echo.music.iad1tya.constants.DownloadQualityKey
import echo.music.iad1tya.constants.DownloadWithMetadataKey
import echo.music.iad1tya.constants.IpVersionKey
import echo.music.iad1tya.constants.LiveDownloadStatusChipKey
import echo.music.iad1tya.db.MusicDatabase
import echo.music.iad1tya.db.entities.FormatEntity
import echo.music.iad1tya.db.entities.LyricsEntity
import echo.music.iad1tya.db.entities.SongEntity
import echo.music.iad1tya.di.DownloadCache
import echo.music.iad1tya.di.PlayerCache
import echo.music.iad1tya.lyrics.LyricsProviderRegistry
import echo.music.iad1tya.lyrics.LyricsUtils
import echo.music.iad1tya.ui.utils.resize
import echo.music.iad1tya.utils.YTPlayerUtils
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.enumPreference
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.OkHttpClient

@Singleton
class DownloadUtil
@Inject
constructor(
  @ApplicationContext private val context: Context,
  val database: MusicDatabase,
  val databaseProvider: DatabaseProvider,
  @DownloadCache val downloadCache: SimpleCache,
  @PlayerCache val playerCache: SimpleCache,
) {
  private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
  private val downloadQuality by
    enumPreference(
      context,
      DownloadQualityKey,
      DownloadQuality.YOUTUBE,
    )
  private val ipVersion by enumPreference(context, IpVersionKey, IpVersion.AUTO)
  private val songUrlCache = ConcurrentHashMap<String, ResolvedStream>()
  private val cachePromotionQueuedIds = ConcurrentHashMap.newKeySet<String>()
  private val cachePromotionRetryAfterMs = ConcurrentHashMap<String, Long>()

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

  /** Live-notification chip preference, kept current by the collector in [init]. */
  @Volatile var liveDownloadStatusChipEnabled: Boolean = true
    private set

  private val resolvingDataSourceFactory: androidx.media3.datasource.DataSource.Factory =
    ResolvingDataSource.Factory(
      // Read already-streamed bytes from playerCache instead of re-downloading them:
      // a song played before being downloaded would otherwise be fetched twice.
      CacheDataSource.Factory()
        .setCache(playerCache)
        .setUpstreamDataSourceFactory(
          // Same ranged fetch as playback: googlevideo only reliably serves ~1 MB per range
          // (512 KB for some clients, see PlayerClient.rangeBytesFor), and larger ranges get
          // refused. It also reports refusals to InnerTubeX so the next resolve picks a
          // different client.
          com.music.echo.playback.ChunkedDataSource.Factory(
            OkHttpDataSource.Factory(
              OkHttpClient.Builder()
                .dns(
                  object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                      val addresses = Dns.SYSTEM.lookup(hostname)
                      return when (this@DownloadUtil.ipVersion) {
                        IpVersion.IPV4 ->
                          addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                        IpVersion.IPV6 ->
                          addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                        IpVersion.AUTO -> addresses
                      }
                    }
                  },
                )
                .proxy(YouTube.proxy)
                .proxyAuthenticator { _, response ->
                  YouTube.proxyAuth?.let { auth ->
                    response.request.newBuilder().header("Proxy-Authorization", auth).build()
                  } ?: response.request
                }
                .build(),
            ),
            1024L * 1024L,
          ),
        )
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR),
    ) { dataSpec ->
      // If this is a Canvas request (e.g., Apple Music or Tidal), bypass YouTube resolution!
      if (
        dataSpec.uri.toString().contains("apple.com") ||
          dataSpec.uri.toString().contains("music.apple") ||
          dataSpec.uri.toString().contains(".m3u8") ||
          dataSpec.uri.toString().contains(".mp4") ||
          dataSpec.key?.endsWith("_canvas") == true
      ) {
        return@Factory dataSpec
      }

      val mediaId = dataSpec.key ?: error("No media id")

      // A complete cached track can be copied by DownloadManager directly from playerCache.
      // Do not resolve a fresh YouTube URL first: this path must also work offline.
      val cachedLength =
        playerCache
          .getContentMetadata(mediaId)
          .get(ContentMetadata.KEY_CONTENT_LENGTH, C.LENGTH_UNSET.toLong())
      // The player-cache metadata length belongs to the bytes actually cached; the DB format
      // length is the fallback for entries cached before that metadata was recorded (or by a
      // source that never recorded it). Either proves completeness only together with isCached.
      val dbCachedLength =
        if (cachedLength > 0) {
          null
        } else {
          runBlocking(Dispatchers.IO) { database.format(mediaId).firstOrNull()?.contentLength }
        }
      val knownCachedLength = knownContentLength(cachedLength, dbCachedLength)
      if (
        knownCachedLength != null &&
          canReadFullyCachedPlayerData(
            knownCachedLength,
            playerCache.isCached(mediaId, 0, knownCachedLength),
          )
      ) {
        return@Factory dataSpec
      }

      songUrlCache["${mediaId}_${downloadQuality.name}"]
        ?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
        ?.let {
          return@Factory it.resolve(dataSpec)
        }

      val playbackData =
        runBlocking(Dispatchers.IO) {
            YTPlayerUtils.playerResponseForPlayback(
              videoId = mediaId,
              audioQuality = AudioQuality.AUTO,
              connectivityManager = connectivityManager,
            )
          }
          .getOrThrow()
      val format = playbackData.format

      database.query {
        upsert(
          FormatEntity(
            id = mediaId,
            itag = format.itag,
            mimeType = format.mimeType.split(";")[0],
            codecs =
              format.mimeType.split("codecs=").getOrNull(1)?.removeSurrounding("\"") ?: "opus",
            bitrate = format.bitrate,
            sampleRate = format.audioSampleRate,
            contentLength = format.contentLength ?: 0L,
            loudnessDb = playbackData.audioConfig?.loudnessDb,
            perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
            playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
          ),
        )

        val now = LocalDateTime.now()
        val existingSongInfo = getSongByIdBlocking(mediaId)
        val existing = existingSongInfo?.song

        val downloadMetadata = runBlocking {
          context.dataStore.data.first()[DownloadWithMetadataKey] ?: true
        }
        if (downloadMetadata) {
          scope.launch(Dispatchers.IO) {
            try {
              val title = existingSongInfo?.title ?: playbackData.videoDetails?.title ?: ""
              val artist =
                existingSongInfo?.artists?.joinToString { it.name }
                  ?: playbackData.videoDetails?.author
                  ?: ""
              val albumName = existingSongInfo?.album?.title ?: title
              val duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0

              // 2. Fetch Lyrics
              val providers =
                LyricsProviderRegistry.getDefaultProviderOrder().mapNotNull {
                  LyricsProviderRegistry.getProviderByName(it)
                }
              var foundLyrics: String? = null
              var foundProvider: String? = null

              for (provider in providers) {
                if (!provider.isEnabled(context)) continue
                val res = provider.getLyrics(mediaId, title, artist, duration, null).getOrNull()
                if (res != null && res != LyricsEntity.LYRICS_NOT_FOUND && res.isNotBlank()) {
                  foundLyrics = res
                  foundProvider = provider.name
                  if (LyricsUtils.hasSyncedLyrics(res)) {
                    break // Synced lyrics, stop searching
                  }
                }
              }
              if (foundLyrics != null && foundProvider != null) {
                database.query {
                  upsert(LyricsEntity(id = mediaId, lyrics = foundLyrics, provider = foundProvider))
                }
              }
            } catch (e: Exception) {
              e.printStackTrace()
            }
          }
        }

        val updatedSong =
          if (existing != null) {
            existing.copy(
              thumbnailUrl =
                existing.thumbnailUrl
                  ?: playbackData.videoDetails
                    ?.thumbnail
                    ?.thumbnails
                    ?.lastOrNull()
                    ?.url
                    ?.resize(1200, 1200),
            )
          } else {
            SongEntity(
              id = mediaId,
              title = playbackData.videoDetails?.title ?: "Unknown",
              duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
              thumbnailUrl =
                playbackData.videoDetails
                  ?.thumbnail
                  ?.thumbnails
                  ?.lastOrNull()
                  ?.url
                  ?.resize(1200, 1200),
              dateDownload = null,
              isDownloaded = false,
            )
          }

        upsert(updatedSong)

        updatedSong.thumbnailUrl?.let { url ->
          val request =
            ImageRequest.Builder(context)
              .data(url)
              .memoryCachePolicy(CachePolicy.ENABLED)
              .diskCachePolicy(CachePolicy.ENABLED)
              .build()
          SingletonImageLoader.get(context).enqueue(request)
        }
      }

      val stream = ResolvedStream.from(playbackData)
      songUrlCache["${mediaId}_${downloadQuality.name}"] = stream
      stream.resolve(dataSpec)
    }

  /**
   * Download source that forgets a stream URL googlevideo refused. DownloadManager retries a failed
   * download several times; without this every retry reused the same refused URL from
   * [songUrlCache] until it expired, so the download always ended in STATE_FAILED. Dropping it
   * makes the retry resolve a fresh URL (InnerTubeX has already been told to avoid the client).
   */
  private val dataSourceFactory: androidx.media3.datasource.DataSource.Factory =
    androidx.media3.datasource.DataSource.Factory {
      val upstream = resolvingDataSourceFactory.createDataSource()
      object : androidx.media3.datasource.DataSource by upstream {
        private var mediaId: String? = null

        override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
          mediaId = dataSpec.key
          return evictOnRefusal { upstream.open(dataSpec) }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
          evictOnRefusal { upstream.read(buffer, offset, length) }

        private inline fun <T> evictOnRefusal(block: () -> T): T =
          try {
            block()
          } catch (e: java.io.IOException) {
            if (isRefusal(e)) {
              mediaId?.let { id -> songUrlCache.keys.removeIf { it.startsWith("${id}_") } }
            } else if (isTruncation(e)) {
              // The URL kept serving empty ranges; don't hand it to the retry again.
              mediaId?.let { id -> songUrlCache.keys.removeIf { it.startsWith("${id}_") } }
            }
            throw e
          }
      }
    }

  private fun isTruncation(error: Throwable): Boolean {
    var current: Throwable? = error
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    while (current != null && seen.add(current)) {
      if (current is com.music.echo.playback.ChunkedDataSource.StreamTruncatedException) return true
      current = current.cause
    }
    return false
  }

  private fun isRefusal(error: Throwable): Boolean {
    var current: Throwable? = error
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    while (current != null && seen.add(current)) {
      if (current is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
        return true
      }
      current = current.cause
    }
    return false
  }

  val downloadNotificationHelper =
    DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

  @OptIn(DelicateCoroutinesApi::class)
  val downloadManager: DownloadManager =
    DownloadManager(
        context,
        databaseProvider,
        downloadCache,
        dataSourceFactory,
        Executors.newFixedThreadPool(3),
      )
      .apply {
        maxParallelDownloads = 3
        addListener(
          object : DownloadManager.Listener {
            override fun onDownloadChanged(
              downloadManager: DownloadManager,
              download: Download,
              finalException: Exception?,
            ) {
              val downloadId = download.request.id
              when (download.state) {
                Download.STATE_FAILED -> {
                  cachePromotionQueuedIds.remove(downloadId)
                  cachePromotionRetryAfterMs[downloadId] =
                    System.currentTimeMillis() + CACHE_PROMOTION_FAILURE_COOLDOWN_MS
                }
                Download.STATE_COMPLETED -> {
                  cachePromotionQueuedIds.remove(downloadId)
                  cachePromotionRetryAfterMs.remove(downloadId)
                }
                else -> {}
              }
              downloads.update { map ->
                map.toMutableMap().apply { set(downloadId, download) }
              }

              scope.launch {
                when (download.state) {
                  Download.STATE_COMPLETED -> {
                    val timestamp = if (download.updateTimeMs > 0) download.updateTimeMs else System.currentTimeMillis()
                    val downloadDate = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneOffset.UTC)
                    val title = decodeDownloadTitle(download.request.data)
                    database.withTransaction {
                      val rowId =
                        insert(
                          SongEntity(
                            id = download.request.id,
                            title = title,
                            dateDownload = downloadDate,
                            isDownloaded = true,
                          ),
                        )
                      if (rowId == -1L) {
                        updateDownloadedInfo(download.request.id, true, downloadDate)
                      }
                    }
                  }
                  Download.STATE_FAILED,
                  Download.STATE_REMOVING -> {
                    database.updateDownloadedInfo(download.request.id, false, null)
                  }
                  else -> {}
                }
              }
            }

            override fun onDownloadRemoved(
              downloadManager: DownloadManager,
              download: Download,
            ) {
              cachePromotionQueuedIds.remove(download.request.id)
              cachePromotionRetryAfterMs.remove(download.request.id)
              downloads.update { map ->
                map.toMutableMap().apply { remove(download.request.id) }
              }
              scope.launch {
                database.updateDownloadedInfo(download.request.id, false, null)
              }
            }
          },
        )
      }

  init {
    val result = mutableMapOf<String, Download>()
    downloadManager.downloadIndex.getDownloads().use { cursor ->
      while (cursor.moveToNext()) {
        result[cursor.download.request.id] = cursor.download
      }
    }
    downloads.value = result

    scope.launch(Dispatchers.IO) {
      result.values.forEach { download ->
        if (download.state == Download.STATE_COMPLETED) {
          val timestamp = if (download.updateTimeMs > 0) download.updateTimeMs else System.currentTimeMillis()
          val downloadDate = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneOffset.UTC)
          val title = decodeDownloadTitle(download.request.data)
          database.withTransaction {
            val rowId =
              insert(
                SongEntity(
                  id = download.request.id,
                  title = title,
                  dateDownload = downloadDate,
                  isDownloaded = true,
                ),
              )
            if (rowId == -1L) {
              updateDownloadedInfo(download.request.id, true, downloadDate)
            }
          }
        }
      }
    }

    // Cached playback bytes normally live only in the evictable player cache. If the owner
    // explicitly enables offline retention, promote fully cached songs to DownloadManager,
    // which stores them in the separate non-evicting download cache. The default is OFF.
    scope.launch {
      context.dataStore.data
        .map { it[CacheSongsOfflineKey] ?: false }
        .distinctUntilChanged()
        .collectLatest { enabled ->
          if (enabled) {
            while (true) {
              try {
                currentCoroutineContext().ensureActive()
                promoteFullyCachedSongsToOffline()
              } catch (cancelled: CancellationException) {
                throw cancelled
              } catch (error: Exception) {
                timber.log.Timber.w(error, "Unable to promote cached songs to offline storage")
              }
              kotlinx.coroutines.delay(CACHE_PROMOTION_SCAN_INTERVAL_MS)
            }
          }
        }
    }

    // Wi-Fi-only downloads: DownloadManager pauses queued downloads whenever the
    // active requirements aren't met, so flipping this pref mid-download stops it
    // on mobile data without losing progress.
    scope.launch {
      context.dataStore.data
        .map { it[DownloadOnWifiOnlyKey] ?: false }
        .distinctUntilChanged()
        .collectLatest { wifiOnly ->
          downloadManager.requirements =
            Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
        }
    }

    // Android 16 live download status chip: ExoDownloadService reads this cached
    // value synchronously when building the foreground notification.
    scope.launch {
      context.dataStore.data
        .map { it[LiveDownloadStatusChipKey] ?: true }
        .distinctUntilChanged()
        .collectLatest { enabled -> liveDownloadStatusChipEnabled = enabled }
    }
  }

  private suspend fun promoteFullyCachedSongsToOffline() {
    currentCoroutineContext().ensureActive()

    // A failed entry remains in DownloadManager's index; allow a later retry instead of
    // treating it as a live download forever. A short cooldown avoids retrying every scan.
    // Keep REMOVING entries managed until onDownloadRemoved confirms they're gone.
    // Candidates therefore exclude only managed (non-failed) downloads. The previous
    // playerCache-minus-downloadCache subtraction also excluded failed/partial promotion
    // entries forever, so their cooldown retry could never run.
    val managedIds = downloads.value.filterValues { it.state != Download.STATE_FAILED }.keys
    val cachedIds = promotionCandidateIds(playerCache.keys.toSet(), managedIds)
    if (cachedIds.isEmpty()) return
    val now = System.currentTimeMillis()
    // Room's SQLite bind limit is lower than the potential number of cache entries.
    val songs =
      cachedIds.toList().chunked(CACHE_PROMOTION_QUERY_BATCH_SIZE).flatMap { ids ->
        currentCoroutineContext().ensureActive()
        database.getSongsByIds(ids)
      }
    for (song in songs) {
      // collectLatest cancels this scanner when the user switches the feature off. Check
      // between queue operations so an in-flight scan doesn't enqueue the remaining cache.
      currentCoroutineContext().ensureActive()
      val id = song.song.id
      // The DB format length is 0 when the resolved stream reported no length (stored as
      // `format.contentLength ?: 0L`). The player-cache metadata length recorded while the
      // song played is the same file's length, so fall back to it instead of skipping a
      // song that is in fact fully cached.
      val metadataLength =
        playerCache
          .getContentMetadata(id)
          .get(ContentMetadata.KEY_CONTENT_LENGTH, C.LENGTH_UNSET.toLong())
      val totalBytes = knownContentLength(song.format?.contentLength, metadataLength)
      val complete = totalBytes != null && playerCache.isCached(id, 0, totalBytes)
      if (
        !shouldPromoteCachedSongOffline(
          enabled = true,
          contentLength = totalBytes,
          fullyCached = complete,
          alreadyManaged = id in managedIds,
          retryCooldownActive = (cachePromotionRetryAfterMs[id] ?: 0L) > now,
        )
      )
        continue
      currentCoroutineContext().ensureActive()
      if (!cachePromotionQueuedIds.add(id)) continue

      val request =
        androidx.media3.exoplayer.offline.DownloadRequest.Builder(id, id.toUri())
          .setCustomCacheKey(id)
          .setData((CACHED_OFFLINE_DATA_PREFIX + song.song.title).toByteArray(Charsets.UTF_8))
          .build()
      try {
        androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
          context,
          ExoDownloadService::class.java,
          request,
          false,
        )
      } catch (error: Exception) {
        cachePromotionQueuedIds.remove(id)
        throw error
      }
    }
  }

  fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

  fun release() {
    scope.cancel()
  }

  companion object {
    /** Prefix stored in DownloadRequest.data to distinguish auto-downloads from manual ones. */
    const val AUTO_DOWNLOAD_DATA_PREFIX = "echomusic:auto-download:"
    const val CACHED_OFFLINE_DATA_PREFIX = "echomusic:cached-offline:"
    const val CACHE_PROMOTION_SCAN_INTERVAL_MS = 10_000L
    const val CACHE_PROMOTION_QUERY_BATCH_SIZE = 500
    const val CACHE_PROMOTION_FAILURE_COOLDOWN_MS = 5 * 60_000L

    internal fun canReadFullyCachedPlayerData(contentLength: Long, fullyCached: Boolean): Boolean =
      contentLength > 0 && fullyCached

    /**
     * First positive length among the candidates, or null. Cached-song completeness is only
     * provable against a known length; 0, negative and [C.LENGTH_UNSET] never qualify.
     */
    internal fun knownContentLength(vararg lengths: Long?): Long? =
      lengths.firstOrNull { it != null && it > 0 }

    /**
     * Player-cache ids eligible for offline promotion: everything cached that is not already
     * managed by a non-failed download. FAILED downloads are deliberately not managed (see
     * [promoteFullyCachedSongsToOffline]), so a failed promotion stays a candidate and can
     * retry after its cooldown instead of being excluded by a partial download-cache entry.
     */
    internal fun promotionCandidateIds(
      playerCacheKeys: Set<String>,
      managedIds: Set<String>,
    ): Set<String> = playerCacheKeys - managedIds

    internal fun shouldPromoteCachedSongOffline(
      enabled: Boolean,
      contentLength: Long?,
      fullyCached: Boolean,
      alreadyManaged: Boolean,
      retryCooldownActive: Boolean = false,
    ): Boolean =
      enabled &&
        contentLength != null &&
        contentLength > 0 &&
        fullyCached &&
        !alreadyManaged &&
        !retryCooldownActive

    fun autoDownloadData(title: String): ByteArray =
      (AUTO_DOWNLOAD_DATA_PREFIX + title).toByteArray(Charsets.UTF_8)

    fun isAutomaticDownload(download: Download): Boolean =
      androidx.media3.common.util.Util.fromUtf8Bytes(download.request.data)
        .startsWith(AUTO_DOWNLOAD_DATA_PREFIX)

    /**
     * Count queued, paused, downloading, completed and removing auto-downloads, excluding failed
     * ones. A removing entry keeps its slot until DownloadManager reports the removal finished
     * (onDownloadRemoved drops it from the map), so the cap can't be exceeded in the meantime.
     */
    fun automaticDownloadCount(downloads: Map<String, Download>): Int =
      downloads.values.count { isAutomaticDownload(it) && it.state != Download.STATE_FAILED }

    fun decodeDownloadTitle(data: ByteArray): String {
      val encoded = androidx.media3.common.util.Util.fromUtf8Bytes(data)
      return encoded
        .removePrefix(AUTO_DOWNLOAD_DATA_PREFIX)
        .removePrefix(CACHED_OFFLINE_DATA_PREFIX)
        .takeIf { it.isNotBlank() } ?: "Unknown"
    }

    /**
     * Computes the aggregated download state for a collection of song IDs.
     * - [Download.STATE_COMPLETED] if all songs are completed.
     * - [Download.STATE_DOWNLOADING] if at least one song is currently queued or downloading.
     * - [Download.STATE_STOPPED] otherwise (idle, stopped, or empty).
     */
    fun computeDownloadState(
      songIds: Collection<String>?,
      downloads: Map<String, Download>,
    ): Int {
      if (songIds.isNullOrEmpty()) return Download.STATE_STOPPED
      return if (songIds.all { downloads[it]?.state == Download.STATE_COMPLETED }) {
        Download.STATE_COMPLETED
      } else if (
        songIds.any {
          downloads[it]?.state == Download.STATE_QUEUED ||
            downloads[it]?.state == Download.STATE_DOWNLOADING
        }
      ) {
        Download.STATE_DOWNLOADING
      } else {
        Download.STATE_STOPPED
      }
    }

    /** Returns true if the song is currently completed, queued, or downloading. */
    fun hasDownload(songId: String, downloads: Map<String, Download>): Boolean {
      val state = downloads[songId]?.state
      return state == Download.STATE_COMPLETED ||
        state == Download.STATE_QUEUED ||
        state == Download.STATE_DOWNLOADING
    }
  }
}

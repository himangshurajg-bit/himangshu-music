package echo.music.iad1tya.utils

import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Persistent offline scrobble queue, adapted from the SimpMusic v2.8.0-v2.9.0 feature
 * specs (GPL-3.0; "Based on SimpMusic by maxrave-dev"). RajTune already submits
 * immediately through ScrobbleManager (Last.fm) and ListenBrainzManager; this adds
 * only the missing piece: durable queueing with oldest-first retry. Transport
 * adapters and wiring into ScrobbleManager are held for a follow-up (they need the
 * manager's construction/token paths), so nothing calls this yet. Suite-2 targets
 * Libre.fm and Teal exist here as queue targets only: Libre.fm auth already lives in
 * the :lastfm module, and the pasted Teal now-playing was a stub returning true, so
 * no Teal submission exists or is claimed.
 *
 * File format is one entry per line, tab-separated, with text fields URL-encoded so
 * tabs/newlines in titles cannot corrupt a line. A malformed line is skipped on read.
 */
enum class ScrobbleTarget {
  LISTENBRAINZ,
  LAST_FM,
  LIBRE_FM,
  TEAL,
}

data class PendingScrobble(
  val target: ScrobbleTarget,
  val artist: String,
  val track: String,
  val album: String? = null,
  val durationSec: Int? = null,
  val listenedAtEpochSec: Long,
)

interface ScrobbleTransport {
  /** Returns true when the service accepted the entry. */
  fun submit(entry: PendingScrobble): Boolean
}

class OfflineScrobbleQueue(private val queueFile: File) {

  private val lock = Any()

  fun enqueue(entry: PendingScrobble) {
    synchronized(lock) {
      val queue = readQueue().toMutableList()
      queue.add(entry)
      writeQueue(queue)
    }
  }

  fun pending(): List<PendingScrobble> =
    synchronized(lock) { readQueue().sortedBy { it.listenedAtEpochSec } }

  /**
   * Submits oldest first while online. Stops at the first failure (including a
   * throwing transport) and keeps that entry plus everything after it, preserving
   * order. Returns how many entries were flushed.
   */
  fun flushOldestFirst(transport: ScrobbleTransport, isOnline: () -> Boolean): Int {
    if (!isOnline()) return 0
    synchronized(lock) {
      val queue = readQueue().sortedBy { it.listenedAtEpochSec }
      val remaining = mutableListOf<PendingScrobble>()
      var flushed = 0
      var failed = false
      for (item in queue) {
        if (failed) {
          remaining.add(item)
          continue
        }
        val ok = runCatching { transport.submit(item) }.getOrDefault(false)
        if (ok) {
          flushed++
        } else {
          failed = true
          remaining.add(item)
        }
      }
      writeQueue(remaining)
      return flushed
    }
  }

  private fun readQueue(): List<PendingScrobble> {
    if (!queueFile.exists()) return emptyList()
    return queueFile.readLines().mapNotNull { decode(it) }
  }

  private fun writeQueue(items: List<PendingScrobble>) {
    queueFile.parentFile?.mkdirs()
    val text =
      if (items.isEmpty()) ""
      else items.joinToString(separator = "\n", postfix = "\n") { encode(it) }
    queueFile.writeText(text)
  }

  private fun encode(entry: PendingScrobble): String =
    listOf(
        entry.target.name,
        enc(entry.artist),
        enc(entry.track),
        entry.album?.let { enc(it) } ?: "-",
        entry.durationSec?.toString() ?: "-",
        entry.listenedAtEpochSec.toString(),
      )
      .joinToString(separator = "\t")

  private fun decode(line: String): PendingScrobble? {
    if (line.isBlank()) return null
    return runCatching {
      val parts = line.split("\t")
      require(parts.size == 6)
      PendingScrobble(
        target = ScrobbleTarget.valueOf(parts[0]),
        artist = dec(parts[1]),
        track = dec(parts[2]),
        album = parts[3].takeIf { it != "-" }?.let { dec(it) },
        durationSec = parts[4].takeIf { it != "-" }?.toInt(),
        listenedAtEpochSec = parts[5].toLong(),
      )
    }.getOrNull()
  }

  private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

  private fun dec(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())
}

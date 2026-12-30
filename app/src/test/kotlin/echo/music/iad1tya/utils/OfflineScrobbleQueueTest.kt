package echo.music.iad1tya.utils

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineScrobbleQueueTest {

  @get:Rule val temporaryFolder = TemporaryFolder()

  private fun newQueue(): OfflineScrobbleQueue =
    OfflineScrobbleQueue(File(temporaryFolder.root, "scrobbles/queue.txt"))

  private fun entry(
    track: String,
    at: Long,
    target: ScrobbleTarget = ScrobbleTarget.LISTENBRAINZ,
  ) =
    PendingScrobble(
      target = target,
      artist = "The Artist",
      track = track,
      album = "The Album",
      durationSec = 200,
      listenedAtEpochSec = at,
    )

  private class FakeTransport(
    private val behavior: (PendingScrobble) -> Boolean,
  ) : ScrobbleTransport {
    val submitted = mutableListOf<PendingScrobble>()

    override fun submit(entry: PendingScrobble): Boolean {
      submitted.add(entry)
      return behavior(entry)
    }
  }

  @Test
  fun pendingIsOldestFirstAndSurvivesNewInstance() {
    val queue = newQueue()
    queue.enqueue(entry("second", at = 200))
    queue.enqueue(entry("first\twith\ttabs", at = 100))

    val reopened = newQueue()
    assertEquals(
      listOf("first\twith\ttabs", "second"),
      reopened.pending().map { it.track },
    )
  }

  @Test
  fun flushSuccessClearsQueueAndReturnsCount() {
    val queue = newQueue()
    queue.enqueue(entry("a", at = 1))
    queue.enqueue(entry("b", at = 2, target = ScrobbleTarget.LAST_FM))

    val transport = FakeTransport { true }
    val flushed = queue.flushOldestFirst(transport) { true }

    assertEquals(2, flushed)
    assertEquals(2, transport.submitted.size)
    assertTrue(queue.pending().isEmpty())
  }

  @Test
  fun flushStopsAtFirstFailureKeepingRemainderInOrder() {
    val queue = newQueue()
    queue.enqueue(entry("a", at = 1))
    queue.enqueue(entry("b", at = 2))
    queue.enqueue(entry("c", at = 3))

    val transport = FakeTransport { it.track != "b" }
    val flushed = queue.flushOldestFirst(transport) { true }

    assertEquals(1, flushed)
    assertEquals(listOf("b", "c"), queue.pending().map { it.track })
  }

  @Test
  fun flushOfflineIsNoOp() {
    val queue = newQueue()
    queue.enqueue(entry("a", at = 1))

    val transport = FakeTransport { true }
    val flushed = queue.flushOldestFirst(transport) { false }

    assertEquals(0, flushed)
    assertTrue(transport.submitted.isEmpty())
    assertEquals(1, queue.pending().size)
  }

  @Test
  fun flushThrowingTransportKeepsEntry() {
    val queue = newQueue()
    queue.enqueue(entry("a", at = 1))

    val transport = FakeTransport { throw RuntimeException("network down") }
    val flushed = queue.flushOldestFirst(transport) { true }

    assertEquals(0, flushed)
    assertEquals(1, queue.pending().size)
  }

  @Test
  fun libreFmAndTealTargetsRoundTrip() {
    val queue = newQueue()
    queue.enqueue(entry("x", at = 1, target = ScrobbleTarget.LIBRE_FM))
    queue.enqueue(entry("y", at = 2, target = ScrobbleTarget.TEAL))
    assertEquals(
      listOf(ScrobbleTarget.LIBRE_FM, ScrobbleTarget.TEAL),
      newQueue().pending().map { it.target },
    )
  }
}

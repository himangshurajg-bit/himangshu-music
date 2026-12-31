package echo.music.iad1tya.ui.component.glass

import android.media.audiofx.Visualizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import echo.music.iad1tya.playback.PlayerConnection
import kotlinx.coroutines.delay

/**
 * The song's real bass level (0..1) driving the artwork glow pulse, read from the player's own
 * audio session with Android's Visualizer FFT (the same session MusicService already uses for
 * its loudness enhancer). Low FFT bins are averaged by [ArtworkGlowPulseMath.bassLevelFromFft]
 * and smoothed by [ArtworkGlowPulseMath.BassPulseSmoother].
 *
 * The Visualizer only exists while [enabled] and music is actually playing: pausing, turning the
 * pulse off, or leaving the surface that uses it releases it, and the level decays calmly to
 * rest in the meantime. If the session is not ready yet, creation fails, or the device refuses
 * the effect, the level simply stays 0 and every glow keeps its calm animated look; the pulse
 * is an enhancement, never a requirement. Casting playback is silent on the local session, so
 * the glow rests while cast — the honest local-only limit of this source.
 *
 * Behaviour adapted from the SimpMusic suite's pulse-to-beat artwork background (see
 * HIMANGSHU_FORK_NOTICES.md); this implementation is original and runs on RajTune's existing
 * PlayerConnection. Callers gate [enabled] with their loaded setting (and, for the root glow,
 * reduced motion and data saver), and read the returned state in the draw phase or inside a
 * subtree that already animates every frame.
 */
@Composable
fun rememberArtworkBassPulse(
  playerConnection: PlayerConnection?,
  enabled: Boolean,
): State<Float> {
  val level = remember { mutableFloatStateOf(0f) }
  val smoother = remember { ArtworkGlowPulseMath.BassPulseSmoother() }
  val isPlayingState = playerConnection?.isEffectivelyPlaying?.collectAsState(initial = false)
  val isPlaying = isPlayingState?.value ?: false
  var sessionId by remember { mutableIntStateOf(0) }

  // The ExoPlayer audio session id appears once its sink exists and can change with the output;
  // poll briefly for it instead of assuming it is ready on first composition.
  LaunchedEffect(playerConnection, enabled) {
    sessionId = 0
    smoother.reset()
    if (level.floatValue != 0f) level.floatValue = 0f
    if (!enabled || playerConnection == null) return@LaunchedEffect
    while (true) {
      val id = runCatching { playerConnection.player.audioSessionId }.getOrDefault(0)
      if (id > 0) {
        sessionId = id
        break
      }
      delay(400)
    }
  }

  // Calm decay whenever the pulse is not being fed: paused, disabled, or no session yet.
  LaunchedEffect(enabled, isPlaying, sessionId) {
    if (enabled && isPlaying && sessionId > 0) return@LaunchedEffect
    while (level.floatValue > 0.001f) {
      level.floatValue = smoother.update(raw = 0f, playing = false)
      delay(66)
    }
    if (level.floatValue != 0f) level.floatValue = 0f
  }

  DisposableEffect(playerConnection, enabled, isPlaying, sessionId) {
    if (!enabled || !isPlaying || sessionId <= 0 || playerConnection == null) {
      onDispose { }
    } else {
      var visualizer: Visualizer? = null
      try {
        val viz = Visualizer(sessionId)
        visualizer = viz
        val range = Visualizer.getCaptureSizeRange()
        val desired =
          minOf(range[1], ArtworkGlowPulseMath.FFT_CAPTURE_SIZE).coerceAtLeast(range[0])
        viz.setCaptureSize(desired)
        val maxRate =
          runCatching { Visualizer.getMaxCaptureRate() }.getOrDefault(ArtworkGlowPulseMath.CAPTURE_RATE_MILLIHZ)
        val rate = minOf(ArtworkGlowPulseMath.CAPTURE_RATE_MILLIHZ, maxRate)
        viz.setDataCaptureListener(
          object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(
              visualizer: Visualizer?,
              waveform: ByteArray?,
              samplingRate: Int,
            ) {}

            override fun onFftDataCapture(
              visualizer: Visualizer?,
              fft: ByteArray?,
              samplingRate: Int,
            ) {
              if (fft == null) return
              val raw = ArtworkGlowPulseMath.bassLevelFromFft(fft, fft.size)
              level.floatValue = smoother.update(raw, playing = true)
            }
          },
          rate,
          false,
          true,
        )
        viz.enabled = true
      } catch (_: Exception) {
        // No session, no permission, or a device that refuses the effect: stay calm at rest.
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
      }
      onDispose {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
      }
    }
  }

  return level
}

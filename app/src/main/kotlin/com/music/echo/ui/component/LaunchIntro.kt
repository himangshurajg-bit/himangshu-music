package echo.music.iad1tya.ui.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import echo.music.iad1tya.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The intro screen background, also used for the fade-out cover at the end. */
private val LaunchIntroBackground = Color(0xFF050407)

/** Ends the intro even if its animation sequence never reports that it is done. */
private const val LaunchIntroTimeoutMs = 8_000L

/** How long the intro takes to fade out before it finishes. */
private const val LaunchIntroCoverFadeMs = 250

/** Full centre-sequence length, matching the 4.24s extracted intro music. */
private const val LaunchIntroDurationMs = 4_240

/** Moment the centre glow burst starts, as the expanding rings give way to the icon. */
private const val LaunchIntroBurstStartMs = 1_450f

/** Moment the centre glow burst peaks and the RajTune icon appears. */
private const val LaunchIntroBurstPeakMs = 1_850f

/** Moment the centre icon has settled from its burst overshoot. */
private const val LaunchIntroSettleEndMs = 2_650f

/** How long each bottom-overlay text line takes to fade and rise in. */
private const val LaunchIntroLineFadeMs = 600

/** Delay between letters while the app name types in. */
private const val LaunchIntroNameTypeMs = 95L

/** Delay between letters while the powered-by credit types in. */
private const val LaunchIntroPoweredTypeMs = 48L

/** How long the whole animated intro holds after the text has typed in. */
private const val LaunchIntroHoldMs = 1_600L

/** Smooth 0-to-1 progress of [elapsedMs] between [startMs] and [endMs]. */
private fun introStage(elapsedMs: Float, startMs: Float, endMs: Float): Float {
  val fraction = ((elapsedMs - startMs) / (endMs - startMs)).coerceIn(0f, 1f)
  return fraction * fraction * (3f - 2f * fraction)
}

/** Linear interpolation between [start] and [stop] by [fraction]. */
private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction

/**
 * Plays the RajTune launch intro over the app as it opens. Tapping it, pressing back or leaving
 * the app skips it. [onFinished] is called once, when the intro finishes or is skipped.
 *
 * This keeps every layer of the previous intros together. At the centre, where the Echo Music
 * icon used to appear in its video, RajTune's default launcher icon (`@mipmap/ic_launcher`, the
 * same resource AndroidManifest declares as the app icon) now plays the video's sequence:
 * expanding rings and a building glow first, then a glow burst with radiating rays as the icon
 * springs in, then a soft settle. Over the bottom, the previous RajTune overlay returns too —
 * a small default icon with its spring entrance and breathing, a pulsing glow halo, travelling
 * arcs, and the two text lines staggering in — with the app name and the "Powered by Himangshu
 * Raj" credit typing in letter by letter inside those lines. The extracted intro music plays as
 * audio only, honouring the original silence rules. Whether this intro plays at all is the
 * caller's launch-intro setting, which stays OFF by default and is unchanged here.
 */
@Composable
fun LaunchIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val appName = stringResource(R.string.app_name)
  val poweredByText = "Powered by Himangshu Raj"
  val currentOnFinished by rememberUpdatedState(onFinished)
  val audioManager = remember { context.getSystemService(AudioManager::class.java) }
  // Other audio is checked only before the intro music plays: once it does, its own sound is
  // active too, so the music-active check must not run again afterwards.
  val mustBeSilent = { beforePlaying: Boolean ->
    audioManager == null ||
      audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
      (beforePlaying && audioManager.isMusicActive)
  }
  val player = remember {
    ExoPlayer.Builder(context).build().apply {
      volume = if (mustBeSilent(true)) 0f else 1f
      setMediaItem(
        MediaItem.fromUri("android.resource://${context.packageName}/${R.raw.rajtune_intro_sound}")
      )
      prepare()
    }
  }
  var finishing by remember { mutableStateOf(false) }
  var sequenceDone by remember { mutableStateOf(false) }
  var showIntro by remember { mutableStateOf(true) }
  val cover = remember { Animatable(0f) }
  val centerTimeline = remember { Animatable(0f) }
  val bottomIconProgress = remember { Animatable(0f) }
  val nameProgress = remember { Animatable(0f) }
  val poweredProgress = remember { Animatable(0f) }
  var nameStarted by remember { mutableStateOf(false) }
  var poweredStarted by remember { mutableStateOf(false) }
  var typedName by remember { mutableStateOf("") }
  var typedPoweredBy by remember { mutableStateOf("") }
  val glowColor = MaterialTheme.colorScheme.primary
  // Cheap graphics-layer pulses that keep both icons heavily animated while the intro plays.
  val pulse = rememberInfiniteTransition(label = "RajTuneIntroPulse")
  val glowPulse by pulse.animateFloat(
    initialValue = 0.78f,
    targetValue = 1.2f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "glowPulse",
  )
  val iconBreath by pulse.animateFloat(
    initialValue = 1f,
    targetValue = 1.045f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "iconBreath",
  )
  val spin by pulse.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 2800, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
    label = "spin",
  )
  val ringCycle by pulse.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 1600, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
    label = "ringCycle",
  )
  val finish = {
    if (!finishing) {
      finishing = true
      player.pause()
    }
  }

  DisposableEffect(player) {
    val listener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          // The music is accompaniment only: when it ends, the animated icon and typing
          // continue to their own finish instead of being cut short.
          if (playbackState == Player.STATE_ENDED) {
            player.pause()
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          player.volume = 0f
        }
      }
    val ringerReceiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
          if (mustBeSilent(false)) player.volume = 0f
        }
      }
    player.addListener(listener)
    ContextCompat.registerReceiver(
      context,
      ringerReceiver,
      IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    onDispose {
      context.unregisterReceiver(ringerReceiver)
      player.removeListener(listener)
      player.release()
    }
  }

  LaunchedEffect(player) {
    if (!finishing && !sequenceDone) {
      // Other music may have started while the player was preparing.
      if (mustBeSilent(true)) player.volume = 0f
      player.play()
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) finish()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Drives the centre sequence: rings and building glow, burst, then settle.
  LaunchedEffect(Unit) {
    centerTimeline.animateTo(
      1f,
      tween(durationMillis = LaunchIntroDurationMs, easing = LinearEasing),
    )
  }

  // Bottom overlay entrance, then the text types in letter by letter, line by line.
  LaunchedEffect(Unit) {
    delay(250)
    if (!finishing) {
      bottomIconProgress.animateTo(
        1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
      )
    }
    if (!finishing) delay(120)
    nameStarted = true
    for (index in 1..appName.length) {
      if (finishing) break
      typedName = appName.take(index)
      delay(LaunchIntroNameTypeMs)
    }
    if (!finishing) delay(180)
    poweredStarted = true
    for (index in 1..poweredByText.length) {
      if (finishing) break
      typedPoweredBy = poweredByText.take(index)
      delay(LaunchIntroPoweredTypeMs)
    }
    // Hold on the animated icons so the glow, rings, arcs and breathing stay visible a while.
    var heldMs = 0L
    while (!finishing && heldMs < LaunchIntroHoldMs) {
      delay(100)
      heldMs += 100
    }
    if (!finishing) sequenceDone = true
  }

  LaunchedEffect(nameStarted) {
    if (nameStarted) {
      nameProgress.animateTo(1f, tween(durationMillis = LaunchIntroLineFadeMs))
    }
  }

  LaunchedEffect(poweredStarted) {
    if (poweredStarted) {
      poweredProgress.animateTo(1f, tween(durationMillis = LaunchIntroLineFadeMs))
    }
  }

  LaunchedEffect(player) {
    withTimeoutOrNull(LaunchIntroTimeoutMs) {
      snapshotFlow { finishing || sequenceDone }.first { it }
    }
    if (!finishing) finish()
    cover.animateTo(1f, tween(durationMillis = LaunchIntroCoverFadeMs))
    finish()
    showIntro = false
    currentOnFinished()
  }

  BackHandler(enabled = !finishing) { finish() }

  if (showIntro) {
    Box(
      modifier =
        modifier
          .fillMaxSize()
          .background(LaunchIntroBackground)
          .drawWithContent {
            drawContent()
            drawRect(LaunchIntroBackground, alpha = cover.value)
          }
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = finish,
          ),
      contentAlignment = Alignment.Center,
    ) {
      // Centre sequence from the old intro video, with RajTune's default icon in the Echo
      // icon's place: expanding rings and a building glow, a radiating glow burst as the
      // icon springs in, then a soft settle with the breathing halo.
      Box(
        modifier = Modifier.align(Alignment.Center),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier.size(230.dp)
              .graphicsLayer {
                val elapsedMs = centerTimeline.value * LaunchIntroDurationMs
                val build = introStage(elapsedMs, 0f, LaunchIntroBurstStartMs)
                val burst = introStage(elapsedMs, LaunchIntroBurstStartMs, LaunchIntroBurstPeakMs)
                val settle =
                  introStage(elapsedMs, LaunchIntroBurstPeakMs, LaunchIntroSettleEndMs)
                val spike =
                  (1f - abs(elapsedMs - LaunchIntroBurstPeakMs) / 450f).coerceIn(0f, 1f)
                val builtScale = lerpFloat(0.62f, 1.08f, build)
                val burstScale = lerpFloat(builtScale, 1.42f, burst)
                val settledScale = lerpFloat(burstScale, 1.12f, settle)
                val haloScale = settledScale * (0.94f + 0.10f * glowPulse)
                scaleX = haloScale
                scaleY = haloScale
                alpha = ((0.35f + 0.45f * build + 0.35f * spike) * (1f - 0.25f * settle)).coerceIn(0f, 1f)
              }
              .background(
                Brush.radialGradient(
                  colors = listOf(glowColor.copy(alpha = 0.5f), Color.Transparent)
                ),
                CircleShape,
              )
        )
        Canvas(modifier = Modifier.size(280.dp)) {
          val elapsedMs = centerTimeline.value * LaunchIntroDurationMs
          val canvasCenter = Offset(size.width / 2f, size.height / 2f)
          val ringVisibility =
            when {
              elapsedMs < LaunchIntroBurstStartMs -> 1f
              elapsedMs < LaunchIntroSettleEndMs ->
                lerpFloat(
                  1f,
                  0.35f,
                  introStage(elapsedMs, LaunchIntroBurstStartMs, LaunchIntroSettleEndMs),
                )
              else -> 0.22f
            }
          for (ringIndex in 0 until 5) {
            val phase = (ringCycle + ringIndex * 0.18f) % 1f
            val radius = lerpFloat(34.dp.toPx(), 128.dp.toPx(), phase)
            drawCircle(
              color = glowColor.copy(alpha = (1f - phase) * 0.55f * ringVisibility),
              radius = radius,
              center = canvasCenter,
              style = Stroke(width = 2.5.dp.toPx()),
            )
          }
          val burstPeak =
            (1f - abs(elapsedMs - LaunchIntroBurstPeakMs) / 500f).coerceIn(0f, 1f)
          if (burstPeak > 0f) {
            for (rayIndex in 0 until 36) {
              val angleDegrees = rayIndex * 10f + spin * 0.04f
              val angleRadians = angleDegrees * 0.017453292f
              val innerRadius = 50.dp.toPx()
              val rayLength =
                (28f + ((rayIndex * 37) % 43).toFloat()).dp.toPx() * burstPeak
              val outerRadius = innerRadius + rayLength + 24.dp.toPx() * burstPeak
              drawLine(
                color =
                  (if (rayIndex % 2 == 0) Color.White else glowColor).copy(
                    alpha = 0.75f * burstPeak
                  ),
                start =
                  canvasCenter +
                    Offset(
                      cos(angleRadians) * innerRadius,
                      sin(angleRadians) * innerRadius,
                    ),
                end =
                  canvasCenter +
                    Offset(
                      cos(angleRadians) * outerRadius,
                      sin(angleRadians) * outerRadius,
                    ),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
              )
            }
          }
        }
        AndroidView(
          factory = { viewContext ->
            ImageView(viewContext).apply {
              setImageResource(R.mipmap.ic_launcher)
              scaleType = ImageView.ScaleType.CENTER_CROP
            }
          },
          modifier =
            Modifier.size(92.dp).graphicsLayer {
              val elapsedMs = centerTimeline.value * LaunchIntroDurationMs
              val burstIn =
                introStage(elapsedMs, LaunchIntroBurstStartMs, LaunchIntroBurstPeakMs)
              val settle =
                introStage(elapsedMs, LaunchIntroBurstPeakMs, LaunchIntroSettleEndMs)
              val burstScale = lerpFloat(0.52f, 1.18f, burstIn)
              val settledScale = lerpFloat(burstScale, 1.03f, settle)
              val iconScale = settledScale * iconBreath
              scaleX = iconScale
              scaleY = iconScale
              alpha = burstIn
            },
        )
      }
      // Previous RajTune bottom overlay, kept whole: small default icon with its spring
      // entrance and breathing, pulsing glow halo, travelling arcs, and the two text lines
      // staggering in — now typing in letter by letter inside those lines.
      Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(contentAlignment = Alignment.Center) {
            // Pulsing glow halo behind the small icon, breathing while the intro plays.
            Box(
              modifier =
                Modifier.size(118.dp)
                  .graphicsLayer {
                    scaleX = glowPulse
                    scaleY = glowPulse
                    alpha = bottomIconProgress.value
                  }
                  .background(
                    Brush.radialGradient(
                      colors = listOf(glowColor.copy(alpha = 0.45f), Color.Transparent)
                    ),
                    CircleShape,
                  )
            )
            // Two arcs travelling around the small icon.
            Canvas(modifier = Modifier.size(86.dp).graphicsLayer(alpha = bottomIconProgress.value)) {
              drawArc(
                color = glowColor.copy(alpha = 0.85f),
                startAngle = spin,
                sweepAngle = 80f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
              )
              drawArc(
                color = glowColor.copy(alpha = 0.45f),
                startAngle = spin + 180f,
                sweepAngle = 45f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
              )
            }
            AndroidView(
              factory = { viewContext ->
                ImageView(viewContext).apply {
                  setImageResource(R.mipmap.ic_launcher)
                  scaleType = ImageView.ScaleType.CENTER_CROP
                }
              },
              modifier =
                Modifier.size(56.dp).graphicsLayer {
                  val iconScale = bottomIconProgress.value * iconBreath
                  scaleX = iconScale
                  scaleY = iconScale
                  alpha = bottomIconProgress.value
                },
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          // Fixed-height slots keep the layout still while the letters type in; each line
          // also keeps its staggered fade-and-rise entrance from the previous overlay.
          Box(modifier = Modifier.height(30.dp), contentAlignment = Alignment.Center) {
            Text(
              text = typedName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
              modifier =
                Modifier.graphicsLayer {
                  alpha = nameProgress.value
                  translationY = (1f - nameProgress.value) * 16f
                },
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            Text(
              text = typedPoweredBy,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.75f),
              modifier =
                Modifier.graphicsLayer {
                  alpha = poweredProgress.value
                  translationY = (1f - poweredProgress.value) * 12f
                },
            )
          }
        }
      }
    }
  }
}

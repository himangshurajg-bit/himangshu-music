package echo.music.iad1tya.ui.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import echo.music.iad1tya.constants.LaunchIntroStyle
import echo.music.iad1tya.R
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The intro screen background, also used for the fade-out cover at the end. */
private val LaunchIntroBackground = Color(0xFF050407)

/** Ends the intro even if its animation sequence never reports that it is done. */
private const val LaunchIntroTimeoutMs = 8_000L

/** How long the intro takes to fade in when it opens. */
private const val LaunchIntroFadeInMs = 350

/** How long the intro takes to fade out before it finishes. */
private const val LaunchIntroCoverFadeMs = 450

/** Full centre-sequence length, matching the 4.24s extracted intro music. */
private const val LaunchIntroDurationMs = 4_240

/** Moment the centre glow burst starts, after the glow build. */
private const val LaunchIntroBurstStartMs = 1_550f

/** Moment the centre rays/glow burst peaks, with the icon still hidden. */
private const val LaunchIntroBurstPeakMs = 1_850f

/** Moment the RajTune icon starts bursting in, late like the original logo. */
private const val LaunchIntroIconStartMs = 1_900f

/** Moment the RajTune icon peaks from its burst overshoot. */
private const val LaunchIntroIconPeakMs = 2_200f

/** Moment the centre icon has settled from its burst overshoot. */
private const val LaunchIntroSettleEndMs = 2_900f

/** How long each bottom-overlay text line takes to fade and rise in. */
private const val LaunchIntroLineFadeMs = 800

/** Delay between letters while the app name types in. */
private const val LaunchIntroNameTypeMs = 95L

/** Delay between letters while the powered-by credit types in. */
private const val LaunchIntroPoweredTypeMs = 48L

/** How long the whole animated intro holds after the text has typed in. */
private const val LaunchIntroHoldMs = 1_600L

/**
 * Smooth 0-to-1 progress of [elapsedMs] between [startMs] and [endMs], using a quintic ease
 * (zero velocity and acceleration at both ends) so joined stages meet without a visible kink
 * or jump.
 */
private fun introStage(elapsedMs: Float, startMs: Float, endMs: Float): Float {
  val fraction = ((elapsedMs - startMs) / (endMs - startMs)).coerceIn(0f, 1f)
  return fraction * fraction * fraction * (fraction * (fraction * 6f - 15f) + 10f)
}

/** Smooth bell peaking at 1 at [centerMs] and easing to 0 a half-width either side of it. */
private fun introBump(elapsedMs: Float, centerMs: Float, halfWidthMs: Float): Float {
  val up = introStage(elapsedMs, centerMs - halfWidthMs, centerMs)
  val down = 1f - introStage(elapsedMs, centerMs, centerMs + halfWidthMs)
  return up * down
}

/** Linear interpolation between [start] and [stop] by [fraction]. */
private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction

/**
 * Plays the RajTune launch intro over the app as it opens. Tapping it, pressing back or leaving
 * the app skips it. [onFinished] is called once, when the intro finishes or is skipped.
 *
 * At the centre, where the Echo Music icon used to appear late in its video, RajTune's default
 * launcher icon (`@mipmap/ic_launcher`, the same resource AndroidManifest declares as the app
 * icon) now follows the same flow: a building glow with no icon shown and no rings around it,
 * then a radiating glow burst, the icon bursting in near the peak, a soft settle, and a hold
 * to the end. There is no smaller bottom icon. At the bottom, the two text lines keep their
 * staggered fade-and-rise entrance, with the app name and the "Powered by Himangshu Raj"
 * credit typing in letter by letter inside them. Every transition is eased — quintic burst,
 * settle and hold stages, a bell-shaped glow/rays burst, per-letter fades while typing, and
 * longer fades in and out — so nothing jumps abruptly. The extracted intro music plays as audio
 * only, honouring the original silence rules. Whether this intro plays at all is the caller's
 * launch-intro setting, which stays OFF by default and is unchanged here.
 */
/**
 * Plays the selected launch intro over the app as it opens. [LaunchIntroStyle.CODED] (the
 * module default) plays the animated RajTune intro, [LaunchIntroStyle.VIDEO] plays the attached
 * RajTune tunnel video, [LaunchIntroStyle.ORIGINAL] plays the original Echo launch video
 * restored exactly as it was, and [LaunchIntroStyle.OFF] finishes immediately without showing
 * anything; callers normally only show this when a style other than OFF is resolved.
 */
@Composable
fun LaunchIntro(
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
  style: LaunchIntroStyle = LaunchIntroStyle.CODED,
) {
  when (style) {
    LaunchIntroStyle.ORIGINAL -> OriginalLaunchIntro(onFinished, modifier)
    LaunchIntroStyle.VIDEO -> VideoLaunchIntro(onFinished, modifier)
    LaunchIntroStyle.OFF -> LaunchedEffect(Unit) { onFinished() }
    LaunchIntroStyle.CODED -> CodedLaunchIntro(onFinished, modifier)
  }
}

@Composable
private fun CodedLaunchIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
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
  val cover = remember { Animatable(1f) }
  val centerTimeline = remember { Animatable(0f) }
  val nameProgress = remember { Animatable(0f) }
  val poweredProgress = remember { Animatable(0f) }
  val nameLetterFade = remember { Animatable(1f) }
  val poweredLetterFade = remember { Animatable(1f) }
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

  // Drives the centre sequence: building glow, burst, then settle.
  LaunchedEffect(Unit) {
    centerTimeline.animateTo(
      1f,
      tween(durationMillis = LaunchIntroDurationMs, easing = LinearEasing),
    )
  }

  // Fade the whole intro in smoothly from the background colour instead of popping on.
  LaunchedEffect(Unit) {
    cover.animateTo(
      0f,
      tween(durationMillis = LaunchIntroFadeInMs, easing = FastOutSlowInEasing),
    )
  }

  // Bottom overlay entrance, then the text types in letter by letter, line by line.
  LaunchedEffect(Unit) {
    delay(250)
    if (!finishing) delay(120)
    nameStarted = true
    for (index in 1..appName.length) {
      if (finishing) break
      typedName = appName.take(index)
      nameLetterFade.snapTo(0f)
      launch {
        nameLetterFade.animateTo(
          1f,
          tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
      }
      delay(LaunchIntroNameTypeMs)
    }
    if (!finishing) delay(180)
    poweredStarted = true
    for (index in 1..poweredByText.length) {
      if (finishing) break
      typedPoweredBy = poweredByText.take(index)
      poweredLetterFade.snapTo(0f)
      launch {
        poweredLetterFade.animateTo(
          1f,
          tween(durationMillis = 220, easing = FastOutSlowInEasing),
        )
      }
      delay(LaunchIntroPoweredTypeMs)
    }
    // Hold while the centre icon settles and stays on screen to the end.
    var heldMs = 0L
    while (!finishing && heldMs < LaunchIntroHoldMs) {
      delay(100)
      heldMs += 100
    }
    while (!finishing && centerTimeline.value < 0.97f) {
      delay(100)
    }
    if (!finishing) sequenceDone = true
  }

  LaunchedEffect(nameStarted) {
    if (nameStarted) {
      nameProgress.animateTo(
        1f,
        tween(durationMillis = LaunchIntroLineFadeMs, easing = FastOutSlowInEasing),
      )
    }
  }

  LaunchedEffect(poweredStarted) {
    if (poweredStarted) {
      poweredProgress.animateTo(
        1f,
        tween(durationMillis = LaunchIntroLineFadeMs, easing = FastOutSlowInEasing),
      )
    }
  }

  LaunchedEffect(player) {
    withTimeoutOrNull(LaunchIntroTimeoutMs) {
      snapshotFlow { finishing || sequenceDone }.first { it }
    }
    if (!finishing) finish()
    cover.animateTo(
      1f,
      tween(durationMillis = LaunchIntroCoverFadeMs, easing = FastOutSlowInEasing),
    )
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
      // icon's place: a building glow with no icon and no rings around it, a radiating
      // glow burst as the icon springs in late, then a soft settle with the breathing halo.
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
                val spike = introBump(elapsedMs, LaunchIntroBurstPeakMs, 450f)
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
          val burstPeak = introBump(elapsedMs, LaunchIntroBurstPeakMs, 350f)
          if (burstPeak > 0f) {
            for (rayIndex in 0 until 36) {
              val angleDegrees = rayIndex * 10f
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
              // Slightly rounded corners on the icon throughout burst, settle and hold.
              shape = RoundedCornerShape(16.dp)
              clip = true
              val elapsedMs = centerTimeline.value * LaunchIntroDurationMs
              val burstIn =
                introStage(elapsedMs, LaunchIntroIconStartMs, LaunchIntroIconPeakMs)
              val settle =
                introStage(elapsedMs, LaunchIntroIconPeakMs, LaunchIntroSettleEndMs)
              val burstScale = lerpFloat(0.52f, 1.18f, burstIn)
              val settledScale = lerpFloat(burstScale, 1.03f, settle)
              val iconScale = settledScale * iconBreath
              scaleX = iconScale
              scaleY = iconScale
              alpha = burstIn
            },
        )
      }
      // Bottom text lines only, with no smaller bottom icon. Each line keeps its staggered
      // fade-and-rise entrance while the text types in letter by letter.
      Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          // Fixed-height slots keep the layout still while the letters type in; each line
          // also keeps its staggered fade-and-rise entrance from the previous overlay.
          Box(modifier = Modifier.height(30.dp), contentAlignment = Alignment.Center) {
            Text(
              text =
                buildAnnotatedString {
                  append(typedName.dropLast(1))
                  if (typedName.isNotEmpty()) {
                    withStyle(
                      SpanStyle(color = Color.White.copy(alpha = nameLetterFade.value))
                    ) {
                      append(typedName.last().toString())
                    }
                  }
                },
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
              text =
                buildAnnotatedString {
                  append(typedPoweredBy.dropLast(1))
                  if (typedPoweredBy.isNotEmpty()) {
                    withStyle(
                      SpanStyle(
                        color = Color.White.copy(alpha = 0.75f * poweredLetterFade.value)
                      )
                    ) {
                      append(typedPoweredBy.last().toString())
                    }
                  }
                },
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

/** How long the video intro may run before it is ended even if playback stalls. */
private const val VideoLaunchIntroTimeoutMs = 12_000L

/**
 * Plays the attached RajTune tunnel video (`@raw/rajtune_intro_video`): the portrait mp4 is
 * shown fit-to-screen in a [PlayerView] with no controls, honouring the same silence rules as
 * the coded intro (silent when the ringer is not NORMAL or other music is already playing, and
 * silenced mid-play if the ringer changes). Tapping, back or leaving the app skips it, and it
 * fades out smoothly when the video ends or fails to load.
 */
@Composable
private fun VideoLaunchIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val currentOnFinished by rememberUpdatedState(onFinished)
  val audioManager = remember { context.getSystemService(AudioManager::class.java) }
  val mustBeSilent = { beforePlaying: Boolean ->
    audioManager == null ||
      audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
      (beforePlaying && audioManager.isMusicActive)
  }
  val exoPlayer = remember {
    ExoPlayer.Builder(context).build().apply {
      volume = if (mustBeSilent(true)) 0f else 1f
      setMediaItem(
        MediaItem.fromUri(
          "android.resource://${context.packageName}/${R.raw.rajtune_intro_video}"
        )
      )
      prepare()
    }
  }
  var finishing by remember { mutableStateOf(false) }
  var playbackEnded by remember { mutableStateOf(false) }
  var showIntro by remember { mutableStateOf(true) }
  val cover = remember { Animatable(1f) }
  val finish = {
    if (!finishing) {
      finishing = true
      exoPlayer.pause()
    }
  }

  DisposableEffect(exoPlayer) {
    val listener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_ENDED) playbackEnded = true
        }

        override fun onPlayerError(error: PlaybackException) {
          // A broken video must not hang the launch: end the intro instead.
          exoPlayer.volume = 0f
          playbackEnded = true
        }
      }
    val ringerReceiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
          if (mustBeSilent(false)) exoPlayer.volume = 0f
        }
      }
    exoPlayer.addListener(listener)
    ContextCompat.registerReceiver(
      context,
      ringerReceiver,
      IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    onDispose {
      context.unregisterReceiver(ringerReceiver)
      exoPlayer.removeListener(listener)
      exoPlayer.release()
    }
  }

  LaunchedEffect(exoPlayer) {
    if (!finishing && !playbackEnded) {
      // Other music may have started while the player was preparing.
      if (mustBeSilent(true)) exoPlayer.volume = 0f
      exoPlayer.play()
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

  // Fade the whole intro in smoothly from the background colour instead of popping on.
  LaunchedEffect(Unit) {
    cover.animateTo(
      0f,
      tween(durationMillis = LaunchIntroFadeInMs, easing = FastOutSlowInEasing),
    )
  }

  LaunchedEffect(exoPlayer) {
    withTimeoutOrNull(VideoLaunchIntroTimeoutMs) {
      snapshotFlow { finishing || playbackEnded }.first { it }
    }
    if (!finishing) finish()
    cover.animateTo(
      1f,
      tween(durationMillis = LaunchIntroCoverFadeMs, easing = FastOutSlowInEasing),
    )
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
      AndroidView(
        factory = { viewContext ->
          PlayerView(viewContext).apply {
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            useController = false
            player = exoPlayer
            // Fit shows the whole portrait video undistorted; the black intro background
            // fills any side bars on taller or landscape screens.
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
          }
        },
        update = { playerView -> playerView.player = exoPlayer },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

/** The original intro is skipped when its first frame is not on screen by then, as originally. */
private const val OriginalLaunchIntroFirstFrameTimeoutMs = 3_000L

/** Ends the original intro even if the video never reports that it ended, as originally. */
private const val OriginalLaunchIntroTimeoutMs = 8_000L

/** How long the original video takes to fade into the background, as originally. */
private const val OriginalLaunchIntroCoverFadeMs = 250

/**
 * Plays the original Echo Music launch intro video (`@raw/launch_intro`, restored
 * from git history) over the app as it opens, exactly as the original
 * player behaved: the animation, timing and sound are the original's, with only the
 * centre icon replaced by the RajTune default app icon and the RajTune name and
 * credit typing below it baked into the edited video. No overlay is added on top of it. Tapping it, pressing back or leaving the app
 * skips it. The sound is off when other audio plays as it starts, and turns off when the phone
 * leaves ring mode. [onFinished] is called once, when the video ends, is skipped or cannot play.
 *
 * The video plays on a [SurfaceView], which keeps drawing frames while the app loads underneath,
 * and starts only once its first frame is on screen, so its start is never skipped. A SurfaceView
 * cannot fade, so the background covers it until that first frame and fades over it at the end.
 */
@Composable
private fun OriginalLaunchIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val currentOnFinished by rememberUpdatedState(onFinished)
  val audioManager = remember { context.getSystemService(AudioManager::class.java) }
  // Other audio is checked only before the intro plays: once it does, its own sound is active too.
  val mustBeSilent = { beforePlaying: Boolean ->
    audioManager == null ||
      audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
      (beforePlaying && audioManager.isMusicActive)
  }
  val player = remember {
    ExoPlayer.Builder(context).build().apply {
      volume = if (mustBeSilent(true)) 0f else 1f
      setMediaItem(
        MediaItem.fromUri("android.resource://${context.packageName}/${R.raw.launch_intro}")
      )
      prepare()
    }
  }
  var started by remember { mutableStateOf(false) }
  var finishing by remember { mutableStateOf(false) }
  var showVideo by remember { mutableStateOf(true) }
  val cover = remember { Animatable(1f) }
  val finish = {
    if (!finishing) {
      finishing = true
      player.pause()
    }
  }

  DisposableEffect(player) {
    val listener =
      object : Player.Listener {
        override fun onRenderedFirstFrame() {
          if (!started && !finishing) {
            started = true
            // Music may have started while the first frame was on its way.
            if (mustBeSilent(true)) player.volume = 0f
            player.play()
          }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_ENDED) finish()
        }

        override fun onPlayerError(error: PlaybackException) {
          finish()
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

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) finish()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(player) {
    withTimeoutOrNull(OriginalLaunchIntroFirstFrameTimeoutMs) {
      snapshotFlow { started || finishing }.first { it }
    }
    if (started && !finishing) {
      cover.snapTo(0f)
      withTimeoutOrNull(OriginalLaunchIntroTimeoutMs) { snapshotFlow { finishing }.first { it } }
      finish()
      cover.animateTo(1f, tween(durationMillis = OriginalLaunchIntroCoverFadeMs))
    }
    finish()
    showVideo = false
    currentOnFinished()
  }

  BackHandler(enabled = !finishing) { finish() }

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
    if (showVideo) {
      AndroidView(
        factory = { viewContext -> SurfaceView(viewContext).also(player::setVideoSurfaceView) },
        modifier = Modifier.sizeIn(maxWidth = 480.dp, maxHeight = 480.dp).aspectRatio(1f),
      )
    }
  }
}

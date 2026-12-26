package echo.music.iad1tya.ui.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.SurfaceView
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The intro video's own background, so its faded edges blend into the screen around it. */
private val LaunchIntroBackground = Color(0xFF050407)

/** The intro is skipped when its first frame is not on screen by then, as on a busy phone. */
private const val LaunchIntroFirstFrameTimeoutMs = 3_000L

/** Ends the intro even if the video never reports that it ended. */
private const val LaunchIntroTimeoutMs = 8_000L

/** How long the video takes to fade into the background before the intro fades out. */
private const val LaunchIntroCoverFadeMs = 250

/** How long the RajTune credit at the bottom takes to fade in after the first frame. */
private const val LaunchIntroCreditFadeMs = 600

/**
 * Plays the launch intro video over the app as it opens. Tapping it, pressing back or leaving the app
 * skips it. The sound is off when other audio plays as it starts, and turns off when the phone
 * leaves ring mode. [onFinished] is called once, when the video ends, is skipped or cannot play.
 * RajTune's default launcher icon and a "Powered by Himangshu Raj" credit animate in at the
 * bottom once the first frame is on screen; the animation and flow above are unchanged.
 *
 * The video plays on a [SurfaceView], which keeps drawing frames while the app loads underneath,
 * and starts only once its first frame is on screen, so its start is never skipped. A SurfaceView
 * cannot fade, so the background covers it until that first frame and fades over it at the end.
 */
@Composable
fun LaunchIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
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
  val iconProgress = remember { Animatable(0f) }
  val nameProgress = remember { Animatable(0f) }
  val poweredProgress = remember { Animatable(0f) }
  val glowColor = MaterialTheme.colorScheme.primary
  // Cheap graphics-layer pulses that keep the credit alive while the intro plays.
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

  LaunchedEffect(started) {
    if (started) {
      iconProgress.animateTo(
        1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
      )
      delay(120)
      nameProgress.animateTo(1f, tween(durationMillis = LaunchIntroCreditFadeMs))
      delay(120)
      poweredProgress.animateTo(1f, tween(durationMillis = LaunchIntroCreditFadeMs))
    }
  }

  LaunchedEffect(player) {
    withTimeoutOrNull(LaunchIntroFirstFrameTimeoutMs) {
      snapshotFlow { started || finishing }.first { it }
    }
    if (started && !finishing) {
      cover.snapTo(0f)
      withTimeoutOrNull(LaunchIntroTimeoutMs) { snapshotFlow { finishing }.first { it } }
      finish()
      cover.animateTo(1f, tween(durationMillis = LaunchIntroCoverFadeMs))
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
    // RajTune identity woven into the kept intro: the default launcher icon (@mipmap/ic_launcher,
    // the same resource AndroidManifest declares as the app icon) and the credit sit at the
    // bottom of the screen, fading in once the first frame is on screen and fading out with
    // the cover at the end. They take no taps, so tap-to-skip is unchanged.
    Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
          // Pulsing glow halo behind the icon, breathing while the intro plays.
          Box(
            modifier =
              Modifier.size(118.dp)
                .graphicsLayer {
                  scaleX = glowPulse
                  scaleY = glowPulse
                  alpha = iconProgress.value
                }
                .background(
                  Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.45f), Color.Transparent)
                  ),
                  CircleShape,
                )
          )
          // Two arcs travelling around the icon.
          Canvas(modifier = Modifier.size(86.dp).graphicsLayer(alpha = iconProgress.value)) {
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
                val iconScale = iconProgress.value * iconBreath
                scaleX = iconScale
                scaleY = iconScale
                alpha = iconProgress.value
              },
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = Color.White,
          modifier =
            Modifier.graphicsLayer {
              alpha = nameProgress.value
              translationY = (1f - nameProgress.value) * 16f
            },
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Powered by Himangshu Raj",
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

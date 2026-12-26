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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The intro screen background, also used for the fade-out cover at the end. */
private val LaunchIntroBackground = Color(0xFF050407)

/** Ends the intro even if its animation sequence never reports that it is done. */
private const val LaunchIntroTimeoutMs = 8_000L

/** How long the intro takes to fade out before it finishes. */
private const val LaunchIntroCoverFadeMs = 250

/** Delay between letters while the app name types in. */
private const val LaunchIntroNameTypeMs = 95L

/** Delay between letters while the powered-by credit types in. */
private const val LaunchIntroPoweredTypeMs = 48L

/** How long the heavily animated icon holds on screen after the text has typed in. */
private const val LaunchIntroHoldMs = 1_600L

/**
 * Plays the RajTune launch intro over the app as it opens. Tapping it, pressing back or leaving
 * the app skips it. [onFinished] is called once, when the intro finishes or is skipped.
 *
 * The Echo Music icon/video is gone: in its place, RajTune's default launcher icon
 * (`@mipmap/ic_launcher`, the same resource AndroidManifest declares as the app icon) springs in
 * at the centre, heavily animated with a pulsing glow halo, travelling arcs and a breathing
 * scale. Below it, the app name and the "Powered by Himangshu Raj" credit type in letter by
 * letter. The extracted intro music plays as audio only, honouring the same silence rules as
 * the old intro (silent when the phone is not in ring mode or other music is already playing,
 * and muted if it leaves ring mode). Whether this intro plays at all is the caller's
 * launch-intro setting, which stays OFF by default and is unchanged here.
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
  val iconProgress = remember { Animatable(0f) }
  var typedName by remember { mutableStateOf("") }
  var typedPoweredBy by remember { mutableStateOf("") }
  val glowColor = MaterialTheme.colorScheme.primary
  // Cheap graphics-layer pulses that keep the icon heavily animated while the intro plays.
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

  // Heavily animated icon entrance, then the text types in letter by letter.
  LaunchedEffect(Unit) {
    iconProgress.animateTo(
      1f,
      spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
    )
    for (index in 1..appName.length) {
      if (finishing) break
      typedName = appName.take(index)
      delay(LaunchIntroNameTypeMs)
    }
    if (!finishing) delay(180)
    for (index in 1..poweredByText.length) {
      if (finishing) break
      typedPoweredBy = poweredByText.take(index)
      delay(LaunchIntroPoweredTypeMs)
    }
    // Hold on the animated icon so the glow, arcs and breathing stay visible a while.
    var heldMs = 0L
    while (!finishing && heldMs < LaunchIntroHoldMs) {
      delay(100)
      heldMs += 100
    }
    if (!finishing) sequenceDone = true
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
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
          // Pulsing glow halo behind the icon, breathing while the intro plays.
          Box(
            modifier =
              Modifier.size(190.dp)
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
          Canvas(modifier = Modifier.size(132.dp).graphicsLayer(alpha = iconProgress.value)) {
            drawArc(
              color = glowColor.copy(alpha = 0.85f),
              startAngle = spin,
              sweepAngle = 80f,
              useCenter = false,
              style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
              topLeft = Offset.Zero,
              size = Size(size.width, size.height),
            )
            drawArc(
              color = glowColor.copy(alpha = 0.45f),
              startAngle = spin + 180f,
              sweepAngle = 45f,
              useCenter = false,
              style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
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
              Modifier.size(92.dp).graphicsLayer {
                val iconScale = iconProgress.value * iconBreath
                scaleX = iconScale
                scaleY = iconScale
                alpha = iconProgress.value
              },
          )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // Fixed-height slots keep the layout still while the letters type in.
        Box(modifier = Modifier.height(36.dp), contentAlignment = Alignment.Center) {
          Text(
            text = typedName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(modifier = Modifier.height(26.dp), contentAlignment = Alignment.Center) {
          Text(
            text = typedPoweredBy,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.78f),
          )
        }
      }
    }
  }
}

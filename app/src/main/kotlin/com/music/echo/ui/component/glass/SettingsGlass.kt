package echo.music.iad1tya.ui.component.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import echo.music.iad1tya.LocalPlayerConnection
import echo.music.iad1tya.constants.ArtworkGlowBackgroundKey
import echo.music.iad1tya.constants.ArtworkGlowBassPulseKey
import echo.music.iad1tya.constants.DataSaverEnabledKey
import echo.music.iad1tya.utils.rememberPreference
import echo.music.iad1tya.utils.rememberPreferenceWithLoadedState
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * True inside the Settings surface. Settings asks for more glow than the rest of the app - a live
 * background and a lit rim on every tile - and this keeps that appetite from leaking to Home or to
 * the navigation bars, which share the same glass primitives.
 */
val LocalSettingsGlass = staticCompositionLocalOf { false }

/**
 * The app-wide artwork glow: three coloured washes in the current track's artwork colours that
 * orbit and fade through each other behind every screen (this layer sits behind the NavHost in
 * MainActivity; a screen with an opaque background of its own simply covers it).
 *
 * One wash is the current track's dominant colour and the others are its vibrant companions,
 * extracted once per track off the main thread and cross-faded rather than snapped; with no
 * artwork the theme's own container colours carry the layer instead. While music plays, the
 * washes also swell with the song's real bass (see rememberArtworkBassPulse): alpha and radius
 * grow a little on each hit and settle between them. Paused, the pulse decays to rest and only
 * the slow orbit remains.
 *
 * This used to back Settings and Home only; the owner asked for the pulse everywhere the
 * animated glows are, so it now backs every route and can be turned off (with the pulse
 * separately) in Settings > Appearance. It stays built to be cheap: one cached draw, every
 * animated value read in the draw phase, and nothing that recomposes or relayouts. Under
 * reduced motion the washes park in their resting positions and the pulse is not sampled at
 * all. The visualizer is also left alone entirely while data saver is on.
 *
 * Behaviour adapted from the SimpMusic suite (animated artwork background, pulse to the beat);
 * see HIMANGSHU_FORK_NOTICES.md.
 */
@Composable
fun SettingsAmbientGlow(modifier: Modifier = Modifier) {
  val motion = rememberGlassMotion()
  val scheme = MaterialTheme.colorScheme
  val warm = scheme.primaryContainer
  val cool = scheme.tertiaryContainer
  val accent = scheme.secondaryContainer

  // Loaded-state reads, like the snowfall gate: a glow saved as off must not flash at cold
  // start on the pre-load defaults.
  val (glowEnabledState, glowLoadedState) =
    rememberPreferenceWithLoadedState(
      ArtworkGlowBackgroundKey,
      defaultValue = ArtworkGlowPulseMath.DEFAULT_ENABLED,
    )
  val glowEnabled by glowEnabledState
  val glowLoaded by glowLoadedState
  val (pulseEnabledState, pulseLoadedState) =
    rememberPreferenceWithLoadedState(
      ArtworkGlowBassPulseKey,
      defaultValue = ArtworkGlowPulseMath.DEFAULT_PULSE_ENABLED,
    )
  val pulseEnabled by pulseEnabledState
  val pulseLoaded by pulseLoadedState
  val dataSaverEnabled by rememberPreference(DataSaverEnabledKey, defaultValue = false)

  if (!ArtworkGlowPulseMath.shouldShowGlow(glowLoaded, glowEnabled)) {
    Box(modifier = modifier.fillMaxSize())
    return
  }

  // The washes take their colours from the current track's artwork: dominant first, then its
  // vibrant companions, each cross-faded over about a second rather than snapped. The animated
  // colours are read in the draw phase below, so a colour change never recomposes the glow.
  val context = LocalContext.current
  val playerConnection = LocalPlayerConnection.current
  val metadataState = playerConnection?.mediaMetadata?.collectAsState(initial = null)
  val mediaMetadata = metadataState?.value
  val artworkUrl = mediaMetadata?.thumbnailUrl
  var artworkColors by remember { mutableStateOf<List<Color>>(emptyList()) }
  LaunchedEffect(artworkUrl) {
    if (artworkUrl.isNullOrBlank()) {
      artworkColors = emptyList()
      return@LaunchedEffect
    }
    val extracted =
      withContext(Dispatchers.IO) {
        try {
          val request =
            ImageRequest.Builder(context)
              .data(artworkUrl)
              .size(96, 96)
              .allowHardware(false)
              .memoryCacheKey("artwork_glow_${mediaMetadata?.id}")
              .build()
          val bitmap =
            context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext null
          val palette =
            Palette.from(bitmap).maximumColorCount(8).resizeBitmapArea(96 * 96).generate()
          val transparent = Color.Transparent.toArgb()
          listOfNotNull(
              palette.dominantSwatch?.rgb,
              palette.getVibrantColor(transparent).takeIf { it != transparent },
              palette.getLightVibrantColor(transparent).takeIf { it != transparent },
              palette.getDarkVibrantColor(transparent).takeIf { it != transparent },
              palette.getMutedColor(transparent).takeIf { it != transparent },
              palette.getLightMutedColor(transparent).takeIf { it != transparent },
            )
            .map { Color(it) }
            .distinct()
            .take(6)
        } catch (e: CancellationException) {
          // A superseded track cancelled this load: propagate instead of publishing empty
          // colours over the newer track's.
          throw e
        } catch (e: Exception) {
          null
        }
      }
    artworkColors = extracted.orEmpty()
  }
  val washColor1 =
    animateColorAsState(
      targetValue = artworkColors.getOrNull(0) ?: warm,
      animationSpec = tween(durationMillis = 1200),
      label = "artworkGlowWash1",
    )
  val washColor2 =
    animateColorAsState(
      targetValue = artworkColors.getOrNull(1) ?: cool,
      animationSpec = tween(durationMillis = 1200),
      label = "artworkGlowWash2",
    )
  val washColor3 =
    animateColorAsState(
      targetValue = artworkColors.getOrNull(2) ?: accent,
      animationSpec = tween(durationMillis = 1200),
      label = "artworkGlowWash3",
    )

  // Real bass from the playback session, sampled only while the pulse is on, motion is allowed
  // and data saver is off; otherwise the level rests at 0 and the washes keep their calm orbit.
  val bassPulse =
    rememberSharedOrOwnArtworkBassPulse(
      playerConnection = playerConnection,
      enabled = pulseLoaded && pulseEnabled && motion.enabled && !dataSaverEnabled,
    )

  val mix = rememberInfiniteTransition(label = "settingsAmbientMix")
  val phase by
    mix.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 34_000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "settingsAmbientPhase",
    )
  val breathe by
    mix.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 11_000, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "settingsAmbientBreathe",
    )

  Box(
    modifier =
      modifier.fillMaxSize().drawWithCache {
        val radius = size.minDimension * 0.95f
        onDrawBehind {
          // Every animated value is read here, in the draw phase, so the mixing and the bass
          // swell never recompose.
          val t = if (motion.enabled) phase else 0.35f
          val level = if (motion.enabled) breathe else 0.5f
          val pulse = if (motion.enabled) bassPulse.value else 0f
          val alphaScale =
            ArtworkGlowPulseMath.alphaScale(pulse, motionEnabled = motion.enabled)
          val radiusScale =
            ArtworkGlowPulseMath.radiusScale(pulse, motionEnabled = motion.enabled)
          val twoPi = (2.0 * Math.PI).toFloat()
          fun wash(color: Color, alpha: Float, orbit: Float, cx: Float, cy: Float, reach: Float) {
            val angle = twoPi * (t + orbit)
            val center =
              Offset(
                x = size.width * cx + cos(angle) * size.width * 0.16f,
                y = size.height * cy + sin(angle) * size.height * 0.10f,
              )
            val washAlpha = (alpha * alphaScale).coerceAtMost(0.9f)
            val brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    color.copy(alpha = washAlpha * (0.75f + 0.25f * level)),
                    color.copy(alpha = washAlpha * 0.35f),
                    Color.Transparent,
                  ),
                center = center,
                radius = radius * reach * radiusScale,
              )
            drawRect(brush = brush)
          }
          // Three washes at different orbits and speeds of fade, so the colours pass through
          // each other instead of the whole layer pulsing as one.
          wash(washColor1.value, 0.55f, 0f, 0.22f, 0.12f, 1.00f)
          wash(washColor2.value, 0.46f, 0.33f, 0.86f, 0.22f, 0.92f)
          wash(washColor3.value, 0.38f, 0.66f, 0.55f, 0.78f, 0.86f)
        }
      }
  )
}

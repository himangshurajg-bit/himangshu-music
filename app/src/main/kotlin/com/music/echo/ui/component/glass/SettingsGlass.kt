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
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * True inside the Settings surface. Settings asks for more glow than the rest of the app - a live
 * background and a lit rim on every tile - and this keeps that appetite from leaking to Home or to
 * the navigation bars, which share the same glass primitives.
 */
val LocalSettingsGlass = staticCompositionLocalOf { false }

/**
 * The Settings background: three coloured washes that orbit and fade through each other so the
 * colours mix continuously, rather than a static two-tone glow.
 *
 * This is the one place in the app where motion is allowed to run at rest, because he asked for it
 * here specifically. It is still built to be cheap: one cached set of brushes, the whole animation
 * read in the draw phase, and nothing that recomposes or relayouts. Under reduced motion the washes
 * park in their resting positions.
 */
@Composable
fun SettingsAmbientGlow(modifier: Modifier = Modifier) {
  val motion = rememberGlassMotion()
  val scheme = MaterialTheme.colorScheme
  val warm = scheme.primaryContainer
  val cool = scheme.tertiaryContainer
  val accent = scheme.secondaryContainer

  // One of the washes is the current track's own colour. It is read from the artwork the player
  // already holds, extracted once per track off the main thread, and faded rather than snapped.
  // Read in the draw phase, so a colour change never recomposes the glow.
  val context = LocalContext.current
  val playerConnection = LocalPlayerConnection.current
  val metadataState = playerConnection?.mediaMetadata?.collectAsState(initial = null)
  val mediaMetadata = metadataState?.value
  val artworkUrl = mediaMetadata?.thumbnailUrl
  var trackColor by remember { mutableStateOf<Color?>(null) }
  LaunchedEffect(artworkUrl) {
    if (artworkUrl.isNullOrBlank()) {
      trackColor = null
      return@LaunchedEffect
    }
    val extracted =
      withContext(Dispatchers.IO) {
        runCatching {
            val request =
              ImageRequest.Builder(context)
                .data(artworkUrl)
                .size(96, 96)
                .allowHardware(false)
                .memoryCacheKey("settings_glow_${mediaMetadata?.id}")
                .build()
            val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@runCatching null
            val palette =
              Palette.from(bitmap).maximumColorCount(8).resizeBitmapArea(96 * 96).generate()
            val rgb =
              palette.dominantSwatch?.rgb
                ?: palette.getVibrantColor(palette.getMutedColor(Color.Transparent.toArgb()))
            if (rgb == Color.Transparent.toArgb()) null else Color(rgb)
          }
          .getOrNull()
      }
    trackColor = extracted
  }
  val songTint =
    animateColorAsState(
      targetValue = trackColor ?: warm,
      animationSpec = androidx.compose.animation.core.tween(durationMillis = 1200),
      label = "settingsSongTint",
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
          // Both animated values are read here, in the draw phase, so the mixing never recomposes.
          val t = if (motion.enabled) phase else 0.35f
          val level = if (motion.enabled) breathe else 0.5f
          val twoPi = (2.0 * Math.PI).toFloat()
          fun wash(color: Color, alpha: Float, orbit: Float, cx: Float, cy: Float, reach: Float) {
            val angle = twoPi * (t + orbit)
            val center =
              Offset(
                x = size.width * cx + cos(angle) * size.width * 0.16f,
                y = size.height * cy + sin(angle) * size.height * 0.10f,
              )
            val brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    color.copy(alpha = alpha * (0.75f + 0.25f * level)),
                    color.copy(alpha = alpha * 0.35f),
                    Color.Transparent,
                  ),
                center = center,
                radius = radius * reach,
              )
            drawRect(brush = brush)
          }
          // Three washes at different orbits and speeds of fade, so the colours pass through each
          // other instead of the whole layer pulsing as one.
          wash(songTint.value, 0.55f, 0f, 0.22f, 0.12f, 1.00f)
          wash(cool, 0.46f, 0.33f, 0.86f, 0.22f, 0.92f)
          wash(accent, 0.38f, 0.66f, 0.55f, 0.78f, 0.86f)
        }
      }
  )
}

package echo.music.iad1tya.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Soft-glass treatment for Home tiles: a translucent theme surface over the ambient glow behind the
 * feed, a faint diagonal tint shift so the surface reads as glass instead of a flat fill, and a
 * hairline highlight border that keeps the tile edge visible in both themes.
 *
 * This intentionally does not sample/blur the backdrop (unlike the opt-in liquid-glass player/nav
 * surfaces in [GlassEffectConfig]): Home is a scrolling list of many tiles, and per-tile backdrop
 * blur is expensive. Translucency over the existing radial glow gives the same soft look cheaply,
 * and every alpha here is theme-derived so text contrast stays safe in light and dark themes.
 */

/** Translucent container color for a glass tile/card. Alpha is kept high enough for readable text. */
@Composable
fun softGlassContainerColor(alpha: Float = 0.62f): Color =
  MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha.coerceIn(0f, 1f))

/** Hairline border color that catches light on a glass tile without drawing a hard outline. */
@Composable
fun softGlassBorderColor(): Color {
  val scheme = MaterialTheme.colorScheme
  val isLight = scheme.surface.luminance() > 0.5f
  return if (isLight) {
    scheme.outlineVariant.copy(alpha = 0.55f)
  } else {
    scheme.onSurface.copy(alpha = 0.16f)
  }
}

/** Diagonal glass tint: bright surface at the top-left easing into a faint primaryContainer glow. */
@Composable
fun softGlassBrush(containerAlpha: Float = 0.58f): Brush {
  val scheme = MaterialTheme.colorScheme
  val alpha = containerAlpha.coerceIn(0f, 1f)
  return Brush.linearGradient(
    colors =
      listOf(
        scheme.surfaceContainerHigh.copy(alpha = (alpha + 0.14f).coerceAtMost(1f)),
        scheme.surfaceVariant.copy(alpha = alpha),
        scheme.primaryContainer.copy(alpha = 0.18f),
      ),
  )
}

/**
 * Applies the soft-glass surface (clip + tinted gradient + highlight border) to [this]. Callers keep
 * their own click handling after this modifier; no extra layout size is added.
 */
@Composable
fun Modifier.softGlass(
  shape: Shape,
  containerAlpha: Float = 0.58f,
): Modifier {
  val brush = softGlassBrush(containerAlpha)
  val borderColor = softGlassBorderColor()
  return this.clip(shape).background(brush, shape).border(1.dp, borderColor, shape)
}

/** Border-only variant for tiles whose surface is artwork (thumbnails, speed-dial covers). */
@Composable
fun Modifier.softGlassBorder(shape: Shape): Modifier =
  this.border(1.dp, softGlassBorderColor(), shape)

/** Top sheen laid over artwork tiles: a soft band of light that fades out before the text zone. */
@Composable
fun softGlassSheenBrush(alpha: Float = 0.14f): Brush =
  Brush.verticalGradient(
    colorStops =
      arrayOf(
        0f to Color.White.copy(alpha = alpha.coerceIn(0f, 1f)),
        0.45f to Color.Transparent,
      ),
  )

/** Non-interactive sheen overlay; place as the first overlay child above a tile's artwork. */
@Composable
fun SoftGlassSheen(modifier: Modifier = Modifier, alpha: Float = 0.14f) {
  Box(modifier = modifier.fillMaxSize().background(softGlassSheenBrush(alpha)))
}

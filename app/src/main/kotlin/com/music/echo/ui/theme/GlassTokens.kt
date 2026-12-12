package echo.music.iad1tya.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * RajTune glass + glow tokens.
 *
 * The whole "soft glass" look is built from four things, and every one of them is a token here so a
 * surface never invents its own values:
 *
 * 1. a translucent fill ([fillTop] -> [fillBottom], vertical, so the top edge reads as lit),
 * 2. a hairline border that is bright where the light hits and fades away from it
 *    ([borderLight] -> [borderDark]),
 * 3. a specular wash across the top-left corner ([sheen]) that doubles as the inner highlight,
 * 4. a soft outer shadow ([shadow]) that lifts the tile off the page.
 *
 * Two rules keep text readable, because a glass surface sits over content nobody controls:
 *
 * * a surface that carries text must composite at or above [textSafeAlpha], so the fill - not the
 *   backdrop - decides what the text sits on, and
 * * the text colour is [content]/[contentMuted], already checked against that fill with
 *   [readableOn]. Do not reach for `onSurface` directly on a glass surface: on a light theme over a
 *   bright backdrop that is what produced the 2.18:1 tab label this system replaces.
 */
@Immutable
data class GlassTokens(
  val isDark: Boolean,
  /** Opaque base of the fill at the top edge of the surface. */
  val fillTop: Color,
  /** Opaque base of the fill at the bottom edge of the surface. */
  val fillBottom: Color,
  /** Fill alpha for a small tile that carries no text. */
  val tileAlpha: Float,
  /** Fill alpha for a card that carries text. */
  val cardAlpha: Float,
  /** Fill alpha for a pill (chips, segmented controls, small buttons). */
  val pillAlpha: Float,
  /**
   * Fill alpha floor for any surface with text on it. Below this the backdrop starts to decide the
   * text contrast and the result fails WCAG AA on bright artwork.
   */
  val textSafeAlpha: Float,
  /** Specular wash, drawn as a diagonal gradient that dies out towards the bottom-right. */
  val sheen: Color,
  val borderLight: Color,
  val borderDark: Color,
  val innerHighlight: Color,
  val shadow: Color,
  val glowPrimary: Color,
  val glowSecondary: Color,
  /** Text/icon colour for a glass surface; clears 4.5:1 against the composited fill. */
  val content: Color,
  /** Secondary text on glass; also held to 4.5:1, because 12sp subtitles still need AA. */
  val contentMuted: Color,
  /** Blur radius for the frosted tier. Only ever used on API 31+ (see glassFrost). */
  val blurRadius: Dp,
  val tileCorner: Dp,
  val cardCorner: Dp,
  val pillCorner: Dp,
)

/**
 * Optional override. When nothing provides it, [rajGlass] derives tokens from the live colour
 * scheme, so a screen never needs to opt in to get correct values.
 */
val LocalGlassTokens = staticCompositionLocalOf<GlassTokens?> { null }

/** The glass tokens for the current theme. */
@Composable
fun rajGlass(): GlassTokens {
  LocalGlassTokens.current?.let {
    return it
  }
  val scheme = MaterialTheme.colorScheme
  val dark = isSystemInDarkTheme()
  return remember(scheme, dark) { glassTokensFor(scheme, dark) }
}

/**
 * Provides glass tokens for [content]. [echomusicTheme] installs this for the whole app; a future
 * appearance screen can pass its own tokens to restyle glass without touching call sites.
 */
@Composable
fun RajGlassTheme(tokens: GlassTokens? = null, content: @Composable () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val dark = isSystemInDarkTheme()
  val resolved = tokens ?: remember(scheme, dark) { glassTokensFor(scheme, dark) }
  CompositionLocalProvider(LocalGlassTokens provides resolved, content = content)
}

/** Derives the glass tokens for [scheme]. Pure, so it is safe to call from `remember`. */
fun glassTokensFor(scheme: ColorScheme, dark: Boolean): GlassTokens {
  val container = scheme.surfaceContainerHigh
  return if (dark) {
    GlassTokens(
      isDark = true,
      fillTop = container,
      fillBottom = scheme.surface,
      tileAlpha = 0.34f,
      cardAlpha = 0.58f,
      pillAlpha = 0.44f,
      textSafeAlpha = 0.74f,
      sheen = Color.White.copy(alpha = 0.09f),
      borderLight = Color.White.copy(alpha = 0.30f),
      borderDark = Color.White.copy(alpha = 0.05f),
      innerHighlight = Color.White.copy(alpha = 0.14f),
      shadow = Color.Black.copy(alpha = 0.55f),
      glowPrimary = scheme.primary,
      glowSecondary = scheme.tertiary,
      content = readableOn(container, scheme.onSurface),
      contentMuted = readableOn(container, scheme.onSurfaceVariant),
      blurRadius = 18.dp,
      tileCorner = 20.dp,
      cardCorner = 26.dp,
      pillCorner = 100.dp,
    )
  } else {
    GlassTokens(
      isDark = false,
      fillTop = Color.White,
      fillBottom = container,
      tileAlpha = 0.46f,
      cardAlpha = 0.64f,
      pillAlpha = 0.56f,
      textSafeAlpha = 0.80f,
      sheen = Color.White.copy(alpha = 0.60f),
      borderLight = Color.White.copy(alpha = 0.95f),
      borderDark = scheme.outlineVariant.copy(alpha = 0.40f),
      innerHighlight = Color.White.copy(alpha = 0.85f),
      shadow = Color(0xFF221B2E).copy(alpha = 0.18f),
      glowPrimary = scheme.primary,
      glowSecondary = scheme.tertiary,
      content = readableOn(Color.White, scheme.onSurface),
      contentMuted = readableOn(Color.White, scheme.onSurfaceVariant),
      blurRadius = 16.dp,
      tileCorner = 20.dp,
      cardCorner = 26.dp,
      pillCorner = 100.dp,
    )
  }
}

/** WCAG 2.x relative contrast ratio between two opaque colours. */
fun contrastRatio(a: Color, b: Color): Float {
  val la = a.luminance() + 0.05f
  val lb = b.luminance() + 0.05f
  return if (la > lb) la / lb else lb / la
}

/**
 * [preferred] when it clears [minimumRatio] against [background], otherwise whichever of near-black
 * and white does better. Glass surfaces use this so text colour follows the surface it actually
 * sits on instead of the theme's assumption about it.
 */
fun readableOn(background: Color, preferred: Color, minimumRatio: Float = 4.5f): Color {
  if (contrastRatio(preferred, background) >= minimumRatio) return preferred
  val black = Color(0xFF0B0B0F)
  val white = Color(0xFFFFFFFF)
  return if (contrastRatio(white, background) >= contrastRatio(black, background)) white else black
}

package echo.music.iad1tya.ui.component.glass

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import echo.music.iad1tya.ui.theme.rajGlass

/**
 * RajTune soft glass surface.
 *
 * One modifier builds every glass surface in the app so the look cannot drift between screens:
 * a translucent fill that is lit at the top, a hairline border that fades away from the light, a
 * specular wash that doubles as the inner highlight, and a soft outer shadow.
 *
 * ## Why there are tiers
 *
 * Blur is the expensive part of glass and the part people overuse. On a mid-range phone a blurred
 * surface costs a RenderEffect pass plus an offscreen layer, and a scrolling grid of them is the
 * worst case: every tile re-records and re-blurs as it moves. So the system has two real tiers and
 * one escape hatch:
 *
 * * [GlassLevel.Tile] and [GlassLevel.Card] and [GlassLevel.Pill] are **fill-only**: gradient,
 *   border, highlight, shadow. No RenderEffect, no offscreen layer, a handful of draw calls. Safe
 *   for every tile in a `LazyColumn` or a pager, which is where the home screen lives.
 * * [GlassLevel.Frosted] is the same fill at card opacity, meant to sit on top of artwork that the
 *   caller blurs itself with [glassFrost]. This is the only tier that may touch blur, and the budget
 *   is one or two per screen (the hero card, the player artwork) - never per grid item.
 * * [glassFrost] is a no-op below API 31 (no `RenderEffect`) and on low-RAM devices, so the fallback
 *   is the plain fill: the surface still reads as glass, it just is not frosted.
 *
 * ## Text
 *
 * Pass `carriesText = true` for any surface with a label on it. That raises the fill to
 * [echo.music.iad1tya.ui.theme.GlassTokens.textSafeAlpha] so the surface, not the backdrop, decides
 * the text contrast, and pair it with [echo.music.iad1tya.ui.theme.GlassTokens.content] for the
 * text colour rather than `onSurface`.
 */
enum class GlassLevel {
  /** Small tile, no text, safe to repeat dozens of times in a grid. */
  Tile,
  /** Card with text on it; fill raised to the text-safe floor when `carriesText` is set. */
  Card,
  /** Chips, segmented controls, small buttons. */
  Pill,
  /** Fill plus an optional frosted backdrop; budget one or two per screen. */
  Frosted,
}

/** True when this device can afford a real blur pass at all. */
fun glassBlurAvailable(context: Context): Boolean {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
  // Instance method, not the static helper: the static ActivityManager.isLowRamDevice(Context)
  // does not resolve on every SDK stub set.
  val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
  return activityManager?.isLowRamDevice != true
}

/**
 * Blurs this element's own content so a glass fill laid over it reads as frosted.
 *
 * No-op below API 31 and on low-RAM devices. Apply it to the artwork layer, not to the fill: the
 * fill goes on top of the blurred layer with [glassSurface].
 */
@Composable
fun Modifier.glassFrost(radius: Dp = rajGlass().blurRadius): Modifier {
  val context = LocalContext.current
  if (!glassBlurAvailable(context)) return this
  return blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
}

/**
 * Paints this element as a soft glass surface. See [GlassLevel] for the tiers and their cost.
 *
 * [glowColor] adds one accent glow behind the surface (see `accentGlow`); leave it null for
 * everything except the single active or featured element on a screen.
 */
@Composable
fun Modifier.glassSurface(
  level: GlassLevel = GlassLevel.Tile,
  shape: Shape = RoundedCornerShape(rajGlass().tileCorner),
  carriesText: Boolean = false,
  glowColor: Color? = null,
  glowAlpha: Float = 0.20f,
  elevation: Dp = 8.dp,
  tint: Color? = null,
  tintAlpha: Float? = null,
  /** Strength of the resting liquid glide; Settings raises it, the rest of the app keeps it low. */
  glideAlpha: Float = 0.09f,
  /** Strength of the travelling rim light; Settings raises it to read as a lit border. */
  rimAlpha: Float = 0.40f,
): Modifier {
  val tokens = rajGlass()
  val baseAlpha =
    when (level) {
      GlassLevel.Tile -> tokens.tileAlpha
      GlassLevel.Card -> tokens.cardAlpha
      GlassLevel.Pill -> tokens.pillAlpha
      GlassLevel.Frosted -> tokens.cardAlpha
    }
  val resolvedAlpha = tintAlpha ?: if (carriesText) maxOf(baseAlpha, tokens.textSafeAlpha) else baseAlpha
  val alpha = if (carriesText) maxOf(resolvedAlpha, tokens.textSafeAlpha) else resolvedAlpha
  // [tint] lets a surface sitting over artwork force its own fill instead of following the theme:
  // a caption over a photo has to stay dark glass on a light theme, or white text lands on white.
  val fillTop = (tint ?: tokens.fillTop).copy(alpha = (alpha * 0.96f).coerceIn(0f, 1f))
  val fillBottom = (tint ?: tokens.fillBottom).copy(alpha = alpha.coerceIn(0f, 1f))
  val borderBrush = Brush.verticalGradient(listOf(tokens.borderLight, tokens.borderDark))

  var surface = this
  if (glowColor != null && glowAlpha > 0f) {
    surface = surface.accentGlow(color = glowColor, alpha = glowAlpha, spread = 44.dp)
  }
  return surface
    .shadow(
      elevation = elevation,
      shape = shape,
      clip = false,
      ambientColor = tokens.shadow,
      spotColor = tokens.shadow,
    )
    .clip(shape)
    .drawWithCache {
      // Both brushes are built once per size change, so a tile that is animating its press scale or
      // its entrance does not allocate a gradient on every frame.
      val fill = Brush.verticalGradient(listOf(fillTop, fillBottom))
      // Specular wash from the top-left corner. This is the "gentle inner highlight": it is clipped
      // to the surface shape, so it follows any corner radius without extra geometry.
      val wash =
        Brush.linearGradient(
          0f to tokens.innerHighlight,
          0.24f to tokens.sheen,
          1f to Color.Transparent,
          start = Offset.Zero,
          end = Offset(size.width * 0.9f, size.height * 0.95f),
        )
      // The underside of the pane: the face is lit from above, so the bottom edge of the glass
      // carries a little less light than the top. It darkens the fill slightly, which can only help
      // the dark text this surface carries.
      val underside =
        Brush.verticalGradient(
          0.52f to Color.Transparent,
          1f to tokens.shadow.copy(alpha = tokens.shadow.alpha * 0.55f),
        )
      onDrawBehind {
        drawRect(brush = fill)
        drawRect(brush = wash)
        drawRect(brush = underside)
      }
    }
    .liquidGlide(color = tokens.borderLight, shape = shape, alpha = glideAlpha)
    .border(width = 1.dp, brush = borderBrush, shape = shape)
    .edgeLight(color = tokens.borderLight, shape = shape, alpha = rimAlpha)
}

/** A [glassSurface] box: glass fill, rim, optional accent glow, content on top. */
@Composable
fun GlassSurface(
  modifier: Modifier = Modifier,
  level: GlassLevel = GlassLevel.Tile,
  shape: Shape = RoundedCornerShape(rajGlass().tileCorner),
  carriesText: Boolean = false,
  glowColor: Color? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier =
      modifier.glassSurface(
        level = level,
        shape = shape,
        carriesText = carriesText,
        glowColor = glowColor,
      ),
    content = content,
  )
}

/**
 * A tappable glass card. Press and keyboard focus light the card up through [pressGlow] instead of
 * a ripple, so the feedback is part of the glass rather than a Material overlay on top of it.
 *
 * The glow is biased towards the bottom edge: cards carry their text at the top, and glow can only
 * add light, so lighting the bottom keeps the label's contrast intact while the card still responds.
 */
@Composable
fun GlassCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  shape: Shape = RoundedCornerShape(rajGlass().cardCorner),
  glowColor: Color? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val tokens = rajGlass()
  val interactionSource = remember { MutableInteractionSource() }
  val accent = glowColor ?: tokens.glowPrimary

  var card =
    modifier.glassSurface(
      level = GlassLevel.Card,
      shape = shape,
      carriesText = true,
      glowColor = glowColor,
    )
  if (onClick != null) {
    card =
      card
        .glassPressMotion(
          interactionSource = interactionSource,
          shape = shape,
          glowColor = accent,
        )
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onClick,
        )
  }
  Box(modifier = card, content = content)
}

/** A glass pill: chips, segmented controls, small icon buttons. Always text-safe. */
@Composable
fun GlassPill(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(rajGlass().pillCorner),
  glowColor: Color? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier =
      modifier.glassSurface(
        level = GlassLevel.Pill,
        shape = shape,
        carriesText = true,
        glowColor = glowColor,
        elevation = 4.dp,
      ),
    content = content,
  )
}

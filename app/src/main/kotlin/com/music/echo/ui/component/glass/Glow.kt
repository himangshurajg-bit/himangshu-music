package echo.music.iad1tya.ui.component.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Glow, the second half of the RajTune glass look.
 *
 * Glow is additive light: it can only raise luminance, never lower it. That is why this file is
 * deliberately small and why the rule for using it is a budget, not a style choice:
 *
 * * **One accent glow per screen.** [accentGlow] is the single moving light source - the active
 *   tile, the hero card, the player artwork. Twelve glows in a grid do not read as twelve lit
 *   objects, they read as a muddy wash, and each one costs a gradient fill on every frame.
 * * **Never under text.** Because glow only adds light, any glow behind a text block drops its
 *   contrast. [accentGlow] is drawn outside the surface bounds ([spread] pushes it past the edges)
 *   precisely so it lights the space *around* a tile rather than the tile's own content.
 * * **Screen-wide ambient light is drawn once.** [GlassAmbientGlow] is one static layer behind the
 *   whole feed, not a layer per item.
 */

/**
 * A soft radial spill of [color] behind this element, reaching [spread] past its edges.
 *
 * Draws in a single radial gradient rect that is larger than the element, so the light escapes the
 * element's bounds and lights the page around it. That is both the intended look and the reason the
 * glow never sits under the element's own text.
 */
@Composable
fun Modifier.accentGlow(
  color: Color,
  alpha: Float = 0.22f,
  spread: Dp = 56.dp,
  center: Offset = Offset(0.5f, 0.5f),
): Modifier {
  val spreadPx = with(LocalDensity.current) { spread.toPx() }
  if (alpha <= 0f) return this
  return drawBehind {
    val width = size.width + spreadPx * 2f
    val height = size.height + spreadPx * 2f
    drawRect(
      brush =
        Brush.radialGradient(
          colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.30f), Color.Transparent),
          center = Offset(width * center.x, height * center.y),
          radius = maxOf(width, height) * 0.5f,
        ),
      topLeft = Offset(-spreadPx, -spreadPx),
      size = Size(width, height),
    )
  }
}

/**
 * The luminous hairline edge: a 1dp light stroke along [shape]'s outline, drawn *above* this
 * element's content so a rim is visible over artwork.
 *
 * The stroke is inset by half its width, so the full hairline lands inside the element and nothing
 * is clipped away when this is chained after `clip(shape)`.
 */
@Composable
fun Modifier.glassRim(
  color: Color,
  shape: Shape,
  alpha: Float = 0.62f,
  width: Dp = 1.4.dp,
): Modifier {
  if (alpha <= 0f) return this
  val strokePx = with(LocalDensity.current) { width.toPx() }
  return drawWithContent {
    drawContent()
    val inset = strokePx / 2f
    val outlineSize =
      Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
    // Build a path from the shape outline and stroke it, so a per-corner radius (a caption strip
    // rounded only at the bottom) is honoured exactly.
    val path = Path()
    when (val outline = shape.createOutline(outlineSize, layoutDirection, this)) {
      is Outline.Rectangle -> path.addRect(outline.rect)
      is Outline.Rounded -> path.addRoundRect(outline.roundRect)
      is Outline.Generic -> path.addPath(outline.path)
    }
    path.translate(Offset(inset, inset))
    drawPath(path = path, color = color.copy(alpha = alpha), style = Stroke(width = strokePx))
  }
}

/**
 * Press and focus light for a glass control: a tight glow plus a bright rim that fade in over 160ms.
 *
 * Both the glow and the rim scale with the same animated level, so the control reads as one object
 * catching light rather than two effects firing independently. Keyboard focus gets the same
 * treatment at a lower level so focus is visible without shouting.
 */
@Composable
fun Modifier.pressGlow(
  interactionSource: InteractionSource,
  color: Color,
  shape: Shape,
  glowAlpha: Float = 0.34f,
  rimAlpha: Float = 0.95f,
  center: Offset = Offset(0.5f, 0.85f),
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val focused by interactionSource.collectIsFocusedAsState()
  val level by
    animateFloatAsState(
      targetValue =
        when {
          pressed -> 1f
          focused -> 0.55f
          else -> 0f
        },
      animationSpec = tween(durationMillis = 160),
      label = "glassGlowLevel",
    )
  if (level <= 0.01f) return this
  return this
    .accentGlow(color = color, alpha = glowAlpha * level, spread = 24.dp, center = center)
    .clip(shape)
    .glassRim(color = color, shape = shape, alpha = rimAlpha * level)
}

/**
 * The one screen-wide light source: two static radial washes behind the feed.
 *
 * Drawn once for the whole screen and never animated. [primaryAlpha] and [secondaryAlpha] are kept
 * low on purpose - this layer sits under every glass tile, and a tile is translucent, so whatever
 * brightens here brightens the text on top of it.
 */
@Composable
fun GlassAmbientGlow(
  primary: Color,
  secondary: Color,
  modifier: Modifier = Modifier,
  primaryAlpha: Float = 0.20f,
  secondaryAlpha: Float = 0.12f,
) {
  Box(
    modifier =
      modifier.fillMaxSize().drawBehind {
        val radius = size.minDimension * 0.85f
        drawRect(
          brush =
            Brush.radialGradient(
              colors = listOf(primary.copy(alpha = primaryAlpha), Color.Transparent),
              center = Offset(size.width * 0.20f, size.height * 0.04f),
              radius = radius,
            )
        )
        drawRect(
          brush =
            Brush.radialGradient(
              colors = listOf(secondary.copy(alpha = secondaryAlpha), Color.Transparent),
              center = Offset(size.width * 0.92f, size.height * 0.12f),
              radius = radius * 0.86f,
            )
        )
      }
  )
}

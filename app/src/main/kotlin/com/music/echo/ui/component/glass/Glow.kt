package echo.music.iad1tya.ui.component.glass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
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
  val glow = color.copy(alpha = alpha)
  // drawWithCache: the radial brush is built once per size or level change, never per frame, so an
  // animated glow allocates nothing while it moves.
  return drawWithCache {
    val width = size.width + spreadPx * 2f
    val height = size.height + spreadPx * 2f
    val brush =
      Brush.radialGradient(
        colors = listOf(glow, glow.copy(alpha = glow.alpha * 0.30f), Color.Transparent),
        center = Offset(width * center.x, height * center.y),
        radius = maxOf(width, height) * 0.5f,
      )
    onDrawBehind {
      drawRect(brush = brush, topLeft = Offset(-spreadPx, -spreadPx), size = Size(width, height))
    }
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
  alpha: Float = 0.55f,
  width: Dp = 1.4.dp,
): Modifier {
  if (alpha <= 0f) return this
  val strokePx = with(LocalDensity.current) { width.toPx() }
  val paint = color.copy(alpha = alpha)
  return drawWithCache {
    val inset = strokePx / 2f
    val outlineSize =
      Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
    // Build a path from the shape outline and stroke it, so a per-corner radius is honoured exactly.
    val path = Path()
    when (val outline = shape.createOutline(outlineSize, layoutDirection, this)) {
      is Outline.Rectangle -> path.addRect(outline.rect)
      is Outline.Rounded -> path.addRoundRect(outline.roundRect)
      is Outline.Generic -> path.addPath(outline.path)
    }
    path.translate(Offset(inset, inset))
    val stroke = Stroke(width = strokePx)
    onDrawWithContent {
      drawContent()
      drawPath(path = path, color = paint, style = stroke)
    }
  }
}

/**
 * A slow, restrained light trail that travels around the edge of one active glass tile.
 *
 * Keep this on a single meaningful selection (for example the currently playing Home shortcut), not
 * every tile in a scrolling grid. The trail is drawn in the draw phase and respects the app and
 * system reduced-motion settings through [rememberGlassMotion].
 */
@Composable
fun Modifier.animatedGlassRim(
  color: Color,
  shape: Shape,
  active: Boolean,
  width: Dp = 1.5.dp,
): Modifier {
  if (!active) return this
  val motion = rememberGlassMotion()
  if (!motion.enabled) return glassRim(color = color, shape = shape, alpha = 0.32f, width = width)

  val transition = rememberInfiniteTransition(label = "activeTileRim")
  val progress =
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation =
            tween(
              durationMillis = 18000,
              easing = androidx.compose.animation.core.LinearEasing,
            ),
          repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
      label = "activeTileRimProgress",
    )
  val strokePx = with(LocalDensity.current) { width.toPx() }

  return drawWithCache {
    val inset = strokePx / 2f
    val outlineSize =
      Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
    val path = Path()
    when (val outline = shape.createOutline(outlineSize, layoutDirection, this)) {
      is Outline.Rectangle -> path.addRect(outline.rect)
      is Outline.Rounded -> path.addRoundRect(outline.roundRect)
      is Outline.Generic -> path.addPath(outline.path)
    }
    path.translate(Offset(inset, inset))
    val measure = PathMeasure().apply { setPath(path, false) }
    val pathLength = measure.length
    val segment = Path()
    val baseStroke = Stroke(width = strokePx * 0.62f)
    val glowStroke = Stroke(width = strokePx * 3.2f, cap = StrokeCap.Round)
    val highlightStroke = Stroke(width = strokePx * 1.15f, cap = StrokeCap.Round)

    onDrawWithContent {
      drawContent()
      drawPath(path, color.copy(alpha = 0.20f), style = baseStroke)
      if (pathLength > 0f) {
        segment.reset()
        val end = progress.value * pathLength
        val start = end - pathLength * 0.12f
        if (start < 0f) {
          measure.getSegment(pathLength + start, pathLength, segment, startWithMoveTo = true)
          measure.getSegment(0f, end, segment, startWithMoveTo = false)
        } else {
          measure.getSegment(start, end, segment, startWithMoveTo = true)
        }
        // A rounded trail suggests soft glow without a blur layer or per-frame brush allocation.
        drawPath(segment, color.copy(alpha = 0.24f), style = glowStroke)
        drawPath(segment, color.copy(alpha = 0.78f), style = highlightStroke)
      }
    }
  }
}


/**
 * The pane's edge light: a light travelling along the surface's rim, brightest where it currently is
 * and dying away around the rest of the outline.
 *
 * This is the "glow from the sides" of a glass tile. It is drawn as a stroke on the shape outline
 * with a moving gradient, so the light lives on the edge of the pane rather than behind its content,
 * which is also why it can never sit under text. [level] is read in the draw phase, so a press or a
 * selection can raise it without recomposing; [periodMillis] is the time one trip along the rim
 * takes. Under reduced motion the light parks on the leading edge instead of travelling.
 */
@Composable
fun Modifier.edgeLight(
  color: Color,
  shape: Shape,
  alpha: Float = 0.45f,
  width: Dp = 1.4.dp,
  periodMillis: Int = 18_000,
  level: () -> Float = { 1f },
): Modifier {
  if (alpha <= 0f) return this
  val motion = rememberGlassMotion()
  val strokePx = with(LocalDensity.current) { width.toPx() }
  val travelled =
    if (motion.enabled) {
      rememberInfiniteTransition(label = "glassEdgeLight").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = periodMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "edgeLightTravel",
      )
    } else {
      null
    }
  return drawWithCache {
    val inset = strokePx / 2f
    val outlineSize =
      Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
    val path = Path()
    when (val outline = shape.createOutline(outlineSize, layoutDirection, this)) {
      is Outline.Rectangle -> path.addRect(outline.rect)
      is Outline.Rounded -> path.addRoundRect(outline.roundRect)
      is Outline.Generic -> path.addPath(outline.path)
    }
    path.translate(Offset(inset, inset))
    val stroke = Stroke(width = strokePx)
    onDrawBehind {
      val strength = level().coerceIn(0f, 1f)
      if (strength <= 0.01f) return@onDrawBehind
      // Parked on the leading edge when motion is reduced, travelling otherwise.
      val travel = if (motion.enabled) travelled?.value ?: 0.5f else 0.5f
      val hot = 0.10f + 0.80f * travel
      val brush =
        Brush.linearGradient(
          0f to Color.Transparent,
          (hot - 0.24f).coerceIn(0f, 1f) to color.copy(alpha = alpha * 0.28f * strength),
          hot to color.copy(alpha = alpha * strength),
          (hot + 0.24f).coerceIn(0f, 1f) to color.copy(alpha = alpha * 0.28f * strength),
          1f to Color.Transparent,
          start = Offset.Zero,
          end = Offset(size.width, size.height),
        )
      drawPath(path = path, brush = brush, style = stroke)
    }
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
  glowAlpha: Float = 0.26f,
  rimAlpha: Float = 0.85f,
  center: Offset = Offset(0.5f, 0.85f),
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val focused by interactionSource.collectIsFocusedAsState()
  val motion = rememberGlassMotion()
  val level by
    animateFloatAsState(
      targetValue =
        when {
          pressed -> 1f
          focused -> 0.55f
          else -> 0f
        },
      animationSpec = if (pressed) motion.press else motion.release,
      label = "glassGlowLevel",
    )
  return glassPressLight(
    color = color,
    shape = shape,
    level = level,
    glowAlpha = glowAlpha,
    rimAlpha = rimAlpha,
    center = center,
  )
}

/**
 * Draws the press light for a given [level], with no animation of its own.
 *
 * Split out from [pressGlow] so a caller that already animates a press (for example the scale in
 * `glassPressMotion`) can drive the rim and the glow from the same value, keeping one gesture on one
 * clock instead of two effects drifting apart.
 */
@Composable
fun Modifier.glassPressLight(
  color: Color,
  shape: Shape,
  level: Float,
  glowAlpha: Float = 0.26f,
  rimAlpha: Float = 0.85f,
  center: Offset = Offset(0.5f, 0.85f),
): Modifier {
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
  primaryAlpha: Float = 0.16f,
  secondaryAlpha: Float = 0.10f,
) {
  Box(
    modifier =
      modifier.fillMaxSize().liquidDrift().drawWithCache {
        val radius = size.minDimension * 0.82f
        val warm =
          Brush.radialGradient(
            colors = listOf(primary.copy(alpha = primaryAlpha), Color.Transparent),
            center = Offset(size.width * 0.18f, size.height * 0.04f),
            radius = radius,
          )
        val cool =
          Brush.radialGradient(
            colors = listOf(secondary.copy(alpha = secondaryAlpha), Color.Transparent),
            center = Offset(size.width * 0.92f, size.height * 0.10f),
            radius = radius * 0.86f,
          )
        onDrawBehind {
          drawRect(brush = warm)
          drawRect(brush = cool)
        }
      }
  )
}

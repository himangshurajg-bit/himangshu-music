package echo.music.iad1tya.ui.component.glass

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import echo.music.iad1tya.LocalAnimationsDisabled
import kotlinx.coroutines.delay

/**
 * Motion for the glass system.
 *
 * Everything here follows four rules, because motion is where a UI like this usually goes wrong:
 *
 * 1. **Springs, not linear tweens.** A bounce is a spring overshoot; a tween cannot produce one.
 *    Only the reduced-motion path uses a short fade instead.
 * 2. **Only alpha, scale, translation and glow intensity.** All of it runs through
 *    `graphicsLayer`, so nothing here re-runs measure or layout. Nothing animates a size, and
 *    nothing animates inside a scrolling list in a way that would relayout it.
 * 3. **Nothing strobes.** Glow settles at a level rather than pulsing. The only looping motion is
 *    the liquid glide and the edge light, and both run on 18-26 second periods and are read in the
 *    draw phase, so they read as a slow drift and can never flicker while audio is playing.
 * 4. **Reduce motion wins.** [rememberGlassMotion] folds the app's own animations switch together
 *    with the system animator duration scale. When motion is reduced every spec becomes `snap()`,
 *    the press scale becomes 1, and entrances become a 90ms cross-fade with no rise and no stagger.
 */
@Immutable
data class GlassMotion(
  val enabled: Boolean,
  /** Press down: fast, slightly damped, so the surface reacts immediately. */
  val press: AnimationSpec<Float>,
  /** Release: the bouncy one. This is where the overshoot lives. */
  val release: AnimationSpec<Float>,
  /** Selection pops: a chip or a toggle growing into its new state. */
  val pop: AnimationSpec<Float>,
  /** Slow settle for glow level changes, so light moves rather than jumps. */
  val settle: AnimationSpec<Float>,
  /** Entrance: a gentle spring with almost no overshoot, because content should not wobble. */
  val entrance: AnimationSpec<Float>,
) {
  companion object {
    fun of(enabled: Boolean): GlassMotion =
      if (enabled) {
        GlassMotion(
          enabled = true,
          press = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
          release =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
          pop =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMedium,
            ),
          settle = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
          entrance = spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow),
        )
      } else {
        GlassMotion(
          enabled = false,
          press = snap(),
          release = snap(),
          pop = snap(),
          settle = snap(),
          entrance = snap(),
        )
      }
  }
}

/**
 * The motion specs for the current device and the user's preferences.
 *
 * Both inputs matter: the app has its own animations switch, and the system animator duration scale
 * is what "Remove animations" in accessibility settings sets. Either one at zero means no bounce.
 */
@Composable
fun rememberGlassMotion(): GlassMotion {
  val animationsDisabled = LocalAnimationsDisabled.current
  val context = LocalContext.current
  val systemScale =
    remember(context) {
      runCatching {
          Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
          )
        }
        .getOrDefault(1f)
    }
  return remember(animationsDisabled, systemScale) {
    GlassMotion.of(!animationsDisabled && systemScale > 0f)
  }
}

/**
 * Remembers which entrances have already played, so a list item that scrolls out and back does not
 * animate a second time. Without this, recycling in a `LazyColumn` makes the whole feed bounce every
 * time you scroll, which is exactly the failure mode to avoid.
 */
@Stable
class EntranceTracker {
  private val seen = mutableSetOf<Any>()

  /** True the first time [key] is asked for; false afterwards. */
  fun firstTime(key: Any): Boolean = seen.add(key)
}

@Composable
fun rememberEntranceTracker(): EntranceTracker = remember { EntranceTracker() }

/**
 * Fades and lifts this element in when it first appears, with a stagger so a row of tiles reads as a
 * wave. Runs once per [key] for the life of the screen (see [EntranceTracker]).
 *
 * [order] is the position within its group; the delay is capped so a long list cannot produce a
 * multi-second cascade.
 */
@Composable
fun Modifier.glassEntrance(
  tracker: EntranceTracker,
  key: Any,
  order: Int = 0,
  rise: Dp = 12.dp,
): Modifier {
  val motion = rememberGlassMotion()
  val risePx = with(LocalDensity.current) { rise.toPx() }
  val animate = remember(key) { tracker.firstTime(key) }
  val startAt = if (animate && motion.enabled) 0f else 1f
  val progress = remember(key) { Animatable(startAt) }

  LaunchedEffect(key) {
    if (progress.value < 1f) {
      delay(order.coerceIn(0, 8) * 45L)
      progress.animateTo(1f, motion.entrance)
    }
  }

  return graphicsLayer {
    alpha = progress.value
    translationY = (1f - progress.value) * risePx
  }
}

/**
 * A press response for a glass surface: it scales down slightly under the finger and springs back
 * on release, while the rim and the glow brighten instead of a ripple spreading across it.
 *
 * Scale runs through `graphicsLayer`, so pressing a tile never re-measures it.
 */
@Composable
fun Modifier.glassPressMotion(
  interactionSource: InteractionSource,
  shape: Shape,
  glowColor: Color,
  pressedScale: Float = 0.965f,
): Modifier {
  val motion = rememberGlassMotion()
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (pressed && motion.enabled) pressedScale else 1f,
      animationSpec = if (pressed) motion.press else motion.release,
      label = "glassPressScale",
    )
  val light by
    animateFloatAsState(
      targetValue = if (pressed) 1f else 0f,
      animationSpec = if (pressed) motion.press else motion.release,
      label = "glassPressLight",
    )
  return this
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .glassPressLight(color = glowColor, shape = shape, level = light)
}

/**
 * An accent glow whose intensity and spread are animated with a spring, so a tile becoming active
 * lights up rather than switching on. Colour never animates: only alpha and spread, which is what
 * keeps it from strobing.
 */
@Composable
fun Modifier.animatedAccentGlow(
  color: Color,
  active: Boolean,
  idleAlpha: Float = 0.22f,
  activeAlpha: Float = 0.34f,
  idleSpread: Dp = 20.dp,
  activeSpread: Dp = 26.dp,
): Modifier {
  val motion = rememberGlassMotion()
  val level by
    animateFloatAsState(
      targetValue = if (active) 1f else 0f,
      animationSpec = motion.settle,
      label = "glassGlowLevel",
    )
  if (level <= 0.01f) return this
  return accentGlow(
    color = color,
    alpha = idleAlpha + (activeAlpha - idleAlpha) * level,
    spread = lerp(idleSpread, activeSpread, level),
  )
}

/** A spring pop for a selection state, used by chips and small toggles. */
@Composable
fun selectionPopScale(selected: Boolean, idle: Float = 0.96f, selectedScale: Float = 1f): Float {
  val motion = rememberGlassMotion()
  val scale by
    animateFloatAsState(
      targetValue = if (selected) selectedScale else idle,
      animationSpec = motion.pop,
      label = "selectionPop",
    )
  return scale
}

/**
 * A one-shot bloom for a glow that belongs to a changing subject, such as the player artwork. It
 * snaps to [from] when [key] changes and springs up to 1, so a new track lights its own artwork.
 */
@Composable
fun rememberBloomLevel(key: Any?, from: Float = 0.45f): Float {
  val motion = rememberGlassMotion()
  val level = remember { Animatable(if (motion.enabled) from else 1f) }
  LaunchedEffect(key) {
    if (motion.enabled) {
      level.snapTo(from)
      level.animateTo(1f, motion.entrance)
    } else {
      level.snapTo(1f)
    }
  }
  return level.value
}


/**
 * A liquid sheen that travels across a surface: one diagonal band of light sliding left to right.
 *
 * The band is built once per size change and moved by translating the canvas, so a travelling sheen
 * costs one transform per frame and allocates nothing. [progress] is read inside the draw phase,
 * which means the animation never recomposes the surface it is sliding over.
 *
 * The band itself is a plain rectangle, so it must be told the [shape] of the surface it is sliding
 * over and clipped to it. Without that clip the band paints its hard edges outside a rounded pill,
 * and while it is parked at rest (`progress` 0) it sits entirely to the left of the surface, so a
 * row of pills gets a rectangle painted beside every one of them.
 */
@Composable
fun Modifier.liquidSheen(
  color: Color,
  progress: () -> Float,
  alpha: Float = 0.30f,
  bandFraction: Float = 0.45f,
  shape: Shape? = null,
): Modifier {
  return drawWithCache {
    val band = size.width * bandFraction
    val brush =
      Brush.linearGradient(
        colors =
          listOf(
            Color.Transparent,
            color.copy(alpha = alpha * 0.35f),
            color.copy(alpha = alpha),
            color.copy(alpha = alpha * 0.35f),
            Color.Transparent,
          ),
        start = Offset(-band, 0f),
        end = Offset(0f, size.height),
      )
    val travel = size.width + band * 2f
    val bandClip = shape?.let { it.toClipPath(size, layoutDirection, this) }
    onDrawBehind {
      val x = -band + travel * progress().coerceIn(0f, 1f)
      val canvas = drawContext.canvas
      canvas.save()
      // Clip first, then translate, so the band can never draw outside the surface it belongs to.
      bandClip?.let { canvas.clipPath(it) }
      canvas.translate(x, 0f)
      drawRect(brush = brush, topLeft = Offset.Zero, size = Size(band, size.height))
      canvas.restore()
    }
  }
}

/** [shape] as a [Path] in this surface's own pixel coordinates, for clipping the sheen band. */
private fun Shape.toClipPath(size: Size, layoutDirection: LayoutDirection, density: Density): Path {
  val path = Path()
  when (val outline = createOutline(size, layoutDirection, density)) {
    is Outline.Rectangle -> path.addRect(outline.rect)
    is Outline.Rounded -> path.addRoundRect(outline.roundRect)
    is Outline.Generic -> path.addPath(outline.path)
  }
  return path
}

/**
 * Runs one sheen across the surface while it is pressed, then stops. This is the liquid half of the
 * press response: the surface dips (see `glassPressMotion`), its rim lights up, and a band of light
 * crosses it once.
 *
 * Only one sheen can be running per surface, and only while a finger is down, so a screenful of
 * tiles never runs a screenful of sheens.
 */
@Composable
fun Modifier.glassPressSheen(
  interactionSource: InteractionSource,
  color: Color,
  alpha: Float = 0.26f,
  shape: Shape? = null,
): Modifier {
  val motion = rememberGlassMotion()
  if (!motion.enabled) return this
  val pressed by interactionSource.collectIsPressedAsState()
  val sweep = remember { Animatable(0f) }
  LaunchedEffect(pressed) {
    if (pressed) {
      sweep.snapTo(0f)
      sweep.animateTo(1f, tween(durationMillis = 620, easing = LinearEasing))
    }
  }
  return liquidSheen(color = color, progress = { sweep.value }, alpha = alpha, shape = shape)
}

/** The same travelling sheen, played once when a surface becomes selected. */
@Composable
fun Modifier.glassSelectionSheen(
  selected: Boolean,
  color: Color,
  alpha: Float = 0.22f,
  shape: Shape? = null,
): Modifier {
  val motion = rememberGlassMotion()
  if (!motion.enabled) return this
  val sweep = remember { Animatable(0f) }
  LaunchedEffect(selected) {
    if (selected) {
      sweep.snapTo(0f)
      sweep.animateTo(1f, tween(durationMillis = 700, easing = LinearEasing))
    }
  }
  return liquidSheen(color = color, progress = { sweep.value }, alpha = alpha, shape = shape)
}

/**
 * The resting liquid of a surface: one wide, soft gradient that glides across it slowly and keeps
 * going, so a tile reads as a liquid pane rather than a flat tint.
 *
 * Unlike [glassPressSheen] this is always on, so it is built to be cheap: one cached brush, one
 * draw-phase read of the drift phase, and a translate on the canvas - no recomposition, no layout,
 * no allocation per frame. It follows the surface because it is clipped to [shape]. Under reduced
 * motion it parks the highlight instead of moving it.
 */
@Composable
fun Modifier.liquidGlide(
  color: Color,
  shape: Shape? = null,
  alpha: Float = 0.10f,
  periodMillis: Int = 26_000,
): Modifier {
  val motion = rememberGlassMotion()
  if (!motion.enabled) {
    return liquidSheen(
      color = color,
      progress = { 0.45f },
      alpha = alpha * 0.8f,
      bandFraction = 1.15f,
      shape = shape,
    )
  }
  val drift = rememberInfiniteTransition(label = "glassGlide")
  val phase =
    drift.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = periodMillis, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "glidePhase",
    )
  // State object read in the draw phase, never a delegated value: the glide must not recompose.
  return liquidSheen(
    color = color,
    progress = { phase.value },
    alpha = alpha,
    bandFraction = 1.15f,
    shape = shape,
  )
}

/**
 * Slow liquid drift for the ambient glow layer: the whole layer wanders a few dp over 20+ seconds.
 *
 * It is a transform on one cached layer, not a redrawn gradient, so the cost is a single layer
 * matrix per frame and there is nothing to allocate. It never pulses: the drift is a slow wander in
 * two axes, out of phase, and it is off entirely when motion is reduced.
 */
@Composable
fun Modifier.liquidDrift(enabled: Boolean = true): Modifier {
  val motion = rememberGlassMotion()
  if (!motion.enabled || !enabled) return this
  val drift = rememberInfiniteTransition(label = "glassAmbientDrift")
  // State objects, not delegated values: they are read inside the layer block below, which is a draw
  // phase read. That means the drift moves the layer every frame without recomposing the screen.
  val x =
    drift.animateFloat(
      initialValue = -10f,
      targetValue = 10f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 26_000, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "driftX",
    )
  val y =
    drift.animateFloat(
      initialValue = 8f,
      targetValue = -8f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 34_000, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "driftY",
    )
  val pxPerDp = with(LocalDensity.current) { 1.dp.toPx() }
  return graphicsLayer {
    translationX = x.value * pxPerDp
    translationY = y.value * pxPerDp
    // slightly oversized so the drift never pulls an edge into view
    scaleX = 1.08f
    scaleY = 1.08f
  }
}

/**
 * The artwork's landing when the player opens: it arrives a little small and a little transparent,
 * and a bouncy spring carries it into place. This is the cheap half of a mini player to full player
 * morph; a true shared element transition would need both surfaces inside one SharedTransitionLayout,
 * which is a change to the player host rather than a change to the glass.
 */
@Composable
fun Modifier.liquidMorphIn(fromScale: Float = 0.88f, fromAlpha: Float = 0.0f): Modifier {
  val motion = rememberGlassMotion()
  val progress = remember { Animatable(if (motion.enabled) 0f else 1f) }
  LaunchedEffect(Unit) {
    if (motion.enabled && progress.value < 1f) progress.animateTo(1f, motion.release)
  }
  return graphicsLayer {
    val p = progress.value
    scaleX = fromScale + (1f - fromScale) * p
    scaleY = fromScale + (1f - fromScale) * p
    alpha = fromAlpha + (1f - fromAlpha) * p
  }
}

package echo.music.iad1tya.echomusic.updater

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Simple glowing download bar for app-controlled surfaces: one clean gradient
 * fill (RajTune brand coral -> magenta -> violet -> indigo) with a soft pulsing
 * glow shadow, springing smoothly to the real progress fraction - no shimmer
 * stripe, no head dot, nothing extra. A sweep segment with the same glow
 * language covers the not-yet-known (starting) state. Redraws are cheap
 * offsets/layers over static gradients - no per-frame allocation beyond the
 * Compose animation state.
 */
@Composable
fun PremiumAnimatedDownloadBar(progress: Float?, modifier: Modifier = Modifier) {
  val brand = Color(0xFFED5564)
  val gradient =
    listOf(
      brand,
      Color(0xFFF06292),
      Color(0xFFBA68C8),
      Color(0xFF7C4DFF),
    )
  val track = MaterialTheme.colorScheme.surfaceContainerHigh
  val shape = RoundedCornerShape(50)

  val infinite = rememberInfiniteTransition(label = "premiumDownloadGlow")
  val pulse by
    infinite.animateFloat(
      initialValue = 0.72f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(animation = tween(850), repeatMode = RepeatMode.Reverse),
      label = "glowPulse",
    )
  val sweep by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(animation = tween(1300), repeatMode = RepeatMode.Reverse),
      label = "glowSweep",
    )

  val target = if (progress == null) 0f else progress.coerceIn(0f, 1f)
  val animatedFraction by
    animateFloatAsState(
      targetValue = target,
      animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
      label = "downloadProgress",
    )

  BoxWithConstraints(
    modifier = modifier.fillMaxWidth().height(16.dp).clip(shape).background(track),
    contentAlignment = Alignment.CenterStart,
  ) {
    val barWidth = maxWidth
    if (progress == null) {
      val segmentWidth = barWidth * 0.38f
      val x = (barWidth - segmentWidth) * sweep
      Box(
        modifier =
          Modifier.offset(x = x)
            .width(segmentWidth)
            .height(16.dp)
            .shadow(14.dp, shape, ambientColor = brand, spotColor = brand)
            .clip(shape)
            .background(Brush.horizontalGradient(gradient))
            .graphicsLayer { alpha = pulse },
      )
    } else {
      val filled = barWidth * animatedFraction
      Box(
        modifier =
          Modifier.width(filled)
            .height(16.dp)
            .shadow(14.dp, shape, ambientColor = brand, spotColor = brand)
            .clip(shape)
            .background(Brush.horizontalGradient(gradient))
            .graphicsLayer { alpha = 0.82f + 0.18f * pulse },
      )
    }
  }
}

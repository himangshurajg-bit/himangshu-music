package echo.music.iad1tya.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import echo.music.iad1tya.ui.component.glass.edgeLight
import echo.music.iad1tya.ui.component.glass.glassPressMotion
import echo.music.iad1tya.ui.theme.rajGlass

/**
 * An icon action for a glass header: the icon springs under the finger, the rim lights up, and the
 * circle it sits in catches the same edge light as the pane behind it.
 *
 * It exists because the header's icons used to be plain [androidx.compose.material3.IconButton]s,
 * which draw a Material ripple over the glass. This keeps one gesture on one clock: the press drives
 * the scale, the glow and the rim together through [glassPressMotion], and nothing runs when the
 * screen is idle.
 */
@Composable
fun GlassIconAction(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  size: androidx.compose.ui.unit.Dp = 40.dp,
  content: @Composable () -> Unit,
) {
  val glass = rajGlass()
  val interactionSource = remember { MutableInteractionSource() }
  Box(
    modifier =
      modifier
        .size(size)
        .glassPressMotion(
          interactionSource = interactionSource,
          shape = CircleShape,
          glowColor = glass.glowPrimary,
        )
        .clip(CircleShape)
        .edgeLight(color = glass.borderLight, shape = CircleShape, alpha = 0.45f)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        ),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

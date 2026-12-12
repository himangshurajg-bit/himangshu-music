package echo.music.iad1tya.ui.component

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Subtle, low-cost press feedback for tappable surfaces. The press compresses slightly and leans
 * toward the touch point, then springs back with a small liquid-like overshoot. It observes pointer
 * input without consuming it, so existing click, long-press, swipe and playback gestures stay
 * intact.
 */
@Composable
fun Modifier.liquidBounceFeedback(enabled: Boolean = true): Modifier {
  val context = LocalContext.current
  val reduceMotion =
    remember(context) {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      ) == 0f
    }
  if (!enabled || reduceMotion) return this

  val press = remember { Animatable(0f) }
  val tilt = remember { Animatable(0f) }

  return this.graphicsLayer {
      val amount = press.value
      scaleX = 1f - amount * 0.025f
      scaleY = 1f - amount * 0.04f
      rotationZ = tilt.value
    }
    .pointerInput(press, tilt) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val width = size.width.coerceAtLeast(1).toFloat()
        val tiltTarget = (((down.position.x / width) - 0.5f) * -1.2f).coerceIn(-0.6f, 0.6f)

        coroutineScope {
          val pressIn = launch {
            press.animateTo(
              targetValue = 1f,
              animationSpec =
                spring(
                  stiffness = Spring.StiffnessMedium,
                  dampingRatio = Spring.DampingRatioNoBouncy,
                ),
            )
          }
          val tiltIn = launch {
            tilt.animateTo(
              targetValue = tiltTarget,
              animationSpec =
                spring(
                  stiffness = Spring.StiffnessMedium,
                  dampingRatio = Spring.DampingRatioNoBouncy,
                ),
            )
          }

          waitForUpOrCancellation(pass = PointerEventPass.Initial)
          pressIn.cancelAndJoin()
          tiltIn.cancelAndJoin()

          val pressOut = launch {
            press.animateTo(
              targetValue = 0f,
              animationSpec =
                spring(
                  stiffness = Spring.StiffnessMedium,
                  dampingRatio = Spring.DampingRatioLowBouncy,
                ),
            )
          }
          val tiltOut = launch {
            tilt.animateTo(
              targetValue = 0f,
              animationSpec =
                spring(
                  stiffness = Spring.StiffnessMedium,
                  dampingRatio = Spring.DampingRatioLowBouncy,
                ),
            )
          }
          pressOut.join()
          tiltOut.join()
        }
      }
    }
}

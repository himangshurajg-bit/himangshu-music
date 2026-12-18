package echo.music.iad1tya.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Live heavy winter snowfall drawn over the whole app.
 *
 * One shared [Canvas] at the app root: 156 flakes across far/mid/near depth layers, continuously
 * falling with wind sway, gusts and twinkle. Flake positions come from [WinterSnowfallMath], the
 * flake list is created once, and the frame time is read in the draw phase, so animating the snow
 * neither recomposes the app nor allocates per frame. The frame clock pauses below RESUMED and
 * accumulates only resumed deltas, so backgrounding neither burns frames nor makes snow jump.
 *
 * The canvas intentionally has no clickable or pointer-input modifiers: it is pure decoration and
 * never blocks taps, scrolling, sliders, dialogs or player controls underneath it. When [enabled]
 * is false the composable returns immediately and no frame clock runs, so the snow stops entirely.
 */
@Composable
fun WinterSnowfallOverlay(modifier: Modifier = Modifier, enabled: Boolean = true) {
  if (!enabled) return

  val flakes = remember { WinterSnowfallMath.flakes() }
  var frameTimeMs by remember { mutableLongStateOf(0L) }

  // Pause the frame clock while the owner is below RESUMED (app backgrounded): the snow must
  // not burn frames off-screen, and [frameTimeMs] accumulates only resumed frame deltas, so
  // returning to the app continues the snowfall where it left off instead of jumping ahead
  // by the whole backgrounded duration. Same observer pattern as Lyrics/SearchScreen.
  val lifecycleOwner = LocalLifecycleOwner.current
  var isResumed by
    remember(lifecycleOwner) {
      mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> isResumed = true
        Lifecycle.Event.ON_PAUSE -> isResumed = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(enabled, isResumed) {
    if (!isResumed) return@LaunchedEffect
    var lastFrameMs = -1L
    while (true) {
      withFrameMillis {
        if (lastFrameMs >= 0L && it >= lastFrameMs) {
          frameTimeMs += it - lastFrameMs
        }
        lastFrameMs = it
      }
    }
  }

  val snowCore = Color.White
  // Cool blue halo: keeps white flakes readable on light backgrounds without dimming them on dark.
  val snowHalo = Color(0xFF87A3C7)

  Canvas(modifier = modifier.fillMaxSize()) {
    val timeMs = frameTimeMs
    val timeSec = timeMs / 1000f
    val gust = WinterSnowfallMath.gustAt(timeSec)
    val minDim = minOf(size.width, size.height)
    if (minDim <= 0f || size.width <= 0f || size.height <= 0f) return@Canvas

    for (flake in flakes) {
      val radius = WinterSnowfallMath.radiusAt(flake, minDim)
      if (radius <= 0f) continue
      val x = WinterSnowfallMath.xAt(flake, size.width, size.height, timeMs, gust)
      val y = WinterSnowfallMath.yAt(flake, size.width, size.height, timeMs)
      val alpha = WinterSnowfallMath.alphaAt(flake, timeMs)
      val center = Offset(x, y)
      if (flake.layer == WinterSnowfallMath.LAYER_NEAR) {
        drawCircle(color = snowHalo, radius = radius * 2.6f, center = center, alpha = alpha * 0.10f)
      }
      drawCircle(color = snowHalo, radius = radius * 1.75f, center = center, alpha = alpha * 0.38f)
      drawCircle(color = snowCore, radius = radius, center = center, alpha = alpha)
    }
  }
}

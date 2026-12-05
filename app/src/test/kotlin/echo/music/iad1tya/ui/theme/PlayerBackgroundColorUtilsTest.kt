package echo.music.iad1tya.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class PlayerBackgroundColorUtilsTest {

    @Test
    fun ensureComfortableColor_clampsBrightness() {
        val black = PlayerBackgroundColorUtils.ensureComfortableColor(Color.Black)
        val white = PlayerBackgroundColorUtils.ensureComfortableColor(Color.White)
        // Black should be lifted, white should be darkened into comfortable range
        assertTrue(black.red + black.green + black.blue > 0f)
        assertTrue(white.red + white.green + white.blue < 3f)
    }

    @Test
    fun buildColoringStops_returnsFourStops() {
        val stops = PlayerBackgroundColorUtils.buildColoringStops(Color(0xFF8080FF))
        assertEquals(4, stops.size)
        assertArrayEquals(floatArrayOf(0f, 0.4f, 0.75f, 1f), stops.map { it.first }.toFloatArray(), 0.001f)
    }

    @Test
    fun emptyColors_buildBlurGradientStops_returnsTransparent() {
        val stops = PlayerBackgroundColorUtils.buildBlurGradientStops(emptyList())
        assertEquals(2, stops.size)
        assertEquals(Color.Transparent, stops[0].second)
    }
}

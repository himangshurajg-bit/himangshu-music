package echo.music.iad1tya

import echo.music.iad1tya.constants.PlayerBackgroundStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationPreferencesTest {

    @Test
    fun animationsDisabled_invertsPreference() {
        assertTrue(animationsDisabled(animationsEnabled = false))
        assertFalse(animationsDisabled(animationsEnabled = true))
    }

    @Test
    fun effectivePlayerBackground_disabledFallsBackGlowAnimatedToGradient() {
        assertEquals(
            PlayerBackgroundStyle.GRADIENT,
            effectivePlayerBackground(
                PlayerBackgroundStyle.GLOW_ANIMATED,
                animationsDisabledFlag = true,
            ),
        )
    }

    @Test
    fun effectivePlayerBackground_enabledKeepsGlowAnimated() {
        assertEquals(
            PlayerBackgroundStyle.GLOW_ANIMATED,
            effectivePlayerBackground(
                PlayerBackgroundStyle.GLOW_ANIMATED,
                animationsDisabledFlag = false,
            ),
        )
    }

    @Test
    fun effectivePlayerBackground_disabledLeavesOtherStyles() {
        assertEquals(
            PlayerBackgroundStyle.BLUR,
            effectivePlayerBackground(
                PlayerBackgroundStyle.BLUR,
                animationsDisabledFlag = true,
            ),
        )
    }
}

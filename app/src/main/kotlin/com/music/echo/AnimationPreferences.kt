/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package echo.music.iad1tya

import androidx.compose.runtime.compositionLocalOf
import echo.music.iad1tya.constants.PlayerBackgroundStyle

val LocalAnimationsDisabled = compositionLocalOf { false }

fun animationsDisabled(animationsEnabled: Boolean): Boolean = !animationsEnabled

fun effectivePlayerBackground(
    playerBackground: PlayerBackgroundStyle,
    animationsDisabledFlag: Boolean,
): PlayerBackgroundStyle =
    if (animationsDisabledFlag && playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
        PlayerBackgroundStyle.GRADIENT
    } else {
        playerBackground
    }


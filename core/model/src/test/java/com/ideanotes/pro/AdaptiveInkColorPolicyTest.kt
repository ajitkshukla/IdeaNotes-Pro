package com.ideanotes.pro

import com.ideanotes.pro.ink.AdaptiveInkColorPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for v3.1.7 [AdaptiveInkColorPolicy] stroke display contrast adaptation.
 */
class AdaptiveInkColorPolicyTest {

    @Test
    fun constants_matchExpectedWarmInkArgbValues() {
        assertEquals(0xFFF2EDE4L, AdaptiveInkColorPolicy.DARK_CANVAS_INK_ARGB)
        assertEquals(0xFF1A1C1EL, AdaptiveInkColorPolicy.LIGHT_CANVAS_INK_ARGB)
    }

    @Test
    fun darkNeutralInk_adaptsOnDarkCanvasAndStaysUnchangedOnLightCanvas() {
        val darkNeutrals = listOf(0xFF000000L, 0xFF1A1C1EL)

        for (color in darkNeutrals) {
            assertEquals(
                "Dark neutral 0x${color.toString(16)} should adapt to DARK_CANVAS_INK_ARGB on dark canvas",
                AdaptiveInkColorPolicy.DARK_CANVAS_INK_ARGB,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = true
                )
            )
            assertEquals(
                "Dark neutral 0x${color.toString(16)} should stay unchanged on light canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = false
                )
            )
        }
    }

    @Test
    fun lightNeutralInk_adaptsOnLightCanvasAndStaysUnchangedOnDarkCanvas() {
        val lightNeutrals = listOf(0xFFFFFFFFL, 0xFFF5EFE6L, 0xFFF2EDE4L)

        for (color in lightNeutrals) {
            assertEquals(
                "Light neutral 0x${color.toString(16)} should adapt to LIGHT_CANVAS_INK_ARGB on light canvas",
                AdaptiveInkColorPolicy.LIGHT_CANVAS_INK_ARGB,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = false
                )
            )
            assertEquals(
                "Light neutral 0x${color.toString(16)} should stay unchanged on dark canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = true
                )
            )
        }
    }

    @Test
    fun chromaticColors_remainUnchangedOnBothLightAndDarkCanvases() {
        val chromaticColors = listOf(
            0xFF1565C0L, // blue
            0xFFC62828L, // red
            0xFF2E7D32L, // green
            0xFFFFD54FL  // yellow
        )

        for (color in chromaticColors) {
            assertEquals(
                "Chromatic color 0x${color.toString(16)} should stay unchanged on light canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = false
                )
            )
            assertEquals(
                "Chromatic color 0x${color.toString(16)} should stay unchanged on dark canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = true
                )
            )
        }
    }

    @Test
    fun highlighters_remainUnchangedOnBothLightAndDarkCanvasesEvenForNeutralColors() {
        val highlighterColors = listOf(
            0x66000000L,
            0x661A1C1EL,
            0x66FFFFFFL,
            0x66F2EDE4L,
            0x66FFD54FL
        )

        for (color in highlighterColors) {
            assertEquals(
                "Highlighter 0x${color.toString(16)} should stay unchanged on dark canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = true,
                    isHighlighter = true
                )
            )
            assertEquals(
                "Highlighter 0x${color.toString(16)} should stay unchanged on light canvas",
                color,
                AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                    storedColorArgb = color,
                    isDarkCanvas = false,
                    isHighlighter = true
                )
            )
        }
    }

    @Test
    fun remappedNeutralStrokes_preserveOriginalAlphaChannel() {
        // Dark neutral with partial alpha on dark canvas -> remaps RGB to 0xF2EDE4, preserves alpha
        assertEquals(
            0x80F2EDE4L,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x80000000L,
                isDarkCanvas = true
            )
        )
        assertEquals(
            0x33F2EDE4L,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x331A1C1EL,
                isDarkCanvas = true
            )
        )
        assertEquals(
            0x00F2EDE4L,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x00000000L,
                isDarkCanvas = true
            )
        )

        // Light neutral with partial alpha on light canvas -> remaps RGB to 0x1A1C1E, preserves alpha
        assertEquals(
            0x801A1C1EL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x80FFFFFFL,
                isDarkCanvas = false
            )
        )
        assertEquals(
            0x661A1C1EL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x66F5EFE6L,
                isDarkCanvas = false
            )
        )
        assertEquals(
            0x1A1A1C1EL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = 0x1AF2EDE4L,
                isDarkCanvas = false
            )
        )
    }

    @Test
    fun midGrayNeutralInk_staysUnchangedOnBothCanvases() {
        val midGray = 0xFF808080L
        assertEquals(
            midGray,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = midGray,
                isDarkCanvas = true
            )
        )
        assertEquals(
            midGray,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
                storedColorArgb = midGray,
                isDarkCanvas = false
            )
        )
    }
}

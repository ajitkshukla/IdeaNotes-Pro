package com.ideanotes.pro

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.EInkDisplayState
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.PaperLightColorScheme
import com.ideanotes.pro.ui.eInkColorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * Pure-JVM JUnit 4 unit tests for STORY-05 Material 3 surface container tokens,
 * WCAG AA error contrast compliance, and [EInkDisplayState] semantics.
 */
class Story05DesignTokensUnitTest {

    private fun Color.toArgbLong(): Long {
        val a = (alpha * 255f).roundToInt().coerceIn(0, 255).toLong()
        val r = (red * 255f).roundToInt().coerceIn(0, 255).toLong()
        val g = (green * 255f).roundToInt().coerceIn(0, 255).toLong()
        val b = (blue * 255f).roundToInt().coerceIn(0, 255).toLong()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun allColorSchemes(): List<Pair<String, ColorScheme>> {
        val core = listOf(
            "ObsidianDarkColorScheme" to ObsidianDarkColorScheme,
            "PaperLightColorScheme" to PaperLightColorScheme,
            "EInkColorScheme" to EInkColorScheme
        )
        val tones = EInkTone.entries.map { tone ->
            "eInkColorSchemeFor(${tone.name})" to eInkColorSchemeFor(tone)
        }
        return core + tones
    }

    @Test
    fun interactiveOutlinesAndAccentLabelsRemainVisibleAcrossSurfaces() {
        for ((name, scheme) in allColorSchemes()) {
            for (surface in listOf(scheme.surface, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)) {
                val background = surface.toArgbLong()
                val outline = EInkPalette.contrastRatio(scheme.outline.toArgbLong(), background)
                val accent = EInkPalette.contrastRatio(scheme.primary.toArgbLong(), background)
                assertTrue("$name control outline contrast $outline", outline >= 3.0)
                assertTrue("$name label contrast $accent", accent >= 4.5)
            }
        }
    }

    private fun assertErrorContrastWcagAa(label: String, scheme: ColorScheme) {
        val errorContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.onError.toArgbLong(),
            bgArgb = scheme.error.toArgbLong()
        )
        assertTrue(
            "$label onError/error contrast ($errorContrast) must meet WCAG AA (>= 4.5)",
            errorContrast >= 4.5
        )

        val errorContainerContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.onErrorContainer.toArgbLong(),
            bgArgb = scheme.errorContainer.toArgbLong()
        )
        assertTrue(
            "$label onErrorContainer/errorContainer contrast ($errorContainerContrast) must meet WCAG AA (>= 4.5)",
            errorContainerContrast >= 4.5
        )
    }

    @Test
    fun allColorSchemes_defineNonUnspecifiedSurfaceContainerAndErrorTokens() {
        for ((label, scheme) in allColorSchemes()) {
            val requiredTokens = listOf(
                "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                "surfaceContainerLow" to scheme.surfaceContainerLow,
                "surfaceContainer" to scheme.surfaceContainer,
                "surfaceContainerHigh" to scheme.surfaceContainerHigh,
                "surfaceContainerHighest" to scheme.surfaceContainerHighest,
                "error" to scheme.error,
                "onError" to scheme.onError,
                "errorContainer" to scheme.errorContainer,
                "onErrorContainer" to scheme.onErrorContainer
            )

            for ((tokenName, color) in requiredTokens) {
                assertNotEquals("$label.$tokenName must not be Color.Unspecified", Color.Unspecified, color)
            }

            assertNotEquals("$label error and onError must be distinct", scheme.error, scheme.onError)
            assertNotEquals(
                "$label errorContainer and onErrorContainer must be distinct",
                scheme.errorContainer,
                scheme.onErrorContainer
            )
            assertNotEquals(
                "$label surfaceContainerLowest and surfaceContainerHighest must be distinct",
                scheme.surfaceContainerLowest,
                scheme.surfaceContainerHighest
            )
        }
    }

    @Test
    fun surfaceContainerTiers_areDistinctAcrossSchemesAndElevationHierarchy() {
        val coreSchemes = listOf(
            "ObsidianDarkColorScheme" to ObsidianDarkColorScheme,
            "PaperLightColorScheme" to PaperLightColorScheme,
            "EInkColorScheme" to EInkColorScheme
        )

        for ((label, scheme) in coreSchemes) {
            val tiers = setOf(
                scheme.surfaceContainerLowest,
                scheme.surfaceContainerLow,
                scheme.surfaceContainer,
                scheme.surfaceContainerHigh,
                scheme.surfaceContainerHighest
            )
            assertEquals("$label must define 5 distinct surfaceContainer tiers", 5, tiers.size)
        }

        val coreSurfaceContainers = coreSchemes.map { it.second.surfaceContainer }.toSet()
        assertEquals(
            "ObsidianDark, PaperLight, and EInk must have distinct surfaceContainer colors",
            3,
            coreSurfaceContainers.size
        )

        val toneSurfaceContainers = mutableSetOf<Color>()
        for (tone in EInkTone.entries) {
            val scheme = eInkColorSchemeFor(tone)
            val progressiveTiers = setOf(
                scheme.surfaceContainerLow,
                scheme.surfaceContainer,
                scheme.surfaceContainerHigh,
                scheme.surfaceContainerHighest
            )
            assertEquals(
                "eInkColorSchemeFor(${tone.name}) must define distinct low/mid/high/highest container tiers",
                4,
                progressiveTiers.size
            )
            toneSurfaceContainers.add(scheme.surfaceContainer)
        }
        assertEquals(
            "Every EInkTone must produce a distinct surfaceContainer color",
            EInkTone.entries.size,
            toneSurfaceContainers.size
        )
    }

    @Test
    fun errorAndErrorContainerTokens_meetWcagAaContrastAcrossAllCoreSchemes() {
        assertErrorContrastWcagAa("ObsidianDarkColorScheme", ObsidianDarkColorScheme)
        assertErrorContrastWcagAa("PaperLightColorScheme", PaperLightColorScheme)
        assertErrorContrastWcagAa("EInkColorScheme", EInkColorScheme)
    }

    @Test
    fun errorAndErrorContainerTokens_meetWcagAaContrastAcrossAllEInkTones() {
        assertEquals(
            setOf(EInkTone.PAPER, EInkTone.WARM, EInkTone.AMBER),
            EInkTone.entries.toSet()
        )
        for (tone in EInkTone.entries) {
            assertErrorContrastWcagAa("eInkColorSchemeFor(${tone.name})", eInkColorSchemeFor(tone))
        }
    }

    @Test
    fun eInkDisplayState_defaultsAndCopySemantics_behaveCorrectly() {
        val defaults = EInkDisplayState()
        assertFalse("EInkDisplayState.eInkMode must default to false", defaults.eInkMode)
        assertEquals("EInkDisplayState.eInkTone must default to PAPER", EInkTone.PAPER, defaults.eInkTone)

        val enabledWarm = defaults.copy(eInkMode = true, eInkTone = EInkTone.WARM)
        assertTrue(enabledWarm.eInkMode)
        assertEquals(EInkTone.WARM, enabledWarm.eInkTone)
        // Original instance remains unchanged
        assertFalse(defaults.eInkMode)
        assertEquals(EInkTone.PAPER, defaults.eInkTone)

        val enabledAmber = enabledWarm.copy(eInkTone = EInkTone.AMBER)
        assertTrue(enabledAmber.eInkMode)
        assertEquals(EInkTone.AMBER, enabledAmber.eInkTone)
        assertNotEquals(enabledWarm, enabledAmber)

        val restored = enabledAmber.copy(eInkMode = false, eInkTone = EInkTone.PAPER)
        assertEquals(defaults, restored)
    }
}

package com.ideanotes.pro

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.PaperLightColorScheme
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.eInkColorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * Isolated module contract tests for `:core:designsystem`.
 */
class CoreDesignSystemModuleTest {

    private fun Color.toArgbLong(): Long {
        val a = (alpha * 255f).roundToInt().coerceIn(0, 255).toLong()
        val r = (red * 255f).roundToInt().coerceIn(0, 255).toLong()
        val g = (green * 255f).roundToInt().coerceIn(0, 255).toLong()
        val b = (blue * 255f).roundToInt().coerceIn(0, 255).toLong()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun assertDistinctHighContrastSurface(label: String, scheme: ColorScheme) {
        assertNotEquals("$label surface must be specified", Color.Unspecified, scheme.surface)
        assertNotEquals("$label onSurface must be specified", Color.Unspecified, scheme.onSurface)
        assertNotEquals("$label surface and onSurface must be distinct", scheme.surface, scheme.onSurface)
        assertNotEquals("$label background and onBackground must be distinct", scheme.background, scheme.onBackground)

        val surfaceContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.onSurface.toArgbLong(),
            bgArgb = scheme.surface.toArgbLong()
        )
        assertTrue(
            "$label surface/onSurface contrast ($surfaceContrast) must exceed WCAG AA (4.5)",
            surfaceContrast >= 4.5
        )

        val backgroundContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.onBackground.toArgbLong(),
            bgArgb = scheme.background.toArgbLong()
        )
        assertTrue(
            "$label background/onBackground contrast ($backgroundContrast) must exceed WCAG AA (4.5)",
            backgroundContrast >= 4.5
        )
    }

    @Test
    fun coreColorSchemesHaveDistinctNonZeroSurfaceContrast() {
        assertDistinctHighContrastSurface("ObsidianDarkColorScheme", ObsidianDarkColorScheme)
        assertDistinctHighContrastSurface("PaperLightColorScheme", PaperLightColorScheme)
        assertDistinctHighContrastSurface("EInkColorScheme", EInkColorScheme)

        val distinctSurfaces = setOf(
            ObsidianDarkColorScheme.surface,
            PaperLightColorScheme.surface,
            EInkColorScheme.surface
        )
        assertEquals(
            "ObsidianDark, PaperLight, and EInk color schemes must have distinct surface colors",
            3,
            distinctSurfaces.size
        )
    }

    @Test
    fun everyEInkToneSchemeHasDistinctSurfaceAndStrongContrast() {
        assertTrue("EInkTone enum must define at least one tone", EInkTone.entries.isNotEmpty())

        val toneSurfaces = mutableSetOf<Color>()
        for (tone in EInkTone.entries) {
            val scheme = eInkColorSchemeFor(tone)
            assertDistinctHighContrastSurface("EInkTone.${tone.name}", scheme)
            assertEquals(Color(tone.paperBg), scheme.surface)
            assertEquals(Color(tone.paperBg), scheme.background)
            assertEquals(Color(EInkPalette.INK_PRIMARY), scheme.onSurface)
            assertEquals(Color(tone.cardBg), scheme.surfaceVariant)
            assertTrue("EInkTone.${tone.name} label must be non-blank", tone.label.isNotBlank())
            toneSurfaces.add(scheme.surface)
        }

        assertEquals(
            "Every EInkTone must produce a distinct paper surface color",
            EInkTone.entries.size,
            toneSurfaces.size
        )
    }

    @Test
    fun eInkToneNextCyclesThroughAllTonesAndWraps() {
        val start = EInkTone.entries.first()
        var current = start
        val visited = mutableListOf<EInkTone>()
        repeat(EInkTone.entries.size) {
            visited.add(current)
            current = current.next()
        }
        assertEquals(EInkTone.entries, visited)
        assertEquals(start, current)
    }

    @Test
    fun eInkPaletteContrastRatioMatchesWcagBounds() {
        val maxContrast = EInkPalette.contrastRatio(0xFFFFFFFFL, 0xFF000000L)
        assertEquals(21.0, maxContrast, 0.01)

        val sameColorContrast = EInkPalette.contrastRatio(EInkPalette.PAPER_BG, EInkPalette.PAPER_BG)
        assertEquals(1.0, sameColorContrast, 0.001)

        val forward = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, EInkPalette.PAPER_BG)
        val reverse = EInkPalette.contrastRatio(EInkPalette.PAPER_BG, EInkPalette.INK_PRIMARY)
        assertEquals(forward, reverse, 0.0001)
        assertTrue("Default E-Ink ink/paper contrast must meet WCAG AAA (>= 7.0)", forward >= 7.0)
    }

    @Test
    fun workspaceDisplayPrefsHasValidDefaultsAndPureToggles() {
        val defaults = WorkspaceDisplayPrefs()
        assertFalse("eInkMode should default to false", defaults.eInkMode)
        assertTrue("minimalistMode should default to true", defaults.minimalistMode)
        assertFalse("sidebarOpen should default to false", defaults.sidebarOpen)
        assertFalse("aiPanelOpen should default to false", defaults.aiPanelOpen)

        val withEInk = defaults.toggleEInk()
        assertTrue(withEInk.eInkMode)
        assertEquals(defaults.minimalistMode, withEInk.minimalistMode)
        assertEquals(defaults.sidebarOpen, withEInk.sidebarOpen)
        assertEquals(defaults.aiPanelOpen, withEInk.aiPanelOpen)

        val withoutMinimalist = withEInk.toggleMinimalist()
        assertFalse(withoutMinimalist.minimalistMode)
        assertTrue(withoutMinimalist.eInkMode)
    }
}

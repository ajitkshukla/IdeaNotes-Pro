package com.ideanotes.pro

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.EInkDisplayState
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.LocalEInkDisplayState
import com.ideanotes.pro.ui.eInkColorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

class Story05DesignSystemModuleTest {

    @Test
    fun eInkDisplayStateAndCompositionLocal_haveExpectedDefaultsAndImmutability() {
        val defaults = EInkDisplayState()
        assertFalse("EInkDisplayState.eInkMode must default to false", defaults.eInkMode)
        assertEquals(EInkTone.PAPER, defaults.eInkTone)

        val amberActive = defaults.copy(eInkMode = true, eInkTone = EInkTone.AMBER)
        assertTrue(amberActive.eInkMode)
        assertEquals(EInkTone.AMBER, amberActive.eInkTone)

        assertNotNull("LocalEInkDisplayState must be exposed", LocalEInkDisplayState)
    }

    @Test
    fun eInkThemeSource_wrapsBothEInkModeBranchesInCompositionLocalProvider() {
        val source = locateDesignSystemFile("src/main/java/com/ideanotes/pro/ui/EInkTheme.kt").readText()

        assertTrue(
            "EInkTheme.kt must define data class EInkDisplayState",
            source.contains("data class EInkDisplayState(")
        )
        assertTrue(
            "EInkTheme.kt must define LocalEInkDisplayState",
            source.contains("val LocalEInkDisplayState = compositionLocalOf { EInkDisplayState() }")
        )

        val surfaceBlock = extractBlock(source, "fun EInkDisplaySurface(")
        val providerStart = surfaceBlock.indexOf("CompositionLocalProvider(LocalEInkDisplayState provides")
        assertTrue(
            "EInkDisplaySurface must wrap content in CompositionLocalProvider(LocalEInkDisplayState provides ...)",
            providerStart >= 0
        )

        val providerBlock = extractBlock(surfaceBlock, "CompositionLocalProvider(LocalEInkDisplayState provides")
        val falseBranchIdx = providerBlock.indexOf("if (!eInkMode)")
        val elseBranchIdx = providerBlock.indexOf("} else {")
        assertTrue(
            "CompositionLocalProvider must enclose both eInkMode == false and eInkMode == true branches",
            falseBranchIdx >= 0 && elseBranchIdx > falseBranchIdx
        )

        val falseBranchText = providerBlock.substring(falseBranchIdx, elseBranchIdx)
        val trueBranchText = providerBlock.substring(elseBranchIdx)
        assertTrue("eInkMode == false branch must invoke content()", falseBranchText.contains("content()"))
        assertTrue("eInkMode == true branch must invoke content()", trueBranchText.contains("content()"))
    }

    @Test
    fun eInkColorScheme_usesMonochromeEPaperErrorTokensWithoutSaturatedHueLeak() {
        assertEquals(Color(EInkPalette.INK_PRIMARY), EInkColorScheme.error)
        assertEquals(Color(EInkPalette.PAPER_BG), EInkColorScheme.onError)
        assertEquals(Color(EInkPalette.SURFACE_VARIANT), EInkColorScheme.errorContainer)
        assertEquals(Color(EInkPalette.INK_PRIMARY), EInkColorScheme.onErrorContainer)

        assertMonochromeErrorTokens("EInkColorScheme", EInkColorScheme)
    }

    @Test
    fun eInkColorSchemeForAllTones_maintainsMonochromeErrorTokensAndContrast() {
        for (tone in EInkTone.entries) {
            val scheme = eInkColorSchemeFor(tone)
            assertEquals("EInkTone.${tone.name} error token", Color(EInkPalette.INK_PRIMARY), scheme.error)
            assertEquals("EInkTone.${tone.name} onError token", Color(tone.paperBg), scheme.onError)
            assertEquals("EInkTone.${tone.name} errorContainer token", Color(tone.surfaceVariant), scheme.errorContainer)
            assertEquals("EInkTone.${tone.name} onErrorContainer token", Color(EInkPalette.INK_PRIMARY), scheme.onErrorContainer)

            assertMonochromeErrorTokens("EInkTone.${tone.name}", scheme)
        }
    }

    @Test
    fun designSystemBuildGradle_remainsFreeOfAppModuleDependency() {
        val gradleText = locateDesignSystemFile("build.gradle.kts").readText()

        assertFalse(
            ":core:designsystem must never depend on :app",
            gradleText.contains("project(\":app\")") || gradleText.contains("project(':app')")
        )
        assertTrue(
            ":core:designsystem should retain its :core:model dependency",
            gradleText.contains("project(\":core:model\")")
        )
    }

    private fun assertMonochromeErrorTokens(label: String, scheme: ColorScheme) {
        // Ink error foregrounds must be strictly achromatic neutral ink
        assertEquals("$label error must be neutral grayscale", 0f, chroma(scheme.error), 1e-4f)
        assertEquals("$label onErrorContainer must be neutral grayscale", 0f, chroma(scheme.onErrorContainer), 1e-4f)

        // Error surfaces/backgrounds must stay in low-chroma warm e-paper range (no red/blue saturation leak)
        val tokens = listOf(
            "error" to scheme.error,
            "onError" to scheme.onError,
            "errorContainer" to scheme.errorContainer,
            "onErrorContainer" to scheme.onErrorContainer
        )
        for ((name, color) in tokens) {
            val c = chroma(color)
            assertTrue(
                "$label.$name chroma ($c) must stay low-saturation e-paper (<= 0.20f)",
                c <= 0.20f
            )
            assertTrue(
                "$label.$name must not leak blue hue (b=${color.blue}, r=${color.red})",
                color.blue <= color.red + 0.02f
            )
        }

        val errorContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.error.toArgbLong(),
            bgArgb = scheme.onError.toArgbLong()
        )
        assertTrue("$label error/onError contrast ($errorContrast) must meet WCAG AA", errorContrast >= 4.5)

        val containerContrast = EInkPalette.contrastRatio(
            fgArgb = scheme.onErrorContainer.toArgbLong(),
            bgArgb = scheme.errorContainer.toArgbLong()
        )
        assertTrue(
            "$label onErrorContainer/errorContainer contrast ($containerContrast) must meet WCAG AA",
            containerContrast >= 4.5
        )
    }

    private fun chroma(color: Color): Float {
        val maxChannel = maxOf(color.red, color.green, color.blue)
        val minChannel = minOf(color.red, color.green, color.blue)
        return maxChannel - minChannel
    }

    private fun Color.toArgbLong(): Long {
        val a = (alpha * 255f).roundToInt().coerceIn(0, 255).toLong()
        val r = (red * 255f).roundToInt().coerceIn(0, 255).toLong()
        val g = (green * 255f).roundToInt().coerceIn(0, 255).toLong()
        val b = (blue * 255f).roundToInt().coerceIn(0, 255).toLong()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun locateDesignSystemFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("core/designsystem/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
    }

    private fun extractBlock(source: String, signature: String): String {
        val startIdx = source.indexOf(signature)
        assertTrue("Expected signature not found: $signature", startIdx >= 0)
        val openBrace = source.indexOf('{', startIdx)
        assertTrue("Expected opening brace for: $signature", openBrace >= 0)

        var depth = 0
        for (i in openBrace until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(startIdx, i + 1)
                    }
                }
            }
        }
        error("Unclosed block for signature: $signature")
    }
}

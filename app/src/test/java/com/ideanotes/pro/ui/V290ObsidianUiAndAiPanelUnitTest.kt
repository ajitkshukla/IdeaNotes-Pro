package com.ideanotes.pro.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.ideanotes.pro.cloud.AiBackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage 2 Dedicated Unit QA test suite for IdeaNotes Pro v2.9.0 / v2.9.1 UI & Theme.
 * Covers [AiPanelLayoutPolicy] (including compact provider badge formatting),
 * [ObsidianDarkPalette] WCAG contrast ratios, and [ObsidianDarkColorScheme] vs
 * [PaperLightColorScheme] luminance separation.
 */
class V290ObsidianUiAndAiPanelUnitTest {

    // -------------------------------------------------------------------------
    // 1. AiPanelLayoutPolicy.shouldShowQuickActions
    // -------------------------------------------------------------------------

    @Test
    fun shouldShowQuickActions_keyboardVisible_alwaysFalseEvenWhenExpanded() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowQuickActions(
                isKeyboardVisible = true,
                actionsExpanded = true
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowQuickActions(
                isKeyboardVisible = true,
                actionsExpanded = false
            )
        )
    }

    @Test
    fun shouldShowQuickActions_keyboardHiddenAndExpanded_returnsTrue() {
        assertTrue(
            AiPanelLayoutPolicy.shouldShowQuickActions(
                isKeyboardVisible = false,
                actionsExpanded = true
            )
        )
    }

    @Test
    fun shouldShowQuickActions_keyboardHiddenAndCollapsed_returnsFalse() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowQuickActions(
                isKeyboardVisible = false,
                actionsExpanded = false
            )
        )
    }

    // -------------------------------------------------------------------------
    // 2. AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner
    // -------------------------------------------------------------------------

    @Test
    fun shouldShowLocalAiInstallBanner_keyboardVisible_returnsFalseEvenWithoutModel() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(
                hasInstalledLocalModel = false,
                isKeyboardVisible = true
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(
                hasInstalledLocalModel = true,
                isKeyboardVisible = true
            )
        )
    }

    @Test
    fun shouldShowLocalAiInstallBanner_modelInstalled_returnsFalse() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(
                hasInstalledLocalModel = true,
                isKeyboardVisible = false
            )
        )
    }

    @Test
    fun shouldShowLocalAiInstallBanner_noModelAndKeyboardHidden_returnsTrue() {
        assertTrue(
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(
                hasInstalledLocalModel = false,
                isKeyboardVisible = false
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. AiPanelLayoutPolicy.shouldShowAppendButton
    // -------------------------------------------------------------------------

    @Test
    fun shouldShowAppendButton_keyboardVisible_returnsFalseEvenWithResponse() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Summary of lecture notes.",
                isLoading = false,
                isKeyboardVisible = true
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Summary of lecture notes.",
                isLoading = true,
                isKeyboardVisible = true
            )
        )
    }

    @Test
    fun shouldShowAppendButton_loadingOrBlankResponse_returnsFalse() {
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Partial response...",
                isLoading = true,
                isKeyboardVisible = false
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "",
                isLoading = false,
                isKeyboardVisible = false
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "   \n\t  ",
                isLoading = false,
                isKeyboardVisible = false
            )
        )
    }

    @Test
    fun shouldShowAppendButton_nonBlankNotLoadingAndKeyboardHidden_returnsTrue() {
        assertTrue(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Key takeaway: spaced repetition improves retention.",
                isLoading = false,
                isKeyboardVisible = false
            )
        )
    }

    @Test
    fun shouldShowAppendButton_exhaustiveTruthTable() {
        val responses = listOf("", "   ", "Valid answer")
        for (response in responses) {
            for (isLoading in listOf(false, true)) {
                for (isKeyboardVisible in listOf(false, true)) {
                    val expected = response.isNotBlank() && !isLoading && !isKeyboardVisible
                    assertEquals(
                        "Mismatch for response='$response', isLoading=$isLoading, isKeyboardVisible=$isKeyboardVisible",
                        expected,
                        AiPanelLayoutPolicy.shouldShowAppendButton(response, isLoading, isKeyboardVisible)
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. AiPanelLayoutPolicy.compactProviderBadge (v2.9.1)
    // -------------------------------------------------------------------------

    @Test
    fun compactProviderBadge_localOnDevice_alwaysReturnsLocalRegardlessOfCloudLabel() {
        val labels = listOf("", "   ", "Google Gemini", "OpenCode Zen", "Custom OpenAI", "Groq", "Cerebras")
        for (label in labels) {
            assertEquals(
                "Expected Local for LOCAL_ON_DEVICE with label='$label'",
                "Local",
                AiPanelLayoutPolicy.compactProviderBadge(
                    aiBackendMode = AiBackendMode.LOCAL_ON_DEVICE,
                    activeCloudProviderLabel = label
                )
            )
        }
    }

    @Test
    fun compactProviderBadge_geminiCloud_mapsKnownProvidersToCompactLabels() {
        assertEquals(
            "Gemini",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Google Gemini")
        )
        assertEquals(
            "Gemini",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "  google gemini  ")
        )
        assertEquals(
            "Zen",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "OpenCode Zen")
        )
        assertEquals(
            "Zen",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, " OPENCODE ZEN ")
        )
        assertEquals(
            "Custom",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Custom OpenAI")
        )
        assertEquals(
            "Custom",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "\tcustom openai\n")
        )
    }

    @Test
    fun compactProviderBadge_geminiCloud_blankOrWhitespace_returnsCloud() {
        val blanks = listOf("", " ", "   ", "\t\n  ")
        for (blank in blanks) {
            assertEquals(
                "Expected Cloud for blank label='$blank'",
                "Cloud",
                AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, blank)
            )
        }
    }

    @Test
    fun compactProviderBadge_geminiCloud_otherProviders_preservedTrimmed() {
        assertEquals(
            "Groq",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Groq")
        )
        assertEquals(
            "Groq",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "  Groq  ")
        )
        assertEquals(
            "Cerebras",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Cerebras")
        )
        assertEquals(
            "Cerebras",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "\tCerebras\n")
        )
        assertEquals(
            "OpenRouter",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, " OpenRouter ")
        )
    }

    // -------------------------------------------------------------------------
    // 5. ObsidianDarkPalette WCAG contrast audit
    // -------------------------------------------------------------------------

    @Test
    fun obsidianDarkPalette_primaryTextOnCanvas_meetsWcagAaaAtLeast12() {
        val ratio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.TEXT_PRIMARY,
            ObsidianDarkPalette.BG_CANVAS
        )
        assertTrue(
            "Expected TEXT_PRIMARY on BG_CANVAS contrast >= 12.0 (AAA), got $ratio",
            ratio >= 12.0
        )
    }

    @Test
    fun obsidianDarkPalette_primaryTextOnSidebar_meetsWcagAaaAtLeast11() {
        val ratio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.TEXT_PRIMARY,
            ObsidianDarkPalette.BG_SIDEBAR
        )
        assertTrue(
            "Expected TEXT_PRIMARY on BG_SIDEBAR contrast >= 11.0 (AAA), got $ratio",
            ratio >= 11.0
        )
    }

    @Test
    fun obsidianDarkPalette_secondaryTextOnSidebar_meetsWcagAaAtLeast4Point5() {
        val ratio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.TEXT_SECONDARY,
            ObsidianDarkPalette.BG_SIDEBAR
        )
        assertTrue(
            "Expected TEXT_SECONDARY on BG_SIDEBAR contrast >= 4.5 (AA), got $ratio",
            ratio >= 4.5
        )
    }

    @Test
    fun obsidianDarkPalette_accentPrimaryOnCanvas_meetsWcagAaAtLeast4Point5() {
        val ratio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.ACCENT_PRIMARY,
            ObsidianDarkPalette.BG_CANVAS
        )
        assertTrue(
            "Expected ACCENT_PRIMARY on BG_CANVAS contrast >= 4.5 (AA), got $ratio",
            ratio >= 4.5
        )
    }

    @Test
    fun obsidianDarkPalette_primaryTextOnElevatedAndAccentContainer_meetsWcagAaa() {
        val elevatedRatio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.TEXT_PRIMARY,
            ObsidianDarkPalette.BG_ELEVATED
        )
        val accentContainerRatio = EInkPalette.contrastRatio(
            ObsidianDarkPalette.TEXT_PRIMARY,
            ObsidianDarkPalette.ACCENT_CONTAINER
        )
        assertTrue(
            "Expected TEXT_PRIMARY on BG_ELEVATED contrast >= 7.0 (AAA), got $elevatedRatio",
            elevatedRatio >= 7.0
        )
        assertTrue(
            "Expected TEXT_PRIMARY on ACCENT_CONTAINER contrast >= 7.0 (AAA), got $accentContainerRatio",
            accentContainerRatio >= 7.0
        )
    }

    // -------------------------------------------------------------------------
    // 6. ObsidianDarkColorScheme vs PaperLightColorScheme luminance checks
    // -------------------------------------------------------------------------

    @Test
    fun obsidianDarkColorScheme_canvasLuminanceIsBelow0Point05() {
        val bgLuminance = EInkPalette.relativeLuminance(ObsidianDarkColorScheme.background.toArgbLong())
        val surfaceLuminance = EInkPalette.relativeLuminance(ObsidianDarkColorScheme.surface.toArgbLong())
        val composeLuminance = ObsidianDarkColorScheme.background.luminance().toDouble()

        assertTrue("Expected dark background luminance < 0.05, got $bgLuminance", bgLuminance < 0.05)
        assertTrue("Expected dark surface luminance < 0.05, got $surfaceLuminance", surfaceLuminance < 0.05)
        assertTrue("Expected Compose dark background luminance < 0.05, got $composeLuminance", composeLuminance < 0.05)
        assertEquals(Color(ObsidianDarkPalette.BG_CANVAS), ObsidianDarkColorScheme.background)
        assertEquals(Color(ObsidianDarkPalette.BG_CANVAS), ObsidianDarkColorScheme.surface)
    }

    @Test
    fun paperLightColorScheme_canvasLuminanceIsAbove0Point90() {
        val bgLuminance = EInkPalette.relativeLuminance(PaperLightColorScheme.background.toArgbLong())
        val surfaceLuminance = EInkPalette.relativeLuminance(PaperLightColorScheme.surface.toArgbLong())
        val composeLuminance = PaperLightColorScheme.background.luminance().toDouble()

        assertTrue("Expected light background luminance > 0.90, got $bgLuminance", bgLuminance > 0.90)
        assertTrue("Expected light surface luminance > 0.90, got $surfaceLuminance", surfaceLuminance > 0.90)
        assertTrue("Expected Compose light background luminance > 0.90, got $composeLuminance", composeLuminance > 0.90)
    }

    @Test
    fun obsidianDarkAndPaperLightSchemes_haveDistinctInvertedLuminanceAndHighForegroundContrast() {
        val darkBgLum = EInkPalette.relativeLuminance(ObsidianDarkColorScheme.background.toArgbLong())
        val darkFgLum = EInkPalette.relativeLuminance(ObsidianDarkColorScheme.onBackground.toArgbLong())
        val lightBgLum = EInkPalette.relativeLuminance(PaperLightColorScheme.background.toArgbLong())
        val lightFgLum = EInkPalette.relativeLuminance(PaperLightColorScheme.onBackground.toArgbLong())

        assertNotEquals(ObsidianDarkColorScheme.background, PaperLightColorScheme.background)
        assertTrue("Expected dark scheme foreground brighter than background", darkFgLum > darkBgLum)
        assertTrue("Expected light scheme background brighter than foreground", lightBgLum > lightFgLum)
        assertTrue("Expected clear luminance gap (> 0.85) between light and dark canvases", lightBgLum - darkBgLum > 0.85)

        val darkContrast = EInkPalette.contrastRatio(
            ObsidianDarkColorScheme.onBackground.toArgbLong(),
            ObsidianDarkColorScheme.background.toArgbLong()
        )
        val lightContrast = EInkPalette.contrastRatio(
            PaperLightColorScheme.onBackground.toArgbLong(),
            PaperLightColorScheme.background.toArgbLong()
        )
        assertTrue("Expected ObsidianDarkColorScheme text contrast >= 12.0, got $darkContrast", darkContrast >= 12.0)
        assertTrue("Expected PaperLightColorScheme text contrast >= 12.0, got $lightContrast", lightContrast >= 12.0)
    }

    private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL
}

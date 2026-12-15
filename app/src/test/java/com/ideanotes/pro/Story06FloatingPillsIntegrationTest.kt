package com.ideanotes.pro

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-06 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies floating pill ergonomics and tactile haptic feedback wiring in `IdeaNotesScreen.kt`:
 * - Custom floating pill [androidx.compose.material3.SnackbarHost] with `SnackbarDuration.Short`
 * - Overlaid bottom-center floating dictation pill (`visible = isDictating`, 48dp min Done target)
 * - `LocalHapticFeedback.current` + `performHapticFeedback(HapticFeedbackType.TextHandleMove)`
 */
class Story06FloatingPillsIntegrationTest {

    private fun resolveIdeaNotesScreenFile(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt"),
            File("app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate IdeaNotesScreen.kt from user.dir=${System.getProperty("user.dir")}"
            )
    }

    @Test
    fun ideaNotesScreen_configuresCustomFloatingPillSnackbarHostWithShortDuration() {
        val source = resolveIdeaNotesScreenFile().readText()

        assertTrue(
            "IdeaNotesScreen must call showSnackbar with SnackbarDuration.Short",
            Regex("""showSnackbar\([\s\S]*?SnackbarDuration\.Short""").containsMatchIn(source)
        )

        val snackbarHostBlock = Regex(
            """SnackbarHost\(\s*hostState\s*=\s*snackbarHostState[\s\S]{0,120}?\)\s*\{\s*data\s*->[\s\S]*?Surface\([\s\S]*?WorkspaceErgonomicsPolicy\.PILL_CORNER_DP\.dp[\s\S]*?\)"""
        )
        assertTrue(
            "SnackbarHost must render a custom floating pill Surface using WorkspaceErgonomicsPolicy.PILL_CORNER_DP",
            snackbarHostBlock.containsMatchIn(source)
        )
        assertTrue(
            "Floating pill SnackbarHost should disable elevation in E-Ink mode",
            source.contains("tonalElevation = if (eInkMode) 0.dp else 4.dp") &&
                source.contains("shadowElevation = if (eInkMode) 0.dp else 6.dp")
        )
    }

    @Test
    fun ideaNotesScreen_rendersDictationIndicatorAsTopCenterFloatingPillWith48dpStopTarget() {
        val source = resolveIdeaNotesScreenFile().readText()

        val floatingDictationPattern = Regex(
            """AnimatedVisibility\([\s\S]*?visible\s*=\s*isDictating,[\s\S]*?\.align\(Alignment\.BottomCenter\)[\s\S]*?Surface\([\s\S]*?RoundedCornerShape\(WorkspaceErgonomicsPolicy\.PILL_CORNER_DP\.dp\)[\s\S]*?Modifier\.heightIn\(min\s*=\s*48\.dp\)[\s\S]*?Text\("Done"\)"""
        )
        assertTrue(
            "Dictation indicator must be an AnimatedVisibility(visible = isDictating) BottomCenter floating pill with PILL_CORNER_DP and a 48dp minimum Done button",
            floatingDictationPattern.containsMatchIn(source)
        )

        assertFalse(
            "Dictation indicator must not be rendered as a layout-shifting inline 'if (isDictating) {' banner",
            Regex("""if\s*\(\s*isDictating\s*\)\s*\{""").containsMatchIn(source)
        )
    }

    @Test
    fun ideaNotesScreen_wiresLocalHapticFeedbackAcrossTactileActions() {
        val source = resolveIdeaNotesScreenFile().readText()

        assertTrue(
            "IdeaNotesScreen must obtain LocalHapticFeedback.current",
            source.contains("LocalHapticFeedback.current")
        )

        val hapticCallCount = Regex(
            """performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)"""
        ).findAll(source).count()
        assertTrue(
            "IdeaNotesScreen must invoke performHapticFeedback(HapticFeedbackType.TextHandleMove) across key tactile actions (found $hapticCallCount)",
            hapticCallCount >= 5
        )
    }
}

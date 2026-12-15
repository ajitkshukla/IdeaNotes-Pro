package com.ideanotes.pro

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class Story06FloatingDockAndHapticsFeatureTest {

    private fun resolveUnifiedNoteCanvas(): File {
        val relativePath = "java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt"
        val candidates = listOf(
            File("src/main/$relativePath"),
            File("app/src/main/$relativePath"),
            File("../app/src/main/$relativePath")
        )
        candidates.firstOrNull { it.isFile }?.let { return it }

        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            val fromModule = File(dir, "src/main/$relativePath")
            if (fromModule.isFile) return fromModule
            val fromRoot = File(dir, "app/src/main/$relativePath")
            if (fromRoot.isFile) return fromRoot
            dir = dir.parentFile
        }

        throw AssertionError(
            "Could not locate app/src/main/$relativePath from working dir ${System.getProperty("user.dir")}"
        )
    }

    @Test
    fun floatingDock_usesWorkspaceErgonomicsPolicyTouchTargetAndCornerTokens() {
        val source = resolveUnifiedNoteCanvas().readText()

        assertTrue(
            "UnifiedNoteCanvas.kt must reference WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP",
            source.contains("WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must reference WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP",
            source.contains("WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP")
        )
        assertTrue(
            "Floating dock Surface must use RoundedCornerShape(WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP.dp)",
            source.contains("RoundedCornerShape(WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP.dp)")
        )
        assertTrue(
            "Floating dock buttons must enforce min touch target sizing",
            source.contains("val minTouchTarget = WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP.dp")
        )
    }

    @Test
    fun floatingDock_anchorsDropdownMenuPopoverPickerForColorSwatchesAndStrokeWidth() {
        val source = resolveUnifiedNoteCanvas().readText()

        assertTrue(
            "UnifiedNoteCanvas.kt must import androidx.compose.material3.DropdownMenu",
            source.contains("import androidx.compose.material3.DropdownMenu")
        )

        val dropdownStart = source.indexOf("DropdownMenu(")
        assertTrue("Floating dock must anchor a DropdownMenu popover", dropdownStart >= 0)

        // Inspect the DropdownMenu block window covering swatches and ink stroke width controls
        val dropdownWindow = source.substring(
            dropdownStart,
            minOf(source.length, dropdownStart + 7_500)
        )
        assertTrue(
            "DropdownMenu must be controlled by showMinimalColorStrip",
            dropdownWindow.contains("expanded = showMinimalColorStrip")
        )
        assertTrue(
            "DropdownMenu popover must render color swatches via displayedPalette and selectPaletteColor",
            dropdownWindow.contains("displayedPalette.forEach") &&
                dropdownWindow.contains("selectPaletteColor(argb)")
        )
        assertTrue(
            "DropdownMenu popover must provide decrease/increase ink stroke width controls",
            dropdownWindow.contains("Decrease ink size") &&
                dropdownWindow.contains("Increase ink size") &&
                dropdownWindow.contains("highlighterWidth") &&
                dropdownWindow.contains("penWidth")
        )
    }

    @Test
    fun unifiedNoteCanvas_acquiresLocalHapticFeedbackCurrent() {
        val source = resolveUnifiedNoteCanvas().readText()

        assertTrue(
            "UnifiedNoteCanvas.kt must import LocalHapticFeedback",
            source.contains("import androidx.compose.ui.platform.LocalHapticFeedback")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must import HapticFeedbackType",
            source.contains("import androidx.compose.ui.hapticfeedback.HapticFeedbackType")
        )
        assertTrue(
            "UnifiedNoteCanvas must read LocalHapticFeedback.current",
            source.contains("LocalHapticFeedback.current")
        )
    }

    @Test
    fun stylusBarrelButtonEraserToggle_triggersTextHandleMoveHapticFeedback() {
        val source = resolveUnifiedNoteCanvas().readText()

        val barrelBlockRegex = Regex(
            """LaunchedEffect\(hardwareToggleEraserTrigger\)\s*\{[\s\S]{0,400}?performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)[\s\S]{0,250}?InkToolMode\.ERASER"""
        )
        assertTrue(
            "Stylus barrel-button eraser toggle LaunchedEffect must trigger TextHandleMove haptic feedback",
            barrelBlockRegex.containsMatchIn(source)
        )
    }

    @Test
    fun colorSelectionAndStrokeWidthButtons_triggerTextHandleMoveHapticFeedback() {
        val source = resolveUnifiedNoteCanvas().readText()

        val selectColorHapticRegex = Regex(
            """fun selectPaletteColor\([^)]*\)\s*\{\s*haptic\.performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)"""
        )
        assertTrue(
            "selectPaletteColor must trigger TextHandleMove haptic feedback",
            selectColorHapticRegex.containsMatchIn(source)
        )

        val popoverToggleHapticRegex = Regex(
            """performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)\s*showMinimalColorStrip\s*=\s*!showMinimalColorStrip"""
        )
        assertTrue(
            "Toggling the floating dock color/width popover must trigger TextHandleMove haptic feedback",
            popoverToggleHapticRegex.containsMatchIn(source)
        )
    }

    @Test
    fun toolSwitchesAndUndoRedo_triggerTextHandleMoveHapticFeedback() {
        val source = resolveUnifiedNoteCanvas().readText()

        val requiredTools = listOf(
            "InkToolMode.PEN",
            "InkToolMode.HIGHLIGHTER",
            "InkToolMode.ERASER",
            "InkToolMode.LASSO",
            "InkToolMode.DRAW",
            "InkToolMode.MATH",
            "InkToolMode.MOVE",
            "InkToolMode.SHAPE"
        )
        for (tool in requiredTools) {
            val toolHapticRegex = Regex(
                """performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)\s*toolMode\s*=\s*${Regex.escape(tool)}"""
            )
            assertTrue(
                "Switching to $tool must trigger TextHandleMove haptic feedback",
                toolHapticRegex.containsMatchIn(source)
            )
        }

        val undoHapticRegex = Regex(
            """performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)\s*onUndo\(\)"""
        )
        val redoHapticRegex = Regex(
            """performHapticFeedback\(HapticFeedbackType\.TextHandleMove\)\s*onRedo\(\)"""
        )
        assertTrue(
            "Undo button must trigger TextHandleMove haptic feedback",
            undoHapticRegex.containsMatchIn(source)
        )
        assertTrue(
            "Redo button must trigger TextHandleMove haptic feedback",
            redoHapticRegex.containsMatchIn(source)
        )
    }
}

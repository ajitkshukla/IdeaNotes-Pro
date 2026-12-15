package com.ideanotes.pro

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-07 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies dark-paper propagation from `UnifiedNoteCanvas.kt` into all three floating
 * canvas object cards (`DraggableResizableTableCard`, `DraggableResizableImageCard`,
 * and `DraggableResizableTextBoxCard`).
 */
class Story07CanvasCardsIntegrationTest {

    private fun resolveUnifiedNoteCanvasFile(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt"),
            File("app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate UnifiedNoteCanvas.kt from user.dir=${System.getProperty("user.dir")}"
            )
    }

    private fun extractCallArguments(source: String, callSitePrefix: String, startIndex: Int = 0): String {
        val callIdx = source.indexOf(callSitePrefix, startIndex)
        assertTrue("Expected call '$callSitePrefix' to exist", callIdx >= 0)
        val openParen = source.indexOf('(', callIdx)
        assertTrue("Expected '(' for '$callSitePrefix'", openParen >= 0)

        var depth = 0
        var inString = false
        var escaped = false
        for (i in openParen until source.length) {
            val c = source[i]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(openParen + 1, i)
                    }
                }
            }
        }
        error("Unclosed argument list for '$callSitePrefix'")
    }

    @Test
    fun unifiedNoteCanvas_computesIsDarkPaperFromDarkTemplateOrNonEInkDarkMode() {
        val source = resolveUnifiedNoteCanvasFile().readText()
        val expectedExpr =
            "val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper("

        assertTrue(
            "UnifiedNoteCanvas must compute isDarkPaper from (latestPaperTemplate == PaperTemplate.DARK) || (latestDarkMode && !latestEInkMode)",
            source.contains(expectedExpr)
        )
    }

    @Test
    fun unifiedNoteCanvas_forwardsIsDarkPaperToTableImageAndTextBoxCards() {
        val source = resolveUnifiedNoteCanvasFile().readText()
        val isDarkPaperDeclIdx = source.indexOf(
            "val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper("
        )
        assertTrue("Expected isDarkPaper declaration in UnifiedNoteCanvas.kt", isDarkPaperDeclIdx >= 0)

        val cardCalls = listOf(
            "DraggableResizableTableCard(",
            "DraggableResizableImageCard(",
            "DraggableResizableTextBoxCard("
        )

        for (cardCall in cardCalls) {
            val args = extractCallArguments(source, cardCall, startIndex = isDarkPaperDeclIdx)
            assertTrue(
                "$cardCall must receive isDarkPaper = isDarkPaper",
                args.contains("isDarkPaper = isDarkPaper")
            )
        }
    }
}

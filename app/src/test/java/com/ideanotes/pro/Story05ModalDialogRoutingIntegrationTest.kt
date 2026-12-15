package com.ideanotes.pro

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-05 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies modal dialog routing inside [com.ideanotes.pro.ui.EInkDisplaySurface] in
 * `IdeaNotesScreen.kt` and display-mode theme/screen forwarding in `MainActivity.kt`.
 */
class Story05ModalDialogRoutingIntegrationTest {

    private fun resolveAppSourceFile(relativeFromAppModule: String): File {
        val candidates = listOf(
            File(relativeFromAppModule),
            File("app/$relativeFromAppModule")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate $relativeFromAppModule from user.dir=${System.getProperty("user.dir")}"
            )
    }

    /**
     * Extracts the balanced argument list `( ... )` starting at the `(` of [callSitePrefix].
     */
    private fun extractCallArguments(source: String, callSitePrefix: String): String {
        val callIdx = source.indexOf(callSitePrefix)
        assertTrue("Expected call '$callSitePrefix' to exist", callIdx >= 0)
        val openParen = source.indexOf('(', callIdx)
        assertTrue("Expected '(' for '$callSitePrefix'", openParen >= 0)

        var depth = 0
        var inString = false
        var escaped = false
        for (i in openParen until source.length) {
            val c = source[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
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

    /**
     * Extracts the trailing lambda content block `{ ... }` immediately following [callSitePrefix]`(...)`.
     */
    private fun extractTrailingLambdaBlock(source: String, callSitePrefix: String): Pair<IntRange, String> {
        val callIdx = source.indexOf(callSitePrefix)
        assertTrue("Expected call '$callSitePrefix' to exist", callIdx >= 0)
        val openParen = source.indexOf('(', callIdx)
        assertTrue("Expected '(' for '$callSitePrefix'", openParen >= 0)

        var parenDepth = 0
        var closeParen = -1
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
                '(' -> parenDepth++
                ')' -> {
                    parenDepth--
                    if (parenDepth == 0) {
                        closeParen = i
                        break
                    }
                }
            }
        }
        assertTrue("Expected closing ')' for '$callSitePrefix'", closeParen > openParen)

        val openBrace = source.indexOf('{', closeParen + 1)
        assertTrue("Expected trailing lambda '{' after '$callSitePrefix(...)'", openBrace > closeParen)

        var braceDepth = 0
        inString = false
        escaped = false
        for (i in openBrace until source.length) {
            val c = source[i]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> braceDepth++
                '}' -> {
                    braceDepth--
                    if (braceDepth == 0) {
                        return (openBrace..i) to source.substring(openBrace + 1, i)
                    }
                }
            }
        }
        error("Unclosed trailing lambda block for '$callSitePrefix'")
    }

    @Test
    fun ideaNotesScreen_routesAllEightModalDialogsStrictlyInsideEInkDisplaySurface() {
        val screenSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val eInkSurfaceIdx = screenSrc.indexOf("EInkDisplaySurface(")
        assertTrue("IdeaNotesScreen must wrap content in EInkDisplaySurface(", eInkSurfaceIdx >= 0)

        val beforeEInkSurface = screenSrc.substring(0, eInkSurfaceIdx)
        val (eInkBlockRange, eInkContentBlock) = extractTrailingLambdaBlock(screenSrc, "EInkDisplaySurface(")

        val expectedModalDialogs = listOf(
            "AddLinkDialog(",
            "SettingsDialog(",
            "NewFolderDialog(",
            "KnowledgeGraphDialog(",
            "ExtensionsHubDialog(",
            "FlashcardsStudyDialog(",
            "DataviewDashboardDialog(",
            "TemplatePickerDialog("
        )

        assertEquals(8, expectedModalDialogs.size)

        for (dialogCall in expectedModalDialogs) {
            assertFalse(
                "$dialogCall must NOT be invoked before EInkDisplaySurface(",
                beforeEInkSurface.contains(dialogCall)
            )
            assertTrue(
                "$dialogCall must be invoked inside the EInkDisplaySurface content block",
                eInkContentBlock.contains(dialogCall)
            )
            val absoluteInvocationIdx = screenSrc.indexOf(dialogCall, startIndex = eInkSurfaceIdx)
            assertTrue(
                "$dialogCall must occur strictly after EInkDisplaySurface( and within its content block",
                absoluteInvocationIdx > eInkSurfaceIdx && absoluteInvocationIdx in eInkBlockRange
            )
        }

        val eInkArgs = extractCallArguments(screenSrc, "EInkDisplaySurface(")
        assertTrue("EInkDisplaySurface must receive eInkMode", eInkArgs.contains("eInkMode = eInkMode"))
        assertTrue("EInkDisplaySurface must receive eInkTone", eInkArgs.contains("eInkTone = eInkTone"))
    }

    @Test
    fun mainActivity_forwardsEInkModeEInkToneAndDarkModeIntoIdeaNotesThemeAndIdeaNotesScreen() {
        val mainActivitySrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/MainActivity.kt").readText()

        val themeArgs = extractCallArguments(mainActivitySrc, "IdeaNotesTheme(")
        assertTrue("IdeaNotesTheme must receive eInkMode = eInkMode", themeArgs.contains("eInkMode = eInkMode"))
        assertTrue("IdeaNotesTheme must receive eInkTone = eInkTone", themeArgs.contains("eInkTone = eInkTone"))
        assertTrue("IdeaNotesTheme must receive darkMode = darkMode", themeArgs.contains("darkMode = darkMode"))

        val screenArgs = extractCallArguments(mainActivitySrc, "IdeaNotesScreen(")
        assertTrue("IdeaNotesScreen must receive eInkMode = eInkMode", screenArgs.contains("eInkMode = eInkMode"))
        assertTrue("IdeaNotesScreen must receive eInkTone = eInkTone", screenArgs.contains("eInkTone = eInkTone"))
        assertTrue("IdeaNotesScreen must receive darkMode = darkMode", screenArgs.contains("darkMode = darkMode"))
    }
}

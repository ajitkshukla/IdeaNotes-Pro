package com.ideanotes.pro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.ObsidianDarkPalette
import com.ideanotes.pro.ui.PaperLightColorScheme
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.eInkColorSchemeFor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cross-module Integration QA Suite for IdeaNotes Pro v2.10.0 Stylus Pro & Theme Contracts.
 *
 * Verifies integration between [CoreExtensionId], [StylusShortcutRouter], [NotesCoordinator],
 * [ObsidianDarkColorScheme], [EInkColorScheme], [eInkColorSchemeFor], and [WorkspaceDisplayPrefs].
 */
class V2100StylusProIntegrationTest {

    private class NoOpAiService : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("")

        override suspend fun polishHandwriting(
            rawOcrText: String,
            isMarkdownTable: Boolean
        ): Result<String> = Result.success(rawOcrText)
    }

    private class NoOpRecognizer : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private fun sampleStroke(startX: Float, startY: Float, timestamp: Long): InkStroke =
        InkStroke(
            colorArgb = 0xFF141414L,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(x = startX, y = startY, timestamp = timestamp, pressure = 0.6f),
                InkPoint(x = startX + 40f, y = startY + 12f, timestamp = timestamp + 15L, pressure = 0.65f),
                InkPoint(x = startX + 80f, y = startY + 4f, timestamp = timestamp + 30L, pressure = 0.55f)
            )
        )

    private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

    private val allHardwareKeyCodes = listOf(
        StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
        StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
        StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
        StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
        StylusShortcutRouter.KEYCODE_PAGE_DOWN,
        StylusShortcutRouter.KEYCODE_PAGE_UP,
        StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
        StylusShortcutRouter.KEYCODE_VOLUME_UP
    )

    // -------------------------------------------------------------------------
    // 1. Dynamic Extension Gating Across All Lenovo Pen & Remote Keycodes
    // -------------------------------------------------------------------------

    @Test
    fun stylusProExtensionToggle_dynamicallyGatesAllLenovoPenAndRemoteControlKeycodes() {
        val enabledExtensions = CoreExtensionId.defaultEnabledIds().toMutableSet()
        assertTrue(CoreExtensionId.STYLUS_PRO.id in enabledExtensions)

        // Enabled: every mapped Lenovo Pen & Remote Control key resolves to its expected action
        val isStylusEnabled = { CoreExtensionId.STYLUS_PRO.id in enabledExtensions }
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )

        // Disabled: removing STYLUS_PRO while keeping all 5 other core extensions enabled gates every keycode
        assertTrue(enabledExtensions.remove(CoreExtensionId.STYLUS_PRO.id))
        assertEquals(5, enabledExtensions.size)
        for (keyCode in allHardwareKeyCodes) {
            assertNull(
                "Expected keyCode=$keyCode to resolve to null when STYLUS_PRO is disabled",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = isStylusEnabled(),
                    isPagedMode = true,
                    isTextInputFocused = false
                )
            )
        }

        // Re-enabled: hardware actions resume immediately
        enabledExtensions.add(CoreExtensionId.STYLUS_PRO.id)
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = isStylusEnabled(),
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
    }

    // -------------------------------------------------------------------------
    // 2. Default Core Extensions Upgrade Compatibility Contract
    // -------------------------------------------------------------------------

    @Test
    fun defaultEnabledIds_includesStylusProAlongsideAllFivePriorCoreExtensions() {
        val defaults = CoreExtensionId.defaultEnabledIds()
        val expectedIds = setOf(
            CoreExtensionId.POMODORO_TIMER.id,
            CoreExtensionId.DAILY_NOTES.id,
            CoreExtensionId.TEMPLATES.id,
            CoreExtensionId.FLASHCARDS.id,
            CoreExtensionId.DATAVIEW.id,
            CoreExtensionId.STYLUS_PRO.id
        )

        assertEquals(6, defaults.size)
        assertEquals(expectedIds, defaults)
        assertTrue(CoreExtensionId.STYLUS_PRO.defaultEnabled)
        assertEquals("stylus_pro", CoreExtensionId.STYLUS_PRO.id)
        assertTrue(CoreExtensionId.STYLUS_PRO.title.isNotBlank())
        assertTrue(CoreExtensionId.STYLUS_PRO.description.isNotBlank())

        // Every default ID resolves back via CoreExtensionId.fromId
        for (id in defaults) {
            val resolved = CoreExtensionId.fromId(id)
            assertEquals(id, resolved?.id)
        }

        // Disabling unrelated prior extensions never disables STYLUS_PRO routing
        val partialUpgradeSet = defaults - setOf(
            CoreExtensionId.POMODORO_TIMER.id,
            CoreExtensionId.DATAVIEW.id
        )
        assertTrue(CoreExtensionId.STYLUS_PRO.id in partialUpgradeSet)
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = CoreExtensionId.STYLUS_PRO.id in partialUpgradeSet,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. Obsidian Dark vs E-Ink Theme Contract & Theme-Independent Stylus Routing
    // -------------------------------------------------------------------------

    @Test
    fun obsidianDarkAndEInkThemes_remainDistinctWhileStylusRoutingIsThemeIndependent() {
        // Verify Obsidian Dark and E-Ink color schemes remain structurally distinct and WCAG-compliant
        val darkBgLum = EInkPalette.relativeLuminance(ObsidianDarkColorScheme.background.toArgbLong())
        val eInkBgLum = EInkPalette.relativeLuminance(EInkColorScheme.background.toArgbLong())
        val darkContrast = EInkPalette.contrastRatio(
            ObsidianDarkColorScheme.onBackground.toArgbLong(),
            ObsidianDarkColorScheme.background.toArgbLong()
        )
        val eInkContrast = EInkPalette.contrastRatio(
            EInkColorScheme.onBackground.toArgbLong(),
            EInkColorScheme.background.toArgbLong()
        )

        assertEquals(Color(ObsidianDarkPalette.BG_CANVAS), ObsidianDarkColorScheme.background)
        assertEquals(Color(EInkPalette.PAPER_BG), EInkColorScheme.background)
        assertNotEquals(ObsidianDarkColorScheme.background, EInkColorScheme.background)
        assertNotEquals(ObsidianDarkColorScheme.primary, EInkColorScheme.primary)
        assertNotEquals(ObsidianDarkColorScheme.background, PaperLightColorScheme.background)
        assertTrue("Expected Obsidian Dark background luminance < 0.05, got $darkBgLum", darkBgLum < 0.05)
        assertTrue("Expected E-Ink paper background luminance > 0.80, got $eInkBgLum", eInkBgLum > 0.80)
        assertTrue("Expected Obsidian Dark contrast >= 12.0, got $darkContrast", darkContrast >= 12.0)
        assertTrue("Expected E-Ink contrast >= 14.0, got $eInkContrast", eInkContrast >= 14.0)

        // Verify all E-Ink tone schemes remain distinct from Obsidian Dark and maintain high ink contrast
        val stylusEnabled = CoreExtensionId.STYLUS_PRO.id in CoreExtensionId.defaultEnabledIds()
        var displayPrefs = WorkspaceDisplayPrefs(eInkMode = false, minimalistMode = true)
        var activeTone = EInkTone.PAPER

        val expectedByKey = mapOf(
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY to StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY to StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL to StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN to StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.KEYCODE_PAGE_UP to StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN to StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.KEYCODE_VOLUME_UP to StylusHardwareAction.PREVIOUS_PAGE
        )

        repeat(EInkTone.entries.size * 2) {
            val toneScheme = eInkColorSchemeFor(activeTone)
            assertNotEquals(ObsidianDarkColorScheme.background, toneScheme.background)
            assertTrue(toneScheme.background.luminance() > ObsidianDarkColorScheme.background.luminance())
            val toneContrast = EInkPalette.contrastRatio(
                toneScheme.onBackground.toArgbLong(),
                toneScheme.background.toArgbLong()
            )
            assertTrue(
                "Expected E-Ink tone ${activeTone.name} contrast >= 12.0, got $toneContrast",
                toneContrast >= 12.0
            )

            // StylusShortcutRouter output must remain invariant across dark/E-Ink/minimalist transitions
            for ((keyCode, expectedAction) in expectedByKey) {
                assertEquals(
                    "Theme state eInk=${displayPrefs.eInkMode}, tone=$activeTone must not alter routing for $keyCode",
                    expectedAction,
                    StylusShortcutRouter.resolveAction(
                        keyCode = keyCode,
                        stylusProEnabled = stylusEnabled,
                        isPagedMode = true,
                        isTextInputFocused = false
                    )
                )
            }

            displayPrefs = displayPrefs.toggleEInk().toggleMinimalist()
            activeTone = activeTone.next()
        }
    }

    // -------------------------------------------------------------------------
    // 4. Rapid Infinite Scroll <-> Paged Mode Transitions
    // -------------------------------------------------------------------------

    @Test
    fun rapidModeTransitions_infiniteScrollAndPagedMode_areDeterministicWithoutStaleState() {
        val stylusEnabled = CoreExtensionId.STYLUS_PRO.id in CoreExtensionId.defaultEnabledIds()
        var isPagedMode = false

        repeat(20) { iteration ->
            isPagedMode = (iteration % 2 == 1)

            // Pen barrel & tail buttons stay active in both infinite scroll and paged modes
            assertEquals(
                StylusHardwareAction.TOGGLE_PEN_ERASER,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
            assertEquals(
                StylusHardwareAction.UNDO_STROKE,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
            assertEquals(
                StylusHardwareAction.UNDO_STROKE,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )

            // Page & volume remote controls activate exclusively in paged mode
            val expectedNext = if (isPagedMode) StylusHardwareAction.NEXT_PAGE else null
            val expectedPrev = if (isPagedMode) StylusHardwareAction.PREVIOUS_PAGE else null

            assertEquals(
                expectedNext,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
            assertEquals(
                expectedPrev,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
            assertEquals(
                expectedNext,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
            assertEquals(
                expectedPrev,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = isPagedMode,
                    isTextInputFocused = false
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 5. Rapid Text Input Focused <-> Canvas Drawing Focus Transitions
    // -------------------------------------------------------------------------

    @Test
    fun rapidFocusTransitions_textInputAndCanvasDrawing_neverHijackTypingOrLeakState() {
        val stylusEnabled = CoreExtensionId.STYLUS_PRO.id in CoreExtensionId.defaultEnabledIds()
        val remoteNavigationKeys = listOf(
            StylusShortcutRouter.KEYCODE_PAGE_DOWN to StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.KEYCODE_PAGE_UP to StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN to StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.KEYCODE_VOLUME_UP to StylusHardwareAction.PREVIOUS_PAGE
        )

        repeat(20) { iteration ->
            val isTextFocused = (iteration % 2 == 0)

            for ((keyCode, expectedCanvasAction) in remoteNavigationKeys) {
                val resolved = StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = true,
                    isTextInputFocused = isTextFocused
                )
                if (isTextFocused) {
                    assertNull(
                        "Remote keyCode=$keyCode must not hijack typing when text input is focused",
                        resolved
                    )
                } else {
                    assertEquals(expectedCanvasAction, resolved)
                }
            }

            // Dedicated stylus barrel/tail buttons remain deterministic regardless of text focus
            assertEquals(
                StylusHardwareAction.TOGGLE_PEN_ERASER,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = true,
                    isTextInputFocused = isTextFocused
                )
            )
            assertEquals(
                StylusHardwareAction.UNDO_STROKE,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = true,
                    isTextInputFocused = isTextFocused
                )
            )
            assertEquals(
                StylusHardwareAction.UNDO_STROKE,
                StylusShortcutRouter.resolveAction(
                    keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                    stylusProEnabled = stylusEnabled,
                    isPagedMode = true,
                    isTextInputFocused = isTextFocused
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 6. Exhaustive 2x2x2 State Matrix + Unmapped Keycodes Contract
    // -------------------------------------------------------------------------

    @Test
    fun fullStateMatrix_extensionTogglePagingAndFocus_producesConflictFreeRouting() {
        val unmappedKeyCodes = listOf(
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
            0,
            -1,
            66,
            999
        )

        for (stylusProEnabled in listOf(false, true)) {
            for (isPagedMode in listOf(false, true)) {
                for (isTextInputFocused in listOf(false, true)) {
                    for (unmapped in unmappedKeyCodes) {
                        assertNull(
                            StylusShortcutRouter.resolveAction(
                                keyCode = unmapped,
                                stylusProEnabled = stylusProEnabled,
                                isPagedMode = isPagedMode,
                                isTextInputFocused = isTextInputFocused
                            )
                        )
                    }

                    val expectedPrimary = if (stylusProEnabled) StylusHardwareAction.TOGGLE_PEN_ERASER else null
                    val expectedUndo = if (stylusProEnabled) StylusHardwareAction.UNDO_STROKE else null
                    val canTurnPage = stylusProEnabled && isPagedMode && !isTextInputFocused
                    val expectedNext = if (canTurnPage) StylusHardwareAction.NEXT_PAGE else null
                    val expectedPrev = if (canTurnPage) StylusHardwareAction.PREVIOUS_PAGE else null

                    assertEquals(
                        expectedPrimary,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedUndo,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedUndo,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedNext,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedPrev,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_PAGE_UP,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedNext,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                    assertEquals(
                        expectedPrev,
                        StylusShortcutRouter.resolveAction(
                            StylusShortcutRouter.KEYCODE_VOLUME_UP,
                            stylusProEnabled,
                            isPagedMode,
                            isTextInputFocused
                        )
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 7. Cross-Module NotesCoordinator Paged Mode & Stroke Undo Integration
    // -------------------------------------------------------------------------

    @Test
    fun notesCoordinatorPagedModeToggle_integratesWithStylusShortcutRouterAndStrokeUndo() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, NoOpRecognizer(), NoOpAiService())
        val enabledExtensions = CoreExtensionId.defaultEnabledIds()
        val stylusProEnabled = CoreExtensionId.STYLUS_PRO.id in enabledExtensions

        coordinator.createNewNote(initialTitle = "Lenovo Pen Session", initialBody = "Sketching")
        coordinator.addStroke(sampleStroke(20f, 40f, 1000L))
        coordinator.addStroke(sampleStroke(20f, 90f, 2000L))
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertFalse(coordinator.uiState.value.isPaged)

        // Infinite scroll mode: page/volume keys do not fire, but barrel secondary triggers UNDO_STROKE
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = coordinator.uiState.value.isPaged
            )
        )
        val undoAction = StylusShortcutRouter.resolveAction(
            keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            stylusProEnabled = stylusProEnabled,
            isPagedMode = coordinator.uiState.value.isPaged
        )
        assertEquals(StylusHardwareAction.UNDO_STROKE, undoAction)
        if (undoAction == StylusHardwareAction.UNDO_STROKE) {
            coordinator.undoStroke()
        }
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // Toggle to paged mode via NotesCoordinator -> remote page/volume keys immediately resolve
        coordinator.togglePagedMode()
        assertTrue(coordinator.uiState.value.isPaged)
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = coordinator.uiState.value.isPaged
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = coordinator.uiState.value.isPaged
            )
        )

        // Toggle back to infinite scroll -> remote keys suppressed, tail button still undoes remaining stroke
        coordinator.togglePagedMode()
        assertFalse(coordinator.uiState.value.isPaged)
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = coordinator.uiState.value.isPaged
            )
        )
        val tailUndoAction = StylusShortcutRouter.resolveAction(
            keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
            stylusProEnabled = stylusProEnabled,
            isPagedMode = coordinator.uiState.value.isPaged
        )
        assertEquals(StylusHardwareAction.UNDO_STROKE, tailUndoAction)
        if (tailUndoAction == StylusHardwareAction.UNDO_STROKE) {
            coordinator.undoStroke()
        }
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }
}

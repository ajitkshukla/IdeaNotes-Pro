package com.ideanotes.pro.audit.unit

import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.CanvasZoomHelper
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.ImageCardInteractionHelper
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.TextDragReorderHelper
import com.ideanotes.pro.ui.TextFormattingHelper
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.eInkColorSchemeFor
import com.ideanotes.pro.ui.formatCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Independent adversarial JVM unit-test suite auditing IdeaNotes Pro v2.8.3 UI helpers:
 * CanvasZoomHelper, TextDragReorderHelper, TextFormattingHelper, EInkTheme,
 * PomodoroTimerPill, and AttachmentComponents (ImageCardInteractionHelper).
 */
class UiHelpersAdversarialUnitTest {

    // =========================================================================
    // 1. CanvasZoomHelper (5 tests)
    // =========================================================================

    @Test
    fun canvasZoom_clampZoom_handlesBoundsAndNonFiniteInputs() {
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(-5.0f), 1e-5f)
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(0.0f), 1e-5f)
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(0.499f), 1e-5f)
        assertEquals(0.5f, CanvasZoomHelper.clampZoom(0.5f), 1e-5f)
        assertEquals(1.0f, CanvasZoomHelper.clampZoom(1.0f), 1e-5f)
        assertEquals(2.25f, CanvasZoomHelper.clampZoom(2.25f), 1e-5f)
        assertEquals(3.0f, CanvasZoomHelper.clampZoom(3.0f), 1e-5f)
        assertEquals(CanvasZoomHelper.MAX_ZOOM, CanvasZoomHelper.clampZoom(3.01f), 1e-5f)
        assertEquals(CanvasZoomHelper.MAX_ZOOM, CanvasZoomHelper.clampZoom(999.0f), 1e-5f)

        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NaN), 1e-5f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.POSITIVE_INFINITY), 1e-5f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NEGATIVE_INFINITY), 1e-5f)
    }

    @Test
    fun canvasZoom_screenToDocRoundTrip_acrossZoomLevelsWithNonZeroScroll() {
        val zoomLevels = listOf(0.5f, 1.0f, 2.5f, 3.0f)
        val screenX = 340f
        val screenY = 512f
        val scrollX = 180f
        val scrollY = 740f

        for (zoom in zoomLevels) {
            val (docX, docY) = CanvasZoomHelper.screenToDoc(screenX, screenY, scrollX, scrollY, zoom)
            val roundTripScreenX = docX * zoom - scrollX
            val roundTripScreenY = docY * zoom - scrollY
            assertEquals("X round-trip at zoom=$zoom", screenX, roundTripScreenX, 1e-3f)
            assertEquals("Y round-trip at zoom=$zoom", screenY, roundTripScreenY, 1e-3f)
        }

        // Out-of-range zoom must be clamped to [0.5, 3.0] before conversion
        val (clampedLowX, clampedLowY) = CanvasZoomHelper.screenToDoc(100f, 200f, 50f, 50f, 0.1f)
        assertEquals(300f, clampedLowX, 1e-4f)
        assertEquals(500f, clampedLowY, 1e-4f)
    }

    @Test
    fun canvasZoom_zoomNormalizedDragDelta_scalesInverselyWithZoom() {
        val scrollX = 120f
        val scrollY = 400f

        // 100px screen drag at 2.0x zoom must equal 50px document delta
        val (startDocX2, startDocY2) = CanvasZoomHelper.screenToDoc(200f, 300f, scrollX, scrollY, 2.0f)
        val (endDocX2, endDocY2) = CanvasZoomHelper.screenToDoc(300f, 400f, scrollX, scrollY, 2.0f)
        assertEquals(50f, endDocX2 - startDocX2, 1e-4f)
        assertEquals(50f, endDocY2 - startDocY2, 1e-4f)

        // 100px screen drag at 0.5x zoom must equal 200px document delta
        val (startDocX05, _) = CanvasZoomHelper.screenToDoc(200f, 300f, scrollX, scrollY, 0.5f)
        val (endDocX05, _) = CanvasZoomHelper.screenToDoc(300f, 300f, scrollX, scrollY, 0.5f)
        assertEquals(200f, endDocX05 - startDocX05, 1e-4f)
    }

    @Test
    fun canvasZoom_computePinchScrollOffset_preservesFocalDocumentPoint() {
        val focusScreen = 400f
        val initialScroll = 250f
        val oldZoom = 1.0f
        val newZoom = 2.5f

        val newScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = focusScreen,
            currentScroll = initialScroll,
            oldZoom = oldZoom,
            newZoom = newZoom
        )

        val (docBefore, _) = CanvasZoomHelper.screenToDoc(focusScreen, 0f, initialScroll, 0f, oldZoom)
        val (docAfter, _) = CanvasZoomHelper.screenToDoc(focusScreen, 0f, newScroll, 0f, newZoom)
        assertEquals("Document point under pinch focus must stay stationary", docBefore, docAfter, 1e-3f)

        // Zooming out near origin must clamp scroll to >= 0f (never negative)
        val clampedZoomOutScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 500f,
            currentScroll = 0f,
            oldZoom = 2.0f,
            newZoom = 0.5f
        )
        assertEquals(0f, clampedZoomOutScroll, 1e-5f)

        // Non-finite old/new zoom should safely fall back via clampZoom
        val safeNaNScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 300f,
            currentScroll = 100f,
            oldZoom = Float.NaN,
            newZoom = Float.POSITIVE_INFINITY
        )
        assertEquals(100f, safeNaNScroll, 1e-4f)
    }

    @Test
    fun canvasZoom_zoomPercentLabel_roundsFloatZoomAccuratelyWithoutTruncation() {
        assertEquals("50%", CanvasZoomHelper.zoomPercentLabel(0.2f))
        assertEquals("100%", CanvasZoomHelper.zoomPercentLabel(1.0f))
        assertEquals("250%", CanvasZoomHelper.zoomPercentLabel(2.5f))
        assertEquals("300%", CanvasZoomHelper.zoomPercentLabel(5.0f))
        assertEquals("100%", CanvasZoomHelper.zoomPercentLabel(Float.NaN))

        // IEEE-754 float edge cases: 1.15f * 100f = 114.99999f, 2.3f * 100f = 229.99998f
        assertEquals("115%", CanvasZoomHelper.zoomPercentLabel(1.15f))
        assertEquals("230%", CanvasZoomHelper.zoomPercentLabel(2.3f))
    }

    // =========================================================================
    // 2. TextDragReorderHelper (6 tests)
    // =========================================================================

    @Test
    fun textDragReorder_moveSelectedLines_firstToLastAndLastToFirst() {
        val original = "first\nsecond\nthird"

        // Move first line down twice to become last
        val step1 = TextDragReorderHelper.moveSelectedLinesDown(original, 0, 5)
        assertEquals("second\nfirst\nthird", step1.text)
        assertEquals("first", step1.text.substring(step1.newSelectionStart, step1.newSelectionEnd))

        val step2 = TextDragReorderHelper.moveSelectedLinesDown(
            step1.text,
            step1.newSelectionStart,
            step1.newSelectionEnd
        )
        assertEquals("second\nthird\nfirst", step2.text)
        assertEquals("first", step2.text.substring(step2.newSelectionStart, step2.newSelectionEnd))

        // Moving already-last line down is a no-op
        val atBottom = TextDragReorderHelper.moveSelectedLinesDown(
            step2.text,
            step2.newSelectionStart,
            step2.newSelectionEnd
        )
        assertEquals(step2, atBottom)

        // Move last line back up twice to become first
        val up1 = TextDragReorderHelper.moveSelectedLinesUp(
            step2.text,
            step2.newSelectionStart,
            step2.newSelectionEnd
        )
        assertEquals("second\nfirst\nthird", up1.text)

        val up2 = TextDragReorderHelper.moveSelectedLinesUp(
            up1.text,
            up1.newSelectionStart,
            up1.newSelectionEnd
        )
        assertEquals(original, up2.text)
        assertEquals(0, up2.newSelectionStart)
        assertEquals(5, up2.newSelectionEnd)

        // Moving already-first line up is a no-op
        val atTop = TextDragReorderHelper.moveSelectedLinesUp(up2.text, 0, 5)
        assertEquals(up2, atTop)
    }

    @Test
    fun textDragReorder_moveSelectedRange_noOpOnEmptyCollapsedSameRangeAndOutOfBounds() {
        // Empty text
        val emptyRes = TextDragReorderHelper.moveSelectedRange("", 0, 0, 5)
        assertEquals("", emptyRes.text)
        assertEquals(0, emptyRes.newSelectionStart)
        assertEquals(0, emptyRes.newSelectionEnd)

        // Collapsed selection
        val collapsed = TextDragReorderHelper.moveSelectedRange("hello world", 3, 3, 10)
        assertEquals("hello world", collapsed.text)

        // Target inside selected range (no-op)
        val sameRange = TextDragReorderHelper.moveSelectedRange("hello world", 0, 5, 3)
        assertEquals("hello world", sameRange.text)
        assertEquals(0, sameRange.newSelectionStart)
        assertEquals(5, sameRange.newSelectionEnd)

        // Single-line moveSelectedLinesUp / Down are no-ops
        val singleUp = TextDragReorderHelper.moveSelectedLinesUp("solo line", 0, 4)
        val singleDown = TextDragReorderHelper.moveSelectedLinesDown("solo line", 0, 4)
        assertEquals("solo line", singleUp.text)
        assertEquals("solo line", singleDown.text)

        // Out-of-bounds and reversed indices are safely clamped without throwing
        val oob = TextDragReorderHelper.moveSelectedRange("alpha beta", 50, -10, 999)
        assertEquals("alpha beta", oob.text)
        assertEquals(0, oob.newSelectionStart)
        assertEquals(10, oob.newSelectionEnd)
    }

    @Test
    fun textDragReorder_moveSelectedRange_preservesCleanSpacingAndPunctuation() {
        // Move first word to end of sentence
        val toEnd = TextDragReorderHelper.moveSelectedRange("alpha beta gamma", 0, 5, 16)
        assertEquals("beta gamma alpha", toEnd.text)
        assertEquals("alpha", toEnd.text.substring(toEnd.newSelectionStart, toEnd.newSelectionEnd))

        // Move last word to start of sentence
        val toStart = TextDragReorderHelper.moveSelectedRange("alpha beta gamma", 11, 16, 0)
        assertEquals("gamma alpha beta", toStart.text)
        assertEquals("gamma", toStart.text.substring(toStart.newSelectionStart, toStart.newSelectionEnd))

        // Move word right before comma: no stray space inserted before ','
        val beforeComma = TextDragReorderHelper.moveSelectedRange("alpha beta, gamma", 0, 5, 10)
        assertEquals("beta alpha, gamma", beforeComma.text)
        assertEquals("alpha", beforeComma.text.substring(beforeComma.newSelectionStart, beforeComma.newSelectionEnd))
    }

    @Test
    fun textDragReorder_moveSelectedWordLeftAndRight_respectsLineBoundaries() {
        val text = "one two three\nfour five"

        // Move "two" left past "one" (with reversed selection indices 7..4)
        val left = TextDragReorderHelper.moveSelectedWordLeft(text, 7, 4)
        assertEquals("two one three\nfour five", left.text)
        assertEquals("two", left.text.substring(left.newSelectionStart, left.newSelectionEnd))

        // Move "four" (start of line 2) left must NOT cross the newline onto line 1
        val blockedLeft = TextDragReorderHelper.moveSelectedWordLeft(text, 14, 18)
        assertEquals(text, blockedLeft.text)

        // Move "one" right past "two"
        val right = TextDragReorderHelper.moveSelectedWordRight(text, 0, 3)
        assertEquals("two one three\nfour five", right.text)

        // Move "three" (end of line 1) right must NOT cross newline onto line 2
        val blockedRight = TextDragReorderHelper.moveSelectedWordRight(text, 8, 13)
        assertEquals(text, blockedRight.text)
    }

    @Test
    fun textDragReorder_moveSelectedTextUpAndDownOneLine_clampsToShorterNeighborLine() {
        val text = "short\nvery long target line"
        // Select "line" at end of line 2 (indices 23..27) and move up onto shorter line 1
        val movedUp = TextDragReorderHelper.moveSelectedTextUpOneLine(text, 23, 27)
        assertTrue(movedUp.text.startsWith("short line\n"))
        assertEquals("line", movedUp.text.substring(movedUp.newSelectionStart, movedUp.newSelectionEnd))

        // Move "short" from line 1 down onto line 2
        val movedDown = TextDragReorderHelper.moveSelectedTextDownOneLine(text, 0, 5)
        assertTrue(movedDown.text.contains("short very"))
        assertEquals("short", movedDown.text.substring(movedDown.newSelectionStart, movedDown.newSelectionEnd))

        // Already on first line -> moveSelectedTextUpOneLine is no-op
        assertEquals(text, TextDragReorderHelper.moveSelectedTextUpOneLine(text, 0, 5).text)
        // Already on last line -> moveSelectedTextDownOneLine is no-op
        assertEquals(text, TextDragReorderHelper.moveSelectedTextDownOneLine(text, 23, 27).text)
    }

    @Test
    fun textDragReorder_moveSelectedLinesDown_preservesTrailingNewlineOnLastLine() {
        val withTrailingNewline = "alpha\nbeta\n"
        // "beta" is already the last content line; moving it down must NOT swap it with the
        // phantom empty string after the trailing '\n' (which corrupts text to "alpha\n\nbeta").
        val result = TextDragReorderHelper.moveSelectedLinesDown(withTrailingNewline, 6, 10)
        assertEquals(withTrailingNewline, result.text)
    }

    // =========================================================================
    // 3. TextFormattingHelper (6 tests)
    // =========================================================================

    @Test
    fun textFormatting_toggleLists_emptySelectionCollapsedCursorAndToggleOff() {
        // Empty text bullet toggle
        val emptyBullet = TextFormattingHelper.toggleBulletList("", 0, 0)
        assertEquals("• ", emptyBullet.text)
        assertEquals(2, emptyBullet.cursor)

        // Toggle bullet off on collapsed cursor
        val toggledOff = TextFormattingHelper.toggleBulletList("• Buy milk", 4, 4)
        assertEquals("Buy milk", toggledOff.text)

        // Checklist 3-state cycle: plain -> unchecked -> checked -> plain
        val step1 = TextFormattingHelper.toggleChecklist("Task A", 0, 0)
        assertEquals("☐ Task A", step1.text)
        val step2 = TextFormattingHelper.toggleChecklist(step1.text, 2, 2)
        assertEquals("☑ Task A", step2.text)
        val step3 = TextFormattingHelper.toggleChecklist(step2.text, 2, 2)
        assertEquals("Task A", step3.text)

        // Converting bullet directly to numbered list strips old bullet prefix
        val bulletToNum = TextFormattingHelper.toggleNumberedList("• Item one", 3, 3)
        assertEquals("1. Item one", bulletToNum.text)
    }

    @Test
    fun textFormatting_multiLineSelection_reversedAndOutOfBoundsIndices() {
        val text = "alpha\nbeta\ngamma"

        // Reversed + out-of-bounds selection covering all 3 lines
        val numbered = TextFormattingHelper.toggleNumberedList(text, 999, -5)
        assertEquals("1. alpha\n2. beta\n3. gamma", numbered.text)

        // Toggle numbered list back off with reversed indices
        val unnumbered = TextFormattingHelper.toggleNumberedList(numbered.text, numbered.text.length, 0)
        assertEquals(text, unnumbered.text)

        // Indent and outdent multi-line with spaces and tabs ("gamma" starts at index 11)
        val indented = TextFormattingHelper.indentLines(text, 12, 0, spaces = 2)
        assertEquals("  alpha\n  beta\n  gamma", indented.text)

        val outdented = TextFormattingHelper.outdentLines("\talpha\n    beta\n  gamma", 99, -1, spaces = 4)
        assertEquals("alpha\nbeta\ngamma", outdented.text)
    }

    @Test
    fun textFormatting_unicodeAndEmojiText_preservesSurrogatePairs() {
        val emojiText = "🔥 rocket 🚀 launch\n日本語テスト"

        val bulleted = TextFormattingHelper.toggleBulletList(emojiText, 0, emojiText.length)
        assertEquals("• 🔥 rocket 🚀 launch\n• 日本語テスト", bulleted.text)

        // Erase middle emoji word "🚀" cleanly without corrupting surrounding text
        val rocketIdx = emojiText.indexOf("🚀")
        val erased = TextFormattingHelper.eraseWordRange(emojiText, rocketIdx, rocketIdx + 2)
        assertEquals("🔥 rocket launch\n日本語テスト", erased.text)
        assertTrue(erased.cursor in 0..erased.text.length)

        // Insert emoji word between two words
        val inserted = TextFormattingHelper.insertWordsAt("hello world", 5, "✨")
        assertEquals("hello ✨ world", inserted.text)
    }

    @Test
    fun textFormatting_insertWordsAndEraseWordRange_maintainsSingleSpaceSeparation() {
        // Insert between two adjacent words at boundary
        val midInsert = TextFormattingHelper.insertWordsAt("hello world", 5, "bright")
        assertEquals("hello bright world", midInsert.text)

        // Insert at start and end
        assertEquals("start hello", TextFormattingHelper.insertWordsAt("hello", 0, "  start ").text)
        assertEquals("hello end", TextFormattingHelper.insertWordsAt("hello", 5, "end").text)

        // Blank word insertion is a no-op
        val blankRes = TextFormattingHelper.insertWordsAt("hello", 2, "   ")
        assertEquals("hello", blankRes.text)
        assertEquals(2, blankRes.cursor)

        // Erase middle word removes exactly one space (no double space)
        assertEquals("alpha gamma", TextFormattingHelper.eraseWordRange("alpha beta gamma", 7, 8).text)
        // Erase last word removes preceding space (no trailing space)
        assertEquals("alpha beta", TextFormattingHelper.eraseWordRange("alpha beta gamma", 15, 12).text)
        // Erase on empty string is safe
        assertEquals("", TextFormattingHelper.eraseWordRange("", 0, 5).text)
    }

    @Test
    fun textFormatting_indentLines_negativeSpacesDoesNotCrash() {
        // Adversarial negative spaces count must safely behave as 0-space no-op, never throw
        val result = TextFormattingHelper.indentLines("hello", 0, 5, spaces = -2)
        assertEquals("hello", result.text)
    }

    @Test
    fun textFormatting_transformSelectedLines_trailingNewlineSelectionDoesNotBleedToNextLine() {
        val text = "first\nsecond\nthird"
        // Selection [0, 6) covers "first\n" (entire first line including its newline)
        // and must NOT accidentally format the unselected "second" line.
        val result = TextFormattingHelper.toggleBulletList(text, 0, 6)
        assertEquals("• first\nsecond\nthird", result.text)
    }

    // =========================================================================
    // 4. EInkTheme (EInkPalette, EInkTone, WorkspaceDisplayPrefs) (3 tests)
    // =========================================================================

    @Test
    fun eInkPalette_luminanceAndContrastRatio_satisfyWcagMathProperties() {
        assertEquals(0.0, EInkPalette.relativeLuminance(0xFF000000L), 1e-6)
        assertEquals(1.0, EInkPalette.relativeLuminance(0xFFFFFFFFL), 1e-6)
        assertEquals(21.0, EInkPalette.contrastRatio(0xFF000000L, 0xFFFFFFFFL), 1e-4)
        assertEquals(1.0, EInkPalette.contrastRatio(EInkPalette.PAPER_BG, EInkPalette.PAPER_BG), 1e-6)

        // Contrast ratio must be symmetric
        val ab = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, EInkPalette.PAPER_BG)
        val ba = EInkPalette.contrastRatio(EInkPalette.PAPER_BG, EInkPalette.INK_PRIMARY)
        assertEquals(ab, ba, 1e-9)
        assertTrue("Primary ink on default paper must exceed WCAG AAA (7:1)", ab >= 7.0)
    }

    @Test
    fun eInkTones_allFrontlightPresets_guaranteeHighContrastMonochromeReadability() {
        assertEquals(listOf(EInkTone.PAPER, EInkTone.WARM, EInkTone.AMBER), EInkTone.entries)

        // Verify cyclic next() traversal
        assertEquals(EInkTone.WARM, EInkTone.PAPER.next())
        assertEquals(EInkTone.AMBER, EInkTone.WARM.next())
        assertEquals(EInkTone.PAPER, EInkTone.AMBER.next())

        // Every frontlight preset must maintain WCAG AAA for primary ink and WCAG AA for secondary ink
        for (tone in EInkTone.entries) {
            val primaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.paperBg)
            val primaryOnCard = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.cardBg)
            val primaryOnVariant = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.surfaceVariant)
            val secondaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_SECONDARY, tone.paperBg)

            assertTrue("${tone.label} primary/paper contrast ($primaryOnPaper) >= 7.0", primaryOnPaper >= 7.0)
            assertTrue("${tone.label} primary/card contrast ($primaryOnCard) >= 7.0", primaryOnCard >= 7.0)
            assertTrue("${tone.label} primary/variant contrast ($primaryOnVariant) >= 7.0", primaryOnVariant >= 7.0)
            assertTrue("${tone.label} secondary/paper contrast ($secondaryOnPaper) >= 4.5", secondaryOnPaper >= 4.5)
        }
    }

    @Test
    fun eInkTheme_colorSchemeAndDisplayPrefs_mapTonesAndToggleCorrectly() {
        for (tone in EInkTone.entries) {
            val scheme = eInkColorSchemeFor(tone)
            assertEquals(Color(tone.paperBg), scheme.background)
            assertEquals(Color(tone.paperBg), scheme.surface)
            assertEquals(Color(EInkPalette.INK_PRIMARY), scheme.onBackground)
            assertEquals(Color(EInkPalette.INK_PRIMARY), scheme.onSurface)
            assertEquals(Color(tone.ruledLine), scheme.outlineVariant)
        }

        val defaults = WorkspaceDisplayPrefs()
        assertFalse(defaults.eInkMode)
        assertTrue(defaults.minimalistMode)

        val toggled = defaults.toggleEInk().toggleMinimalist()
        assertTrue(toggled.eInkMode)
        assertFalse(toggled.minimalistMode)
    }

    // =========================================================================
    // 5. PomodoroTimerPill (2 tests)
    // =========================================================================

    @Test
    fun pomodoro_formatCountdown_handlesZeroNegativeBoundariesAndLargeValues() {
        assertEquals("00:00", formatCountdown(-999))
        assertEquals("00:00", formatCountdown(-1))
        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:05", formatCountdown(5))
        assertEquals("00:59", formatCountdown(59))
        assertEquals("01:00", formatCountdown(60))
        assertEquals("01:01", formatCountdown(61))
        assertEquals("25:00", formatCountdown(1500))
        assertEquals("50:00", formatCountdown(3000))
        assertEquals("61:01", formatCountdown(3661))
    }

    @Test
    fun pomodoro_modes_exposeExpectedFocusAndBreakDurations() {
        assertEquals("25/5", PomodoroMode.CLASSIC.label)
        assertEquals(25, PomodoroMode.CLASSIC.focusMinutes)
        assertEquals(5, PomodoroMode.CLASSIC.breakMinutes)
        assertEquals("25:00", formatCountdown(PomodoroMode.CLASSIC.focusMinutes * 60))
        assertEquals("05:00", formatCountdown(PomodoroMode.CLASSIC.breakMinutes * 60))

        assertEquals("50/10", PomodoroMode.DEEP.label)
        assertEquals(50, PomodoroMode.DEEP.focusMinutes)
        assertEquals(10, PomodoroMode.DEEP.breakMinutes)
        assertEquals("50:00", formatCountdown(PomodoroMode.DEEP.focusMinutes * 60))
        assertEquals("10:00", formatCountdown(PomodoroMode.DEEP.breakMinutes * 60))
    }

    // =========================================================================
    // 6. AttachmentComponents / ImageCardInteractionHelper (3 tests)
    // =========================================================================

    @Test
    fun imageCardHelper_clampingStepResizeAndDraggedPosition_guardBoundsAndNonFinite() {
        // Clamp below minimum and above maximum
        val (minW, minH) = ImageCardInteractionHelper.clampCardSizeDp(10f, 20f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_WIDTH_DP, minW, 1e-4f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP, minH, 1e-4f)

        // Non-finite density / deltas fall back safely without producing NaN
        val (safeW, safeH) = ImageCardInteractionHelper.computeResizedSizeDp(
            startWidthDp = 240f,
            startHeightDp = 180f,
            totalDxPx = Float.NaN,
            totalDyPx = Float.POSITIVE_INFINITY,
            density = 0f
        )
        assertEquals(240f, safeW, 1e-4f)
        assertEquals(180f, safeH, 1e-4f)

        // Step resize clamps at min bounds
        val (stepW, stepH) = ImageCardInteractionHelper.computeStepResizedSizeDp(
            currentWidthDp = 170f,
            currentHeightDp = 130f,
            deltaDp = -ImageCardInteractionHelper.STEP_RESIZE_DP
        )
        assertEquals(ImageCardInteractionHelper.MIN_CARD_WIDTH_DP, stepW, 1e-4f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP, stepH, 1e-4f)

        // Dragged position clamps X to [0, canvasWidth - cardWidth] and Y >= 0
        val (dragX, dragY) = ImageCardInteractionHelper.computeDraggedPositionPx(
            startX = 100f,
            startY = 50f,
            totalDxPx = 900f,
            totalDyPx = -200f,
            cardWidthPx = 300f,
            canvasWidthPx = 800f
        )
        assertEquals(500f, dragX, 1e-4f)
        assertEquals(0f, dragY, 1e-4f)
    }

    @Test
    fun imageCardHelper_hitTestingAndSelectionPerimeter_separatesInteriorFromControls() {
        // Card from (100, 200) to (500, 600)
        assertTrue(ImageCardInteractionHelper.isPointInsideCard(300f, 400f, 100f, 200f, 500f, 600f))
        assertFalse(ImageCardInteractionHelper.isPointInsideCard(99f, 400f, 100f, 200f, 500f, 600f))
        assertFalse(ImageCardInteractionHelper.isPointInsideCard(Float.NaN, 400f, 100f, 200f, 500f, 600f))

        // Interior center must return FALSE on selection control perimeter so stylus can annotate
        assertFalse(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 300f,
                docY = 400f,
                left = 100f,
                top = 200f,
                right = 500f,
                bottom = 600f,
                edgeBandPx = 20f,
                actionBarWidthPx = 160f,
                actionBarHeightPx = 48f
            )
        )
        // Top-right action pill and left edge band must return TRUE
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 450f,
                docY = 220f,
                left = 100f,
                top = 200f,
                right = 500f,
                bottom = 600f,
                edgeBandPx = 20f,
                actionBarWidthPx = 160f,
                actionBarHeightPx = 48f
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 110f,
                docY = 400f,
                left = 100f,
                top = 200f,
                right = 500f,
                bottom = 600f,
                edgeBandPx = 20f,
                actionBarWidthPx = 160f,
                actionBarHeightPx = 48f
            )
        )

        // Stroke center matching with padding
        val insideStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(InkPoint(200f, 300f, 1L), InkPoint(250f, 350f, 2L))
        )
        val outsideStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(InkPoint(700f, 700f, 1L), InkPoint(720f, 720f, 2L))
        )
        val matched = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = listOf(insideStroke, outsideStroke),
            left = 100f,
            top = 200f,
            right = 500f,
            bottom = 600f
        )
        assertEquals(setOf(0), matched)
    }

    @Test
    fun imageCardHelper_computeEdgeResize_leftEdgeKeepsRightEdgeAnchoredAtOrigin() {
        val density = 2f
        val startX = 20f
        val startWidthDp = 200f
        val initialRightEdgePx = startX + startWidthDp * density // 420px

        // Drag LEFT edge 100px to the left (past x=0).
        // Per KDoc ("LEFT keeps the right edge anchored"), posX clamps to 0f and
        // width must cap so the right edge stays anchored at 420px (widthDp = 210f), not 500px.
        val resized = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
            startX = startX,
            startY = 100f,
            startWidthDp = startWidthDp,
            startHeightDp = 200f,
            totalDxPx = -100f,
            totalDyPx = 0f,
            density = density,
            canvasWidthPx = 1080f
        )
        assertEquals(0f, resized.posX, 1e-3f)
        assertEquals(
            "Right edge must remain anchored when LEFT edge hits x=0",
            initialRightEdgePx,
            resized.posX + resized.widthDp * density,
            1e-3f
        )
    }
}

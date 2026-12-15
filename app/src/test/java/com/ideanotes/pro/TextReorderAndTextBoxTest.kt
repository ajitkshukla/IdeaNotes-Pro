package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextDragReorderHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextReorderAndTextBoxTest {

    private class FakeRecognizer : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private data class CapturedAiCall(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private class FakeAiService(
        var reply: String = "AI summary response"
    ) : AiAssistantService {
        val calls = mutableListOf<CapturedAiCall>()

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            calls.add(CapturedAiCall(noteTitle, noteBody, userPrompt))
            return Result.success(reply)
        }
    }

    @Test
    fun moveSelectedRange_movesWordEarlierWithCleanSpacing() {
        val text = "alpha beta gamma"
        // Select "gamma" (11..16) and drop at start (0)
        val result = TextDragReorderHelper.moveSelectedRange(text, 11, 16, 0)
        assertEquals("gamma alpha beta", result.text)
        assertEquals("gamma", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(0, result.newSelectionStart)
        assertEquals(5, result.newSelectionEnd)
    }

    @Test
    fun moveSelectedRange_movesMiddleWordEarlierWithoutDoubleSpaces() {
        val text = "one two three"
        // Select "two" (4..7) and drop at start (0)
        val result = TextDragReorderHelper.moveSelectedRange(text, 4, 7, 0)
        assertEquals("two one three", result.text)
        assertFalse(result.text.contains("  "))
        assertEquals("two", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
    }

    @Test
    fun moveSelectedRange_movesWordLaterWithCleanSpacing() {
        val text = "one two three"
        // Select "one" (0..3) and drop at end (13)
        val result = TextDragReorderHelper.moveSelectedRange(text, 0, 3, 13)
        assertEquals("two three one", result.text)
        assertFalse(result.text.contains("  "))
        assertEquals("one", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
    }

    @Test
    fun moveSelectedRange_movesMiddleWordLaterWithoutDoubleSpacesOrFusedWords() {
        val text = "alpha beta gamma delta"
        // Select "beta" (6..10) and drop after "gamma" (16)
        val result = TextDragReorderHelper.moveSelectedRange(text, 6, 10, 16)
        assertEquals("alpha gamma beta delta", result.text)
        assertFalse(result.text.contains("  "))
        assertEquals("beta", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
    }

    @Test
    fun moveSelectedRange_movesFullLineParagraphCleanly() {
        val text = "First paragraph\nSecond paragraph\nThird paragraph"
        // Select "Second paragraph\n" (16..33) and drop at index 0
        val result = TextDragReorderHelper.moveSelectedRange(text, 16, 33, 0)
        assertEquals("Second paragraph\nFirst paragraph\nThird paragraph", result.text)
        assertEquals(
            "Second paragraph\n",
            result.text.substring(result.newSelectionStart, result.newSelectionEnd)
        )
    }

    @Test
    fun moveSelectedRange_dropInsideSelectionIsNoOp() {
        val text = "alpha beta gamma"
        val result = TextDragReorderHelper.moveSelectedRange(text, 6, 10, 8)
        assertEquals(text, result.text)
        assertEquals(6, result.newSelectionStart)
        assertEquals(10, result.newSelectionEnd)
    }

    @Test
    fun moveSelectedRange_emptySelectionIsNoOp() {
        val text = "alpha beta gamma"
        val result = TextDragReorderHelper.moveSelectedRange(text, 5, 5, 0)
        assertEquals(text, result.text)
        assertEquals(5, result.newSelectionStart)
        assertEquals(5, result.newSelectionEnd)
    }

    @Test
    fun moveSelectedRange_clampsOutOfBoundsAndHandlesReversedSelection() {
        val text = "alpha beta gamma"
        // Reversed selection (10..6) and out-of-bounds target (999)
        val result = TextDragReorderHelper.moveSelectedRange(text, 10, 6, 999)
        assertEquals("alpha gamma beta", result.text)
        assertEquals("beta", result.text.substring(result.newSelectionStart, result.newSelectionEnd))

        // Negative target clamps to 0
        val movedToStart = TextDragReorderHelper.moveSelectedRange(text, 11, 50, -25)
        assertEquals("gamma alpha beta", movedToStart.text)
        assertEquals(0, movedToStart.newSelectionStart)
        assertEquals(5, movedToStart.newSelectionEnd)
    }

    @Test
    fun moveSelectedWordLeft_hopsOneWordLeftAndKeepsSelectionHighlighted() {
        val text = "alpha beta gamma"
        // Select "gamma" (11..16) -> hops left over "beta"
        val firstHop = TextDragReorderHelper.moveSelectedWordLeft(text, 11, 16)
        assertEquals("alpha gamma beta", firstHop.text)
        assertFalse(firstHop.text.contains("  "))
        assertEquals("gamma", firstHop.text.substring(firstHop.newSelectionStart, firstHop.newSelectionEnd))
        assertEquals(6, firstHop.newSelectionStart)
        assertEquals(11, firstHop.newSelectionEnd)

        // Second hop -> hops left over "alpha"
        val secondHop = TextDragReorderHelper.moveSelectedWordLeft(
            firstHop.text,
            firstHop.newSelectionStart,
            firstHop.newSelectionEnd
        )
        assertEquals("gamma alpha beta", secondHop.text)
        assertFalse(secondHop.text.contains("  "))
        assertEquals("gamma", secondHop.text.substring(secondHop.newSelectionStart, secondHop.newSelectionEnd))
        assertEquals(0, secondHop.newSelectionStart)
        assertEquals(5, secondHop.newSelectionEnd)
    }

    @Test
    fun moveSelectedWordLeft_atLineOrTextStartAndEmptySelectionAreNoOp() {
        val text = "first line\nsecond third"
        // At start of text
        val atStart = TextDragReorderHelper.moveSelectedWordLeft(text, 0, 5)
        assertEquals(text, atStart.text)
        assertEquals(0, atStart.newSelectionStart)
        assertEquals(5, atStart.newSelectionEnd)

        // At start of second line: must not cross newline onto previous line
        val atLineStart = TextDragReorderHelper.moveSelectedWordLeft(text, 11, 17)
        assertEquals(text, atLineStart.text)
        assertEquals(11, atLineStart.newSelectionStart)
        assertEquals(17, atLineStart.newSelectionEnd)

        // Empty selection is no-op
        val empty = TextDragReorderHelper.moveSelectedWordLeft(text, 14, 14)
        assertEquals(text, empty.text)
        assertEquals(14, empty.newSelectionStart)
        assertEquals(14, empty.newSelectionEnd)

        // Reversed selection on second line still hops only the selected word
        val reversed = TextDragReorderHelper.moveSelectedWordLeft(text, 23, 18)
        assertEquals("first line\nthird second", reversed.text)
        assertEquals("third", reversed.text.substring(reversed.newSelectionStart, reversed.newSelectionEnd))
    }

    @Test
    fun moveSelectedWordRight_hopsOneWordRightAndKeepsSelectionHighlighted() {
        val text = "alpha beta gamma"
        // Select "alpha" (0..5) -> hops right over "beta"
        val firstHop = TextDragReorderHelper.moveSelectedWordRight(text, 0, 5)
        assertEquals("beta alpha gamma", firstHop.text)
        assertFalse(firstHop.text.contains("  "))
        assertEquals("alpha", firstHop.text.substring(firstHop.newSelectionStart, firstHop.newSelectionEnd))
        assertEquals(5, firstHop.newSelectionStart)
        assertEquals(10, firstHop.newSelectionEnd)

        // Second hop -> hops right over "gamma"
        val secondHop = TextDragReorderHelper.moveSelectedWordRight(
            firstHop.text,
            firstHop.newSelectionStart,
            firstHop.newSelectionEnd
        )
        assertEquals("beta gamma alpha", secondHop.text)
        assertFalse(secondHop.text.contains("  "))
        assertEquals("alpha", secondHop.text.substring(secondHop.newSelectionStart, secondHop.newSelectionEnd))
        assertEquals(11, secondHop.newSelectionStart)
        assertEquals(16, secondHop.newSelectionEnd)
    }

    @Test
    fun moveSelectedWordRight_atLineOrTextEndAndEmptySelectionAreNoOp() {
        val text = "alpha beta\ngamma delta"
        // At end of first line: must not cross newline onto next line
        val atLineEnd = TextDragReorderHelper.moveSelectedWordRight(text, 6, 10)
        assertEquals(text, atLineEnd.text)
        assertEquals(6, atLineEnd.newSelectionStart)
        assertEquals(10, atLineEnd.newSelectionEnd)

        // At end of text
        val atTextEnd = TextDragReorderHelper.moveSelectedWordRight(text, 17, 22)
        assertEquals(text, atTextEnd.text)
        assertEquals(17, atTextEnd.newSelectionStart)
        assertEquals(22, atTextEnd.newSelectionEnd)

        // Empty selection is no-op
        val empty = TextDragReorderHelper.moveSelectedWordRight(text, 3, 3)
        assertEquals(text, empty.text)
        assertEquals(3, empty.newSelectionStart)
        assertEquals(3, empty.newSelectionEnd)

        // Reversed selection hops only the selected word right
        val reversed = TextDragReorderHelper.moveSelectedWordRight(text, 5, 0)
        assertEquals("beta alpha\ngamma delta", reversed.text)
        assertEquals("alpha", reversed.text.substring(reversed.newSelectionStart, reversed.newSelectionEnd))
    }

    @Test
    fun moveSelectedTextUpOneLine_movesOnlySelectedWordUpAndLeavesRestOfLineBehind() {
        val text = "alpha beta\n12345 two three"
        // Select "two" (17..20, col 6) -> moves to line 1 at col 6 while "12345 three" stays on line 2
        val result = TextDragReorderHelper.moveSelectedTextUpOneLine(text, 17, 20)
        assertEquals("alpha two beta\n12345 three", result.text)
        assertFalse(result.text.contains("  "))
        assertEquals("two", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(6, result.newSelectionStart)
        assertEquals(9, result.newSelectionEnd)

        // Shorter previous line clamps targetOffset to end of previous line
        val shorterPrev = TextDragReorderHelper.moveSelectedTextUpOneLine("hi\none two three", 11, 16)
        assertEquals("hi three\none two", shorterPrev.text)
        assertEquals("three", shorterPrev.text.substring(shorterPrev.newSelectionStart, shorterPrev.newSelectionEnd))
        assertEquals(3, shorterPrev.newSelectionStart)
        assertEquals(8, shorterPrev.newSelectionEnd)

        // Moving onto an empty previous line leaves remaining words on line 2
        val emptyPrev = TextDragReorderHelper.moveSelectedTextUpOneLine("\nhello world", 1, 6)
        assertEquals("hello\nworld", emptyPrev.text)
        assertEquals("hello", emptyPrev.text.substring(emptyPrev.newSelectionStart, emptyPrev.newSelectionEnd))
        assertEquals(0, emptyPrev.newSelectionStart)
        assertEquals(5, emptyPrev.newSelectionEnd)
    }

    @Test
    fun moveSelectedTextUpOneLine_atFirstLineOrEmptySelectionIsNoOp() {
        val text = "alpha beta\ngamma delta"
        // Reversed selection on first line
        val onFirstLine = TextDragReorderHelper.moveSelectedTextUpOneLine(text, 10, 6)
        assertEquals(text, onFirstLine.text)
        assertEquals(6, onFirstLine.newSelectionStart)
        assertEquals(10, onFirstLine.newSelectionEnd)

        // Single-line document
        val singleLine = TextDragReorderHelper.moveSelectedTextUpOneLine("solo line", 0, 4)
        assertEquals("solo line", singleLine.text)
        assertEquals(0, singleLine.newSelectionStart)
        assertEquals(4, singleLine.newSelectionEnd)

        // Empty selection on second line
        val empty = TextDragReorderHelper.moveSelectedTextUpOneLine(text, 12, 12)
        assertEquals(text, empty.text)
        assertEquals(12, empty.newSelectionStart)
        assertEquals(12, empty.newSelectionEnd)
    }

    @Test
    fun moveSelectedTextDownOneLine_movesOnlySelectedWordDownAndLeavesRestOfLineBehind() {
        val text = "alpha beta gamma\n12345 67890"
        // Select "beta" (6..10, col 6) -> moves to line 2 at col 6 while "alpha gamma" stays on line 1
        val result = TextDragReorderHelper.moveSelectedTextDownOneLine(text, 6, 10)
        assertEquals("alpha gamma\n12345 beta 67890", result.text)
        assertFalse(result.text.contains("  "))
        assertEquals("beta", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(18, result.newSelectionStart)
        assertEquals(22, result.newSelectionEnd)

        // First word on line 1 moves down while "two three" stays behind
        val firstWord = TextDragReorderHelper.moveSelectedTextDownOneLine("one two three\nfour five", 0, 3)
        assertEquals("two three\none four five", firstWord.text)
        assertEquals("one", firstWord.text.substring(firstWord.newSelectionStart, firstWord.newSelectionEnd))
        assertEquals(10, firstWord.newSelectionStart)
        assertEquals(13, firstWord.newSelectionEnd)

        // Shorter next line clamps targetOffset to end of next line
        val shorterNext = TextDragReorderHelper.moveSelectedTextDownOneLine("one two three\nhi", 8, 13)
        assertEquals("one two\nhi three", shorterNext.text)
        assertEquals("three", shorterNext.text.substring(shorterNext.newSelectionStart, shorterNext.newSelectionEnd))
        assertEquals(11, shorterNext.newSelectionStart)
        assertEquals(16, shorterNext.newSelectionEnd)

        // Moving onto an empty next line leaves remaining words on line 1
        val emptyNext = TextDragReorderHelper.moveSelectedTextDownOneLine("one two\n", 4, 7)
        assertEquals("one\ntwo", emptyNext.text)
        assertEquals("two", emptyNext.text.substring(emptyNext.newSelectionStart, emptyNext.newSelectionEnd))
        assertEquals(4, emptyNext.newSelectionStart)
        assertEquals(7, emptyNext.newSelectionEnd)
    }

    @Test
    fun moveSelectedTextDownOneLine_atLastLineOrEmptySelectionIsNoOp() {
        val text = "alpha beta\ngamma delta"
        // Reversed selection on last line
        val onLastLine = TextDragReorderHelper.moveSelectedTextDownOneLine(text, 16, 11)
        assertEquals(text, onLastLine.text)
        assertEquals(11, onLastLine.newSelectionStart)
        assertEquals(16, onLastLine.newSelectionEnd)

        // Single-line document
        val singleLine = TextDragReorderHelper.moveSelectedTextDownOneLine("solo line", 0, 4)
        assertEquals("solo line", singleLine.text)
        assertEquals(0, singleLine.newSelectionStart)
        assertEquals(4, singleLine.newSelectionEnd)

        // Empty selection on first line
        val empty = TextDragReorderHelper.moveSelectedTextDownOneLine(text, 3, 3)
        assertEquals(text, empty.text)
        assertEquals(3, empty.newSelectionStart)
        assertEquals(3, empty.newSelectionEnd)
    }

    @Test
    fun moveSelectedLinesUp_movesSingleLineAndPreservesSelection() {
        val text = "Line 1\nLine 2\nLine 3"
        // Select "ne 2" (9..13) on second line
        val result = TextDragReorderHelper.moveSelectedLinesUp(text, 9, 13)
        assertEquals("Line 2\nLine 1\nLine 3", result.text)
        assertEquals("ne 2", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(2, result.newSelectionStart)
        assertEquals(6, result.newSelectionEnd)

        // Collapsed cursor on last line (index 16 -> between "Li" and "ne 3")
        val cursorMoved = TextDragReorderHelper.moveSelectedLinesUp(text, 16, 16)
        assertEquals("Line 1\nLine 3\nLine 2", cursorMoved.text)
        assertEquals(9, cursorMoved.newSelectionStart)
        assertEquals(9, cursorMoved.newSelectionEnd)
    }

    @Test
    fun moveSelectedLinesUp_movesMultiLineSelectionAndHandlesTrailingNewline() {
        val text = "Alpha\nBeta\nGamma\nDelta"
        // Partial multi-line selection spanning "Beta" and "Gamma": "ta\nGam" (8..14)
        val result = TextDragReorderHelper.moveSelectedLinesUp(text, 8, 14)
        assertEquals("Beta\nGamma\nAlpha\nDelta", result.text)
        assertEquals("ta\nGam", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(2, result.newSelectionStart)
        assertEquals(8, result.newSelectionEnd)

        // Selection including trailing newline "Beta\n" (6..11) should only move "Beta"
        val withTrailingNewline = TextDragReorderHelper.moveSelectedLinesUp(text, 6, 11)
        assertEquals("Beta\nAlpha\nGamma\nDelta", withTrailingNewline.text)
        assertEquals(
            "Beta\n",
            withTrailingNewline.text.substring(
                withTrailingNewline.newSelectionStart,
                withTrailingNewline.newSelectionEnd
            )
        )
    }

    @Test
    fun moveSelectedLinesUp_atFirstLineIsNoOp() {
        val text = "Alpha\nBeta\nGamma"
        // Reversed selection on first line
        val singleLineTop = TextDragReorderHelper.moveSelectedLinesUp(text, 4, 1)
        assertEquals(text, singleLineTop.text)
        assertEquals(1, singleLineTop.newSelectionStart)
        assertEquals(4, singleLineTop.newSelectionEnd)

        // Multi-line selection starting on first line
        val multiLineTop = TextDragReorderHelper.moveSelectedLinesUp(text, 0, 10)
        assertEquals(text, multiLineTop.text)
        assertEquals(0, multiLineTop.newSelectionStart)
        assertEquals(10, multiLineTop.newSelectionEnd)

        // Single-line document
        val onlyLine = TextDragReorderHelper.moveSelectedLinesUp("Solo", 1, 3)
        assertEquals("Solo", onlyLine.text)
        assertEquals(1, onlyLine.newSelectionStart)
        assertEquals(3, onlyLine.newSelectionEnd)
    }

    @Test
    fun moveSelectedLinesDown_movesSingleLineAndPreservesSelection() {
        val text = "Line 1\nLine 2\nLine 3"
        // Select "ne 2" (9..13) on second line
        val result = TextDragReorderHelper.moveSelectedLinesDown(text, 9, 13)
        assertEquals("Line 1\nLine 3\nLine 2", result.text)
        assertEquals("ne 2", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(16, result.newSelectionStart)
        assertEquals(20, result.newSelectionEnd)

        // Collapsed cursor on first line (index 2 -> between "Li" and "ne 1")
        val cursorMoved = TextDragReorderHelper.moveSelectedLinesDown(text, 2, 2)
        assertEquals("Line 2\nLine 1\nLine 3", cursorMoved.text)
        assertEquals(9, cursorMoved.newSelectionStart)
        assertEquals(9, cursorMoved.newSelectionEnd)
    }

    @Test
    fun moveSelectedLinesDown_movesMultiLineSelectionAndHandlesTrailingNewline() {
        val text = "Alpha\nBeta\nGamma\nDelta"
        // Partial multi-line selection spanning "Beta" and "Gamma": "ta\nGam" (8..14)
        val result = TextDragReorderHelper.moveSelectedLinesDown(text, 8, 14)
        assertEquals("Alpha\nDelta\nBeta\nGamma", result.text)
        assertEquals("ta\nGam", result.text.substring(result.newSelectionStart, result.newSelectionEnd))
        assertEquals(14, result.newSelectionStart)
        assertEquals(20, result.newSelectionEnd)

        // Selection including trailing newline "Gamma\n" (11..17) moving down to become the last line
        val toLastLine = TextDragReorderHelper.moveSelectedLinesDown(text, 11, 17)
        assertEquals("Alpha\nBeta\nDelta\nGamma", toLastLine.text)
        assertEquals(
            "Gamma",
            toLastLine.text.substring(toLastLine.newSelectionStart, toLastLine.newSelectionEnd)
        )
    }

    @Test
    fun moveSelectedLinesDown_atLastLineIsNoOp() {
        val text = "Alpha\nBeta\nGamma"
        // Reversed selection on last line
        val singleLineBottom = TextDragReorderHelper.moveSelectedLinesDown(text, 15, 12)
        assertEquals(text, singleLineBottom.text)
        assertEquals(12, singleLineBottom.newSelectionStart)
        assertEquals(15, singleLineBottom.newSelectionEnd)

        // Multi-line selection extending into last line
        val multiLineBottom = TextDragReorderHelper.moveSelectedLinesDown(text, 6, 16)
        assertEquals(text, multiLineBottom.text)
        assertEquals(6, multiLineBottom.newSelectionStart)
        assertEquals(16, multiLineBottom.newSelectionEnd)

        // Empty document
        val empty = TextDragReorderHelper.moveSelectedLinesDown("", 0, 0)
        assertEquals("", empty.text)
        assertEquals(0, empty.newSelectionStart)
        assertEquals(0, empty.newSelectionEnd)
    }

    @Test
    fun addTextBox_insertsAttachmentAndRoundTripsThroughBackupCodec() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeRecognizer(),
            aiService = FakeAiService()
        )
        val note = coordinator.createNewNote("Architecture", "Main notes")

        val addResult = coordinator.addTextBox(
            initialText = "Callout: review latency budget",
            posX = 72f,
            posY = 210f
        )
        assertTrue(addResult.isSuccess)
        assertEquals("Added floating text box.", coordinator.uiState.value.statusMessage)

        val attachments = repository.getAllAttachmentsSnapshot()
        assertEquals(1, attachments.size)
        val box = attachments.single()
        assertEquals(note.id, box.noteId)
        assertEquals(AttachmentType.TEXT_BOX.name, box.type)
        assertEquals("Callout: review latency budget", box.uriOrUrl)
        assertEquals("Text Box", box.label)
        assertEquals(72f, box.posX, 0.01f)
        assertEquals(210f, box.posY, 0.01f)
        assertEquals(260f, box.widthDp, 0.01f)
        assertEquals(120f, box.heightDp, 0.01f)

        // Round-trip through BackupCodec
        val backupJson = coordinator.createBackupJson()
        val decoded = BackupCodec.decode(backupJson)
        assertEquals(1, decoded.notes.size)
        assertEquals(1, decoded.attachments.size)
        val restoredBox = decoded.attachments.single()
        assertEquals(AttachmentType.TEXT_BOX.name, restoredBox.type)
        assertEquals("Callout: review latency budget", restoredBox.uriOrUrl)
        assertEquals("Text Box", restoredBox.label)
        assertEquals(72f, restoredBox.posX, 0.01f)
        assertEquals(210f, restoredBox.posY, 0.01f)
        assertEquals(260f, restoredBox.widthDp, 0.01f)
        assertEquals(120f, restoredBox.heightDp, 0.01f)
    }

    @Test
    fun addTextBox_failsWhenNoActiveNoteSelected() = runTest {
        val coordinator = NotesCoordinator(
            repository = InMemoryNoteRepository(),
            recognizer = FakeRecognizer(),
            aiService = FakeAiService()
        )
        val result = coordinator.addTextBox("Orphan box")
        assertTrue(result.isFailure)
    }

    @Test
    fun askAi_includesNonBlankFloatingTextBoxesForActiveNoteOnly() = runTest {
        val repository = InMemoryNoteRepository()
        val aiService = FakeAiService(reply = "Combined insight")
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeRecognizer(),
            aiService = aiService
        )

        val otherNote = coordinator.createNewNote("Other Note", "Unrelated body")
        coordinator.addTextBox("Should not leak into active note")

        val activeNote = coordinator.createNewNote("Sprint Plan", "Core deliverables")
        assertTrue(activeNote.id != otherNote.id)
        coordinator.addTextBox("Action item: benchmark PDF export")
        coordinator.addTextBox("   ") // Blank box should be omitted
        coordinator.addTextBox("Owner: Mobile Team")

        val result = coordinator.askAi("Summarize everything")
        assertTrue(result.isSuccess)
        assertEquals("Combined insight", coordinator.uiState.value.aiResponse)
        assertEquals(1, aiService.calls.size)

        val captured = aiService.calls.single()
        assertEquals("Sprint Plan", captured.noteTitle)
        assertEquals(
            "Core deliverables\n\n[Floating Text Boxes]\nAction item: benchmark PDF export\nOwner: Mobile Team",
            captured.noteBody
        )
        assertFalse(captured.noteBody.contains("Should not leak"))
    }

    @Test
    fun askAi_withoutTextBoxesPreservesExactNoteBody() = runTest {
        val repository = InMemoryNoteRepository()
        val aiService = FakeAiService(reply = "Plain summary")
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeRecognizer(),
            aiService = aiService
        )

        coordinator.createNewNote("Daily Log", "Finished stylus smoothing.")
        val result = coordinator.askAi("Summarize")
        assertTrue(result.isSuccess)
        assertEquals(1, aiService.calls.size)
        assertEquals("Finished stylus smoothing.", aiService.calls.single().noteBody)
    }
}

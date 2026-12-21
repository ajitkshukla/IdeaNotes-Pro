package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.DictationRequest
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for v3.1.7 live inline dictation session management
 * in [NotesCoordinator] backed by [InMemoryNoteRepository].
 */
class LiveDictationSessionTest {

    private class FakeHandwritingRecognitionService : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private class FakeAiAssistantService : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("")
    }

    private fun createCoordinator(repository: InMemoryNoteRepository): NotesCoordinator =
        NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

    @Test
    fun beginDictationAt_andMultiplePartials_replaceLiveSpanInPlaceAtExactCaretWithoutDuplication() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = createCoordinator(repository)
        val note = coordinator.createNewNote(
            initialTitle = "Dictation Note",
            initialBody = "Hello world"
        )

        // Place caret immediately after "Hello" (offset 5)
        coordinator.beginDictationAt(5)
        assertEquals(5, coordinator.uiState.value.dictationCaretOffset)

        coordinator.updateDictationPartial("big")
        assertEquals("Hello big world", coordinator.uiState.value.body)
        assertEquals(9, coordinator.uiState.value.dictationCaretOffset)

        coordinator.updateDictationPartial("big green")
        assertEquals("Hello big green world", coordinator.uiState.value.body)

        coordinator.updateDictationPartial("big green apple")
        assertEquals("Hello big green apple world", coordinator.uiState.value.body)

        // Live partials should not prematurely persist before commit or session end
        assertEquals("Hello world", repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun commitDictationSegment_persistsFinalizedSegmentAndAdvancesAnchorForConsecutivePhrases() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = createCoordinator(repository)
        val note = coordinator.createNewNote(
            initialTitle = "Consecutive Dictation",
            initialBody = "Intro."
        )

        coordinator.beginDictationAt(6)

        // First spoken phrase: partial followed by final commit
        coordinator.updateDictationPartial("first")
        assertEquals("Intro. First", coordinator.uiState.value.body)

        coordinator.commitDictationSegment("first phrase.")
        assertEquals("Intro. First phrase.", coordinator.uiState.value.body)
        assertEquals("Intro. First phrase.", repository.getNoteById(note.id)!!.body)

        // Second consecutive spoken phrase appends cleanly after advanced anchor with smart spacing & capitalization
        coordinator.updateDictationPartial("second")
        assertEquals("Intro. First phrase. Second", coordinator.uiState.value.body)

        coordinator.commitDictationSegment("second phrase")
        assertEquals("Intro. First phrase. Second phrase", coordinator.uiState.value.body)
        assertEquals("Intro. First phrase. Second phrase", repository.getNoteById(note.id)!!.body)

        // Punctuation-leading segment attaches without an extra leading space
        coordinator.commitDictationSegment("!")
        assertEquals("Intro. First phrase. Second phrase!", coordinator.uiState.value.body)
        assertEquals("Intro. First phrase. Second phrase!", repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun endDictationSession_persistsRemainingLivePartialAndResetsAnchorState() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = createCoordinator(repository)
        val note = coordinator.createNewNote(
            initialTitle = "End Session Note",
            initialBody = "Alpha beta"
        )

        coordinator.beginDictationAt(5)
        coordinator.updateDictationPartial("gamma")
        assertEquals("Alpha gamma beta", coordinator.uiState.value.body)
        assertEquals("Alpha beta", repository.getNoteById(note.id)!!.body)

        // Ending the session persists the live partial span and resets anchor state
        coordinator.endDictationSession()
        assertEquals(null, coordinator.uiState.value.dictationCaretOffset)
        assertEquals("Alpha gamma beta", coordinator.uiState.value.body)
        assertEquals("Alpha gamma beta", repository.getNoteById(note.id)!!.body)

        // A subsequent dictation call without beginDictationAt should append at the end, proving anchor was reset
        coordinator.commitDictationSegment("omega")
        assertEquals("Alpha gamma beta omega", coordinator.uiState.value.body)
        assertEquals("Alpha gamma beta omega", repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun beginDictationAt_emptyNoteAndOutOfBoundsOffsets_clampsAndCapitalizesStart() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = createCoordinator(repository)
        val note = coordinator.createNewNote(
            initialTitle = "Empty Note",
            initialBody = ""
        )

        coordinator.beginDictationAt(-10)
        coordinator.commitDictationSegment("hello world.")
        assertEquals("Hello world.", coordinator.uiState.value.body)
        assertEquals("Hello world.", repository.getNoteById(note.id)!!.body)

        // Offset past body length clamps to end of body
        coordinator.beginDictationAt(999)
        coordinator.commitDictationSegment("next sentence")
        assertEquals("Hello world. Next sentence", coordinator.uiState.value.body)
        assertEquals("Hello world. Next sentence", repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun switchingNotes_flushesPartialOnceAndRejectsOldCallbacksEvenAfterReturning() = runTest {
        val repository = InMemoryNoteRepository()
        val editor = createCoordinator(repository)
        val b = editor.createNewNote(initialTitle = "B", initialBody = "Keep this")
        val a = editor.createNewNote(initialTitle = "A", initialBody = "Hello world")
        val old = requireNotNull(editor.beginDictationAt(5))
        editor.updateDictationPartial("green", old)

        editor.selectNoteByIdAsync(b.id)
        assertEquals(null, editor.uiState.value.dictationCaretOffset)
        editor.updateDictationPartial("late", old)
        editor.commitDictationSegment("green", old) // stop() replays the last partial
        editor.endDictationSession(old)
        assertEquals(false, editor.commitFallbackDictation("wrong", old))
        assertEquals("Keep this", editor.uiState.value.body)
        editor.flushPendingAutosave()

        val reopened = createCoordinator(repository)
        reopened.selectNoteByIdAsync(a.id)
        assertEquals("Hello green world", reopened.uiState.value.body)
        assertEquals("Keep this", repository.getNoteById(b.id)!!.body)

        editor.selectNoteByIdAsync(a.id)
        val fresh = requireNotNull(editor.beginDictationAt(5))
        editor.updateDictationPartial("bright", fresh)
        editor.endDictationSession(old)
        editor.commitDictationSegment("wrong", old)
        editor.commitDictationSegment("very bright", fresh)
        assertEquals("Hello very bright green world", repository.getNoteById(a.id)!!.body)
    }

    @Test
    fun fallbackUsesOriginalCursorOnlyWhileTheSessionOwnsTheEditor() = runTest {
        val repository = InMemoryNoteRepository()
        val editor = createCoordinator(repository)
        val note = editor.createNewNote(initialTitle = "A", initialBody = "Hello world")
        val previous = requireNotNull(editor.beginDictationAt(0))
        val active = requireNotNull(editor.beginDictationAt(5))
        assertEquals(false, editor.commitFallbackDictation("wrong", previous))
        assertEquals(true, editor.commitFallbackDictation("dear", active))
        assertEquals("Hello dear world", repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun automaticFallbackAfterStopCannotRebindTheOriginalRequestToAnotherNote() = runTest {
        val repository = InMemoryNoteRepository()
        val editor = createCoordinator(repository)
        val b = editor.createNewNote(initialTitle = "B", initialBody = "Keep this")
        editor.createNewNote(initialTitle = "A", initialBody = "Original")
        val request = DictationRequest(editor)
        request.begin(0)
        editor.selectNoteByIdAsync(b.id)
        editor.endDictationSession(request.live)
        request.stopLive()
        assertEquals(null, request.takeFallback())
        assertEquals("Keep this", repository.getNoteById(b.id)!!.body)

        request.begin(4)
        editor.endDictationSession(request.live)
        request.stopLive()
        val fresh = requireNotNull(request.takeFallback())
        assertEquals(null, request.takeFallback())
        assertEquals(true, editor.commitFallbackDictation("only", fresh))
        assertEquals("Keep only this", repository.getNoteById(b.id)!!.body)
    }

    @Test
    fun fallbackAfterManualEditAppendsInsteadOfReusingTheOldCursor() = runTest {
        val repository = InMemoryNoteRepository()
        val editor = createCoordinator(repository)
        val note = editor.createNewNote(initialTitle = "A", initialBody = "Keep this")
        val request = DictationRequest(editor)
        request.begin(4)
        editor.endDictationSession(request.live)
        request.stopLive()
        val session = requireNotNull(request.takeFallback())
        editor.updateBodyInMemory("Changed text")
        assertEquals(true, editor.commitFallbackDictation("only", session))
        assertEquals("Changed text only", repository.getNoteById(note.id)!!.body)
    }
}

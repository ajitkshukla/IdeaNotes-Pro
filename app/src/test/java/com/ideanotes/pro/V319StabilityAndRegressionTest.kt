package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 stability & regression test suite for IdeaNotes Pro v3.1.9 (versionCode = 52)
 * covering [NotesCoordinator] dictation mutex serialization, fallback dictation, autosave dirty
 * tracking, mid-sentence trailing spacing, manual edit span reset, partial-column AUDIO updates,
 * empty/split-view backup restore, and undo/redo preview clearing.
 */
class V319StabilityAndRegressionTest {

    private class FakeRecognizer(
        var nextText: String = "hello"
    ) : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success(nextText)
    }

    private class FakeAi : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("ok")
    }

    private class SpyAttachmentRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {
        var updateAttachmentCalls = 0
        var updateAttachmentGeometryCalls = 0
        var updateAttachmentContentCalls = 0

        fun resetCounters() {
            updateAttachmentCalls = 0
            updateAttachmentGeometryCalls = 0
            updateAttachmentContentCalls = 0
        }

        override suspend fun updateAttachment(attachment: AttachmentEntity) {
            updateAttachmentCalls++
            delegate.updateAttachment(attachment)
        }

        override suspend fun updateAttachmentGeometry(
            attachmentId: Long,
            posX: Float,
            posY: Float,
            widthDp: Float,
            heightDp: Float
        ) {
            updateAttachmentGeometryCalls++
            delegate.updateAttachmentGeometry(attachmentId, posX, posY, widthDp, heightDp)
        }

        override suspend fun updateAttachmentContent(
            attachmentId: Long,
            uriOrUrl: String,
            label: String
        ) {
            updateAttachmentContentCalls++
            delegate.updateAttachmentContent(attachmentId, uriOrUrl, label)
        }
    }

    private fun penStroke(
        x0: Float = 20f,
        y0: Float = 40f,
        x1: Float = 140f,
        y1: Float = 40f,
        t0: Long = 100L
    ): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 4f,
        points = listOf(
            InkPoint(x0, y0, t0),
            InkPoint(x1, y1, t0 + 20L)
        )
    )

    @Test
    fun dictationMutex_serializesConcurrentPartialsAndCommitsWithoutCorruption() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())
        val note = coordinator.createNewNote(initialTitle = "Mutex", initialBody = "Start.")

        coordinator.beginDictationAt(6)
        val jobs = (1..10).map { idx ->
            async {
                coordinator.commitDictationSegment("word$idx")
            }
        }
        jobs.awaitAll()

        val finalBody = coordinator.uiState.value.body
        for (idx in 1..10) {
            assertTrue("Expected word$idx in serialized body: $finalBody", finalBody.contains("word$idx", ignoreCase = true))
        }
        assertEquals(finalBody, repo.getNoteById(note.id)!!.body)
    }

    @Test
    fun commitFallbackDictation_usesActiveAnchorOrCursorOffsetAndResetsSpan() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())
        val note = coordinator.createNewNote(initialTitle = "Fallback", initialBody = "Hello world")

        // 1. With no active anchor, uses explicit cursorOffset (5 -> right after "Hello")
        coordinator.commitFallbackDictation("dear", cursorOffset = 5)
        assertEquals("Hello dear world", coordinator.uiState.value.body)
        assertEquals("Hello dear world", repo.getNoteById(note.id)!!.body)

        // 2. Empty segment is a no-op
        coordinator.commitFallbackDictation("", cursorOffset = 0)
        assertEquals("Hello dear world", coordinator.uiState.value.body)

        // 3. When an active partial span exists, fallback replaces the live span and resets anchor
        coordinator.beginDictationAt(0)
        coordinator.updateDictationPartial("temp")
        assertEquals("Temp Hello dear world", coordinator.uiState.value.body)

        coordinator.commitFallbackDictation("final", cursorOffset = 999)
        assertEquals("Final Hello dear world", coordinator.uiState.value.body)
        assertEquals("Final Hello dear world", repo.getNoteById(note.id)!!.body)

        // 4. Subsequent fallback with null cursorOffset appends at end because anchor was reset
        coordinator.commitFallbackDictation("done", cursorOffset = null)
        assertEquals("Final Hello dear world done", coordinator.uiState.value.body)
    }

    @Test
    fun updateDictationPartial_setsHasPendingAutosaveAndFlushPersistsIt() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())
        val note = coordinator.createNewNote(initialTitle = "Autosave", initialBody = "Base")

        assertFalse(coordinator.hasPendingAutosave)
        coordinator.beginDictationAt(4)
        coordinator.updateDictationPartial("drafting")

        assertTrue("updateDictationPartial must mark hasPendingAutosave = true", coordinator.hasPendingAutosave)
        assertEquals("Base drafting", coordinator.uiState.value.body)
        assertEquals("Base", repo.getNoteById(note.id)!!.body)

        coordinator.flushPendingAutosave()
        assertFalse(coordinator.hasPendingAutosave)
        assertEquals("Base drafting", repo.getNoteById(note.id)!!.body)
    }

    @Test
    fun prepareDictationInsertion_addsTrailingSpaceMidSentenceBeforeNonWhitespace() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())
        coordinator.createNewNote(initialTitle = "Spacing", initialBody = "HelloWorld")

        // Insert right between "Hello" and "World" (offset 5, next char is 'W' which is non-whitespace)
        coordinator.beginDictationAt(5)
        coordinator.commitDictationSegment("brave")
        assertEquals("Hello brave World", coordinator.uiState.value.body)

        // Insert at offset 0 before "Hello" (next char is 'H' -> trailing space added, no leading space)
        coordinator.beginDictationAt(0)
        coordinator.commitDictationSegment("oh")
        assertEquals("Oh Hello brave World", coordinator.uiState.value.body)
    }

    @Test
    fun manualUpdateBodyInMemory_resetsActiveDictationSpan() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())
        coordinator.createNewNote(initialTitle = "ResetSpan", initialBody = "Alpha beta")

        coordinator.beginDictationAt(5)
        coordinator.updateDictationPartial("mid")
        assertEquals("Alpha mid beta", coordinator.uiState.value.body)

        // User manually edits body -> must reset dictation anchor & live span
        coordinator.updateBodyInMemory("Completely new text")
        assertEquals("Completely new text", coordinator.uiState.value.body)

        // Next dictation commit must append at end rather than slicing into stale offset 5
        coordinator.commitDictationSegment("appended")
        assertEquals("Completely new text appended", coordinator.uiState.value.body)
    }

    @Test
    fun audioAttachment_partialColumnUpdatePreservesGeometryOnRenameAndLabelOnDrag() = runTest {
        val spyRepo = SpyAttachmentRepository()
        val coordinator = NotesCoordinator(spyRepo, FakeRecognizer(), FakeAi())
        val note = coordinator.createNewNote(initialTitle = "Audio Note", initialBody = "")

        val audioId = coordinator.addAttachment(
            type = AttachmentType.AUDIO,
            uriOrUrl = "/data/audio/memo_1.m4a",
            label = "Voice Memo (1:00 PM)",
            posX = 48f,
            posY = 120f
        ).getOrThrow()

        val initial = spyRepo.getAttachmentsForNote(note.id).single { it.id == audioId }

        // 1. Rename only -> must call updateAttachmentContent and preserve posX/posY
        spyRepo.resetCounters()
        coordinator.updateAttachment(initial.copy(label = "Sprint Standup Memo"))
        assertEquals(1, spyRepo.updateAttachmentContentCalls)
        assertEquals(0, spyRepo.updateAttachmentGeometryCalls)
        assertEquals(0, spyRepo.updateAttachmentCalls)

        val afterRename = spyRepo.getAttachmentsForNote(note.id).single { it.id == audioId }
        assertEquals("Sprint Standup Memo", afterRename.label)
        assertEquals(48f, afterRename.posX, 0.001f)
        assertEquals(120f, afterRename.posY, 0.001f)

        // 2. Drag only -> must call updateAttachmentGeometry and preserve renamed label
        spyRepo.resetCounters()
        coordinator.updateAttachment(afterRename.copy(posX = 310f, posY = 420f))
        assertEquals(0, spyRepo.updateAttachmentContentCalls)
        assertEquals(1, spyRepo.updateAttachmentGeometryCalls)
        assertEquals(0, spyRepo.updateAttachmentCalls)

        val afterDrag = spyRepo.getAttachmentsForNote(note.id).single { it.id == audioId }
        assertEquals("Sprint Standup Memo", afterDrag.label)
        assertEquals(310f, afterDrag.posX, 0.001f)
        assertEquals(420f, afterDrag.posY, 0.001f)

        // 3. No-op update -> zero DB writes
        spyRepo.resetCounters()
        coordinator.updateAttachment(afterDrag)
        assertEquals(0, spyRepo.updateAttachmentContentCalls)
        assertEquals(0, spyRepo.updateAttachmentGeometryCalls)
        assertEquals(0, spyRepo.updateAttachmentCalls)
    }

    @Test
    fun restoreBackupPayload_emptyBackupCreatesFreshNoteAndClearsSplitReferenceNoteId() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())

        val note1 = coordinator.createNewNote(initialTitle = "Primary", initialBody = "One")
        val note2 = coordinator.createNewNote(initialTitle = "Reference", initialBody = "Two")
        coordinator.toggleSplitView(defaultRefNoteId = note1.id)
        assertEquals(note1.id, coordinator.uiState.value.splitReferenceNoteId)
        assertTrue(note2.id != note1.id)

        // Restoring an empty backup must clear splitReferenceNoteId and create a fresh active note
        coordinator.restoreBackupPayload(notes = emptyList(), attachments = emptyList())
        assertNull(
            "restoreBackupPayload must clear splitReferenceNoteId",
            coordinator.uiState.value.splitReferenceNoteId
        )
        assertNotNull(
            "Empty backup restore must create and select a fresh note",
            coordinator.uiState.value.activeNoteId
        )
        val freshNoteId = coordinator.uiState.value.activeNoteId!!
        assertTrue(
            "Empty backup restore must create a fresh note distinct from prior notes",
            freshNoteId != note1.id && freshNoteId != note2.id
        )
        assertEquals(3, repo.getAllNotesSnapshot().size)

        // Also verify non-empty restore clears splitReferenceNoteId
        val activeAfterEmpty = coordinator.uiState.value.activeNoteId!!
        coordinator.selectSplitReferenceNote(activeAfterEmpty)
        assertEquals(activeAfterEmpty, coordinator.uiState.value.splitReferenceNoteId)

        val restoredNote = NoteEntity(id = 42L, title = "Restored", body = "Hello")
        coordinator.restoreBackupPayload(notes = listOf(restoredNote), attachments = emptyList())
        assertNull(coordinator.uiState.value.splitReferenceNoteId)
        assertEquals(42L, coordinator.uiState.value.activeNoteId)
        assertEquals("Restored", coordinator.uiState.value.title)
    }

    @Test
    fun undoStrokeAndRedoStroke_clearHandwritingPreviewMathPreviewAndDetectedTable() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = FakeRecognizer(nextText = "2 + 3")
        val coordinator = NotesCoordinator(repo, recognizer, FakeAi())
        coordinator.createNewNote(initialTitle = "UndoPreview", initialBody = "")

        coordinator.addStroke(penStroke(20f, 40f, 140f, 40f, t0 = 100L))
        coordinator.addStroke(penStroke(20f, 90f, 140f, 90f, t0 = 200L))
        coordinator.refreshHandwritingPreview()

        assertEquals("2 + 3", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("2 + 3 = 5", coordinator.uiState.value.mathSolutionPreview)

        // Undo must clear previews & detectedTable
        coordinator.undoStroke()
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("", coordinator.uiState.value.mathSolutionPreview)
        assertNull(coordinator.uiState.value.detectedTable)

        // Refresh preview on remaining stroke, then redo -> redo must also clear previews
        coordinator.refreshHandwritingPreview()
        assertEquals("2 + 3", coordinator.uiState.value.liveHandwritingPreview)

        coordinator.redoStroke()
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("", coordinator.uiState.value.mathSolutionPreview)
        assertNull(coordinator.uiState.value.detectedTable)
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesIntegrationTest {

    private class FakeHandwritingRecognitionService(
        override val languageTag: String = "en-US",
        var nextResult: Result<String> = Result.success("")
    ) : HandwritingRecognitionService {
        val capturedStrokesHistory = mutableListOf<List<InkStroke>>()

        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
            capturedStrokesHistory.add(strokes)
            return nextResult
        }
    }

    private data class AiRequestRecord(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private class FakeAiAssistantService(
        var nextResult: Result<String> = Result.success("")
    ) : AiAssistantService {
        val capturedRequests = mutableListOf<AiRequestRecord>()

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            capturedRequests.add(AiRequestRecord(noteTitle, noteBody, userPrompt))
            return nextResult
        }
    }

    private fun penStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        timestampStart: Long = 1000L,
        colorArgb: Long = 0xFF1A1C1EL,
        width: Float = 4f
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = width,
        isHighlighter = false,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestampStart, pressure = 0.6f),
            InkPoint(x = (startX + endX) / 2f, y = (startY + endY) / 2f, timestamp = timestampStart + 10L, pressure = 0.7f),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 20L, pressure = 0.5f)
        )
    )

    private fun highlighterStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        timestampStart: Long = 2000L,
        colorArgb: Long = 0x80FFEB3BL,
        width: Float = 20f
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = width,
        isHighlighter = true,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestampStart, pressure = 0.8f),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 20L, pressure = 0.8f)
        )
    )

    @Test
    fun fullNoteLifecycle_initializeEditSwitchAndDeleteWithCascadeAttachments() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        // 1. Initialize empty repository -> creates and selects Welcome note
        val welcomeNote = coordinator.initializeIfEmpty()
        assertEquals("Welcome to IdeaNotes Pro", welcomeNote.title)
        assertEquals(welcomeNote.id, coordinator.activeNoteId.value)
        assertEquals(welcomeNote.id, coordinator.uiState.value.activeNoteId)
        assertEquals(1, repository.getAllNotesSnapshot().size)

        // Calling initializeIfEmpty() again does not duplicate notes
        val reinitialized = coordinator.initializeIfEmpty()
        assertEquals(welcomeNote.id, reinitialized.id)
        assertEquals(1, repository.getAllNotesSnapshot().size)

        // 2. Keyboard title and body editing persists to repository
        coordinator.updateTitle("Q4 Product Roadmap")
        coordinator.updateBody("Milestone 1: Stylus engine")
        coordinator.appendToBody("Milestone 2: Cloud sync")

        val persistedFirst = repository.getNoteById(welcomeNote.id)
        assertNotNull(persistedFirst)
        assertEquals("Q4 Product Roadmap", persistedFirst!!.title)
        assertEquals("Milestone 1: Stylus engine\nMilestone 2: Cloud sync", persistedFirst.body)
        assertEquals("Q4 Product Roadmap", coordinator.uiState.value.title)
        assertEquals("Milestone 1: Stylus engine\nMilestone 2: Cloud sync", coordinator.uiState.value.body)

        // Attach items to the first note
        val firstAttachmentId = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "https://ideanotes.example/roadmap",
            label = "Roadmap Doc"
        ).getOrThrow()
        val secondAttachmentId = coordinator.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "content://media/images/42",
            label = "Architecture Sketch"
        ).getOrThrow()
        assertEquals(2, repository.getAllAttachmentsSnapshot().size)

        // 3. Create a second note and switch between notes
        val secondNote = coordinator.createNewNote(
            initialTitle = "Sprint Retro",
            initialBody = "Keep velocity steady"
        )
        assertEquals(secondNote.id, coordinator.activeNoteId.value)
        assertEquals("Sprint Retro", coordinator.uiState.value.title)
        assertEquals("Keep velocity steady", coordinator.uiState.value.body)

        val survivingAttachmentId = coordinator.addAttachment(
            type = AttachmentType.AUDIO,
            uriOrUrl = "file:///recordings/retro.m4a",
            label = "Retro Audio"
        ).getOrThrow()
        assertEquals(3, repository.getAllAttachmentsSnapshot().size)

        // Switch back to the first note and verify state reloads cleanly
        val reloadedFirst = repository.getNoteById(welcomeNote.id)!!
        coordinator.selectNote(reloadedFirst)
        assertEquals(welcomeNote.id, coordinator.activeNoteId.value)
        assertEquals("Q4 Product Roadmap", coordinator.uiState.value.title)
        assertEquals("Milestone 1: Stylus engine\nMilestone 2: Cloud sync", coordinator.uiState.value.body)
        assertNull(coordinator.uiState.value.statusMessage)

        // 4. Delete active (first) note -> CASCADE removes its 2 attachments and switches to remaining note
        coordinator.deleteNote(reloadedFirst)

        assertNull(repository.getNoteById(welcomeNote.id))
        val remainingNotes = repository.getAllNotesSnapshot()
        assertEquals(1, remainingNotes.size)
        assertEquals(secondNote.id, remainingNotes.first().id)
        assertEquals(secondNote.id, coordinator.activeNoteId.value)
        assertEquals("Sprint Retro", coordinator.uiState.value.title)

        val remainingAttachments = repository.getAllAttachmentsSnapshot()
        assertEquals(1, remainingAttachments.size)
        assertEquals(survivingAttachmentId, remainingAttachments.first().id)
        assertEquals(secondNote.id, remainingAttachments.first().noteId)
        assertTrue(remainingAttachments.none { it.id == firstAttachmentId || it.id == secondAttachmentId })

        // 5. Deleting the last note creates a fresh empty note and cascades remaining attachment
        coordinator.deleteNote(remainingNotes.first())
        assertTrue(repository.getAllAttachmentsSnapshot().isEmpty())
        val afterLastDelete = repository.getAllNotesSnapshot()
        assertEquals(1, afterLastDelete.size)
        assertEquals(afterLastDelete.first().id, coordinator.activeNoteId.value)
        assertEquals("", coordinator.uiState.value.title)
        assertEquals("", coordinator.uiState.value.body)
    }

    @Test
    fun stylusInkAndOcrWorkflow_drawEraseUndoRedoAndConvertExcludingHighlighters() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeRecognizer = FakeHandwritingRecognitionService(
            nextResult = Result.success("Action: Ship release candidate")
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = fakeRecognizer,
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(
            initialTitle = "Stylus Scratchpad",
            initialBody = "Header line"
        )

        val strokeA = penStroke(startX = 10f, startY = 10f, endX = 50f, endY = 10f, timestampStart = 100L)
        val strokeB = penStroke(startX = 200f, startY = 200f, endX = 260f, endY = 200f, timestampStart = 200L)
        val highlight = highlighterStroke(startX = 195f, startY = 200f, endX = 265f, endY = 200f, timestampStart = 300L)

        // Add pen and highlighter strokes
        coordinator.addStroke(strokeA)
        coordinator.addStroke(strokeB)
        coordinator.addStroke(highlight)

        assertEquals(3, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.canUndo)
        assertFalse(coordinator.uiState.value.canRedo)

        // Verify strokes persisted in repository JSON
        val persistedAfterAdd = StrokeJsonCodec.decode(repository.getNoteById(note.id)!!.inkStrokesJson)
        assertEquals(3, persistedAfterAdd.size)

        // Erase near strokeA's coordinate -> removes strokeA only
        coordinator.eraseAt(x = 30f, y = 12f, radius = 10f)
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.strokes.none { it == strokeA })
        assertTrue(coordinator.uiState.value.strokes.contains(strokeB))
        assertTrue(coordinator.uiState.value.strokes.contains(highlight))

        // Undo erase -> restores strokeA
        coordinator.undoStroke()
        assertEquals(3, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.strokes.contains(strokeA))
        assertTrue(coordinator.uiState.value.canRedo)

        // Redo erase -> removes strokeA again
        coordinator.redoStroke()
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertFalse(coordinator.uiState.value.canRedo)
        assertEquals(2, StrokeJsonCodec.decode(repository.getNoteById(note.id)!!.inkStrokesJson).size)

        // Convert handwriting to text -> highlighters excluded, recognized text appended & persisted
        val ocrResult = coordinator.convertHandwritingToText(clearCanvasAfter = false)
        assertTrue(ocrResult.isSuccess)
        assertEquals("Action: Ship release candidate", ocrResult.getOrNull())
        assertFalse(coordinator.uiState.value.isConvertingHandwriting)
        assertEquals("Converted handwriting to text.", coordinator.uiState.value.statusMessage)

        // Assert recognizer received only non-highlighter strokes
        assertEquals(1, fakeRecognizer.capturedStrokesHistory.size)
        val sentToOcr = fakeRecognizer.capturedStrokesHistory.single()
        assertEquals(1, sentToOcr.size)
        assertTrue(sentToOcr.none { it.isHighlighter })
        assertEquals(strokeB, sentToOcr.first())

        // Assert recognized text appended to UI state and persisted in repository
        val expectedBody = "Header line\nAction: Ship release candidate"
        assertEquals(expectedBody, coordinator.uiState.value.body)
        assertEquals(expectedBody, repository.getNoteById(note.id)!!.body)
        // Canvas strokes remain intact because clearCanvasAfter = false
        assertEquals(2, coordinator.uiState.value.strokes.size)
    }

    @Test
    fun multimediaAndLinkAttachmentWorkflow_normalizeRejectUnsafeAttachMediaAndRemove() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(initialTitle = "Research Links", initialBody = "References")

        // 1. Normalize bare web link: example.com/docs -> https://example.com/docs
        val linkResult = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "example.com/docs",
            label = ""
        )
        assertTrue(linkResult.isSuccess)
        val linkAttachment = repository.getAllAttachmentsSnapshot().single { it.id == linkResult.getOrThrow() }
        assertEquals(note.id, linkAttachment.noteId)
        assertEquals(AttachmentType.LINK.name, linkAttachment.type)
        assertEquals("https://example.com/docs", linkAttachment.uriOrUrl)
        assertEquals("example.com/docs", linkAttachment.label)

        // 2. Reject unsafe javascript:alert(1) link with informative status message
        val unsafeResult = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "javascript:alert(1)",
            label = "Malicious Link"
        )
        assertTrue(unsafeResult.isFailure)
        assertTrue(unsafeResult.exceptionOrNull() is IllegalArgumentException)
        val status = coordinator.uiState.value.statusMessage
        assertNotNull(status)
        assertTrue(status!!.contains("javascript", ignoreCase = true))
        assertTrue(status.contains("Unsupported URL scheme", ignoreCase = true))
        assertEquals(1, repository.getAllAttachmentsSnapshot().size)

        // 3. Attach image, video, and audio
        val imageId = coordinator.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "content://media/external/images/101",
            label = "Diagram.png"
        ).getOrThrow()
        val videoId = coordinator.addAttachment(
            type = AttachmentType.VIDEO,
            uriOrUrl = "content://media/external/video/202",
            label = "Walkthrough.mp4"
        ).getOrThrow()
        val audioId = coordinator.addAttachment(
            type = AttachmentType.AUDIO,
            uriOrUrl = "file:///storage/emulated/0/IdeaNotes/memo.m4a",
            label = ""
        ).getOrThrow()

        val allAttachments = repository.getAllAttachmentsSnapshot()
        assertEquals(4, allAttachments.size)
        val byId = allAttachments.associateBy { it.id }

        assertEquals(AttachmentType.IMAGE.name, byId[imageId]?.type)
        assertEquals("Diagram.png", byId[imageId]?.label)

        assertEquals(AttachmentType.VIDEO.name, byId[videoId]?.type)
        assertEquals("Walkthrough.mp4", byId[videoId]?.label)

        assertEquals(AttachmentType.AUDIO.name, byId[audioId]?.type)
        assertEquals(AttachmentType.AUDIO.name, byId[audioId]?.label)

        // 4. Remove video attachment and verify remaining attachments stay intact
        coordinator.removeAttachment(byId[videoId]!!)
        val afterRemoval = repository.getAllAttachmentsSnapshot()
        assertEquals(3, afterRemoval.size)
        assertTrue(afterRemoval.none { it.id == videoId })
        assertTrue(afterRemoval.any { it.id == linkAttachment.id })
        assertTrue(afterRemoval.any { it.id == imageId })
        assertTrue(afterRemoval.any { it.id == audioId })
    }

    @Test
    fun backupAndRestoreRoundTrip_survivesAcrossFreshInstancesAndRejectsTamperedJson() = runTest {
        // Source coordinator + repository
        val sourceRepository = InMemoryNoteRepository()
        val sourceCoordinator = NotesCoordinator(
            repository = sourceRepository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        val noteOne = sourceCoordinator.createNewNote(
            initialTitle = "Design Spec",
            initialBody = "Full-width tablet layout"
        )
        val noteOnePen = penStroke(12f, 24f, 88f, 96f, timestampStart = 500L, colorArgb = 0xFF0055FFL, width = 6f)
        val noteOneHighlighter = highlighterStroke(10f, 20f, 90f, 20f, timestampStart = 600L)
        sourceCoordinator.addStroke(noteOnePen)
        sourceCoordinator.addStroke(noteOneHighlighter)
        sourceCoordinator.addAttachment(AttachmentType.LINK, "kotlinlang.org/docs", "Kotlin Docs").getOrThrow()
        sourceCoordinator.addAttachment(AttachmentType.IMAGE, "content://media/images/7", "Mockup").getOrThrow()

        val noteTwo = sourceCoordinator.createNewNote(
            initialTitle = "Meeting Notes",
            initialBody = "Sync with QA on Friday"
        )
        val noteTwoPen = penStroke(300f, 400f, 350f, 450f, timestampStart = 900L)
        sourceCoordinator.addStroke(noteTwoPen)
        sourceCoordinator.addAttachment(AttachmentType.AUDIO, "file:///audio/sync.m4a", "Sync Recording").getOrThrow()

        val backupJson = sourceCoordinator.createBackupJson()
        val metadata = BackupCodec.inspect(backupJson).getOrThrow()
        assertTrue(metadata.checksumVerified)
        assertEquals(2, metadata.noteCount)
        assertEquals(3, metadata.attachmentCount)

        // Fresh destination coordinator + repository
        val destRepository = InMemoryNoteRepository()
        val destCoordinator = NotesCoordinator(
            repository = destRepository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        val restoreResult = destCoordinator.restoreFromBackupJson(backupJson)
        assertTrue(restoreResult.isSuccess)
        assertEquals("Restored 2 notes and 3 attachments.", destCoordinator.uiState.value.statusMessage)

        // Verify all notes and ink strokes survived intact
        val restoredNotes = destRepository.getAllNotesSnapshot()
        assertEquals(2, restoredNotes.size)

        val restoredOne = destRepository.getNoteById(noteOne.id)
        val restoredTwo = destRepository.getNoteById(noteTwo.id)
        assertNotNull(restoredOne)
        assertNotNull(restoredTwo)

        assertEquals("Design Spec", restoredOne!!.title)
        assertEquals("Full-width tablet layout", restoredOne.body)
        val restoredOneStrokes = StrokeJsonCodec.decode(restoredOne.inkStrokesJson)
        assertEquals(listOf(noteOnePen, noteOneHighlighter), restoredOneStrokes)

        assertEquals("Meeting Notes", restoredTwo!!.title)
        assertEquals("Sync with QA on Friday", restoredTwo.body)
        val restoredTwoStrokes = StrokeJsonCodec.decode(restoredTwo.inkStrokesJson)
        assertEquals(listOf(noteTwoPen), restoredTwoStrokes)

        // Verify active note loaded into destination coordinator UI state
        assertNotNull(destCoordinator.activeNoteId.value)
        assertTrue(destCoordinator.uiState.value.strokes.isNotEmpty())

        // Verify all attachments survived intact with foreign keys preserved
        val restoredAttachments = destRepository.getAllAttachmentsSnapshot()
        assertEquals(3, restoredAttachments.size)
        val noteOneAttachments = restoredAttachments.filter { it.noteId == noteOne.id }
        val noteTwoAttachments = restoredAttachments.filter { it.noteId == noteTwo.id }
        assertEquals(2, noteOneAttachments.size)
        assertEquals(1, noteTwoAttachments.size)
        assertTrue(noteOneAttachments.any { it.type == AttachmentType.LINK.name && it.uriOrUrl == "https://kotlinlang.org/docs" })
        assertTrue(noteOneAttachments.any { it.type == AttachmentType.IMAGE.name && it.uriOrUrl == "content://media/images/7" })
        assertEquals("file:///audio/sync.m4a", noteTwoAttachments.single().uriOrUrl)

        // Verify tampered backup JSON fails checksum integrity validation on a fresh instance
        val tamperedJson = backupJson.replace("Full-width tablet layout", "Tampered tablet layout")
        val tamperedRepo = InMemoryNoteRepository()
        val tamperedCoordinator = NotesCoordinator(
            repository = tamperedRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        val tamperedResult = tamperedCoordinator.restoreFromBackupJson(tamperedJson)
        assertTrue(tamperedResult.isFailure)
        assertTrue(tamperedResult.exceptionOrNull() is BackupCodecException)
        assertTrue(
            tamperedResult.exceptionOrNull()!!.message!!.contains("checksum mismatch", ignoreCase = true)
        )
        assertTrue(
            tamperedCoordinator.uiState.value.statusMessage!!.startsWith("Restore failed:")
        )
        assertTrue(tamperedRepo.getAllNotesSnapshot().isEmpty())
        assertTrue(tamperedRepo.getAllAttachmentsSnapshot().isEmpty())
    }

    @Test
    fun aiAssistantWorkflow_passesNoteContextAppendsReplyAndHandlesMissingApiKey() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeAiService = FakeAiAssistantService(
            nextResult = Result.success("- Finalize API contract\n- Run integration suite")
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = fakeAiService
        )

        val note = coordinator.createNewNote(
            initialTitle = "Release Checklist",
            initialBody = "We need to finalize the API contract and run the full integration suite before Friday."
        )

        // 1. Invoke askAi() and verify title/body/prompt context passed to AiAssistantService
        val aiResult = coordinator.askAi("Extract action items")
        assertTrue(aiResult.isSuccess)
        assertEquals("- Finalize API contract\n- Run integration suite", aiResult.getOrNull())
        assertFalse(coordinator.uiState.value.aiLoading)
        assertTrue(coordinator.uiState.value.isAiPanelOpen)
        assertEquals("- Finalize API contract\n- Run integration suite", coordinator.uiState.value.aiResponse)

        assertEquals(1, fakeAiService.capturedRequests.size)
        val captured = fakeAiService.capturedRequests.single()
        assertEquals("Release Checklist", captured.noteTitle)
        assertEquals(
            "We need to finalize the API contract and run the full integration suite before Friday.",
            captured.noteBody
        )
        assertEquals("Extract action items", captured.userPrompt)

        // 2. Append AI response to the active note and verify persistence
        coordinator.appendToBody(coordinator.uiState.value.aiResponse)
        val expectedBody =
            "We need to finalize the API contract and run the full integration suite before Friday.\n" +
                "- Finalize API contract\n- Run integration suite"
        assertEquals(expectedBody, coordinator.uiState.value.body)
        assertEquals(expectedBody, repository.getNoteById(note.id)!!.body)

        // 3. Handle MissingApiKeyException gracefully without corrupting note content
        val missingKeyMessage = "Gemini API key not configured. Add your key in Settings."
        fakeAiService.nextResult = Result.failure(MissingApiKeyException(missingKeyMessage))

        val errorResult = coordinator.askAi("Summarize this note")
        assertTrue(errorResult.isFailure)
        assertTrue(errorResult.exceptionOrNull() is MissingApiKeyException)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals(missingKeyMessage, coordinator.uiState.value.aiError)
        assertEquals(expectedBody, coordinator.uiState.value.body)
        assertEquals(expectedBody, repository.getNoteById(note.id)!!.body)
    }

    @Test
    fun liveHandwritingPreviewAndDoubleTapCommit_keepsBodyUntouchedUntilCommitted() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeRecognizer = FakeHandwritingRecognitionService(
            nextResult = Result.success("Hi there from stylus")
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = fakeRecognizer,
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(
            initialTitle = "Unified Page",
            initialBody = "Typed line 1"
        )

        val stroke = penStroke(startX = 20f, startY = 40f, endX = 120f, endY = 40f, timestampStart = 100L)
        coordinator.addStroke(stroke)

        // 1. Live preview recognizes handwriting WITHOUT mutating the typed note body
        val previewResult = coordinator.refreshHandwritingPreview()
        assertTrue(previewResult.isSuccess)
        assertEquals("Hi there from stylus", coordinator.uiState.value.liveHandwritingPreview)
        assertFalse(coordinator.uiState.value.isPreviewLoading)
        assertEquals("Typed line 1", coordinator.uiState.value.body)
        assertEquals("Typed line 1", repository.getNoteById(note.id)!!.body)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // 2. Double-tap commit appends preview into note body, clears ink (undoable), and clears preview
        val commitResult = coordinator.commitHandwritingPreview()
        assertTrue(commitResult.isSuccess)
        assertEquals("Hi there from stylus", commitResult.getOrNull())
        assertEquals("Typed line 1\nHi there from stylus", coordinator.uiState.value.body)
        assertEquals("Typed line 1\nHi there from stylus", repository.getNoteById(note.id)!!.body)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertTrue(coordinator.uiState.value.canUndo)
        assertEquals(1, fakeRecognizer.capturedStrokesHistory.size) // Reused live preview without redundant OCR call
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NotesCoordinator
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-02 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies main-thread offload onto an injected `computeDispatcher`, scoped per-note
 * attachment reads (no full-table attachment scans in hot paths), and end-to-end atomic
 * backup/restore behavior across [NotesCoordinator] and [NoteRepository].
 */
class Story02MainThreadAndScopedReadIntegrationTest {

    private class CountingCoroutineDispatcher : CoroutineDispatcher() {
        private val count = AtomicInteger(0)

        val dispatchCount: Int
            get() = count.get()

        fun reset() {
            count.set(0)
        }

        override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            count.incrementAndGet()
            block.run()
        }
    }

    private class SpyNoteRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {

        val getAttachmentsForNoteCalls = mutableListOf<Long>()
        var getAllAttachmentsSnapshotCalls: Int = 0
            private set
        var getAllNotesSnapshotCalls: Int = 0
            private set
        var restoreSnapshotCalls: Int = 0
            private set
        var updateNoteCalls: Int = 0
            private set
        var updateAttachmentCalls: Int = 0
            private set
        var updateAttachmentGeometryCalls: Int = 0
            private set
        var updateAttachmentContentCalls: Int = 0
            private set

        fun resetCounters() {
            getAttachmentsForNoteCalls.clear()
            getAllAttachmentsSnapshotCalls = 0
            getAllNotesSnapshotCalls = 0
            restoreSnapshotCalls = 0
            updateNoteCalls = 0
            updateAttachmentCalls = 0
            updateAttachmentGeometryCalls = 0
            updateAttachmentContentCalls = 0
        }

        override suspend fun getAllNotesSnapshot(): List<NoteEntity> {
            getAllNotesSnapshotCalls++
            return delegate.getAllNotesSnapshot()
        }

        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCalls++
            delegate.updateNote(note)
        }

        override suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity> {
            getAttachmentsForNoteCalls.add(noteId)
            return delegate.getAttachmentsForNote(noteId)
        }

        override suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity> {
            getAllAttachmentsSnapshotCalls++
            return delegate.getAllAttachmentsSnapshot()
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

        override suspend fun restoreSnapshot(
            notes: List<NoteEntity>,
            attachments: List<AttachmentEntity>
        ) {
            restoreSnapshotCalls++
            delegate.restoreSnapshot(notes, attachments)
        }
    }

    private class FakeHandwritingRecognitionService(
        override val languageTag: String = "en-US",
        var nextResult: Result<String> = Result.success("")
    ) : HandwritingRecognitionService {
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = nextResult
    }

    private data class AiRequestRecord(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private class FakeAiAssistantService(
        var nextResult: Result<String> = Result.success("AI summary response")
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
            InkPoint(
                x = (startX + endX) / 2f,
                y = (startY + endY) / 2f,
                timestamp = timestampStart + 10L,
                pressure = 0.7f
            ),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 20L, pressure = 0.5f)
        )
    )

    private fun highlighterStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        timestampStart: Long = 2000L
    ): InkStroke = InkStroke(
        colorArgb = 0x80FFEB3BL,
        strokeWidth = 18f,
        isHighlighter = true,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestampStart, pressure = 0.8f),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 25L, pressure = 0.8f)
        )
    )

    @Test
    fun computeDispatcher_offloadsPersistSelectBackupAndRestoreJsonWork() = runTest {
        val spyRepo = SpyNoteRepository()
        val computeDispatcher = CountingCoroutineDispatcher()
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = computeDispatcher
        )

        val note = coordinator.createNewNote(
            initialTitle = "Main Thread Offload Test",
            initialBody = "Initial draft"
        )

        // 1. persistActiveNote via addStroke
        computeDispatcher.reset()
        coordinator.addStroke(penStroke(10f, 20f, 120f, 80f))
        assertTrue(
            "addStroke should dispatch stroke JSON encoding onto computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
        val afterStroke = spyRepo.getNoteById(note.id)
        assertNotNull(afterStroke)
        assertEquals(1, StrokeJsonCodec.decode(afterStroke!!.inkStrokesJson).size)

        // 2. persistActiveNote via flushPendingAutosave
        coordinator.updateBodyInMemory("Autosaved body text")
        computeDispatcher.reset()
        coordinator.flushPendingAutosave()
        assertTrue(
            "flushPendingAutosave should dispatch stroke JSON encoding onto computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
        val afterFlush = spyRepo.getNoteById(note.id)
        assertEquals("Autosaved body text", afterFlush?.body)

        // 3. selectNoteAsync
        computeDispatcher.reset()
        coordinator.selectNoteAsync(afterFlush!!)
        assertTrue(
            "selectNoteAsync should dispatch stroke JSON decoding onto computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // 4. createBackupJson
        computeDispatcher.reset()
        val backupJson = coordinator.createBackupJson()
        assertTrue(
            "createBackupJson should dispatch backup JSON encoding onto computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
        assertTrue(backupJson.contains("Main Thread Offload Test"))

        // 5. restoreFromBackupJson
        computeDispatcher.reset()
        val restoreResult = coordinator.restoreFromBackupJson(backupJson)
        assertTrue("restoreFromBackupJson should succeed", restoreResult.isSuccess)
        assertTrue(
            "restoreFromBackupJson should dispatch backup JSON decoding onto computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
    }

    @Test
    fun askAi_usesScopedAttachmentReadAndInjectsActiveNoteTextBoxesOnly() = runTest {
        val spyRepo = SpyNoteRepository()
        val computeDispatcher = CountingCoroutineDispatcher()
        val fakeAi = FakeAiAssistantService(Result.success("Latency target is under 16ms."))
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = fakeAi,
            computeDispatcher = computeDispatcher
        )

        val noteA = coordinator.createNewNote(
            initialTitle = "Architecture Spec",
            initialBody = "Core canvas pipeline."
        )
        coordinator.addTextBox("Latency target < 16ms", posX = 40f, posY = 100f)
        coordinator.addTextBox("Offline-first Room storage", posX = 40f, posY = 240f)
        coordinator.addTextBox("   ", posX = 40f, posY = 380f) // blank text box should be ignored
        coordinator.addAttachment(AttachmentType.LINK, "https://example.com/spec", "Spec Link")

        val noteB = coordinator.createNewNote(
            initialTitle = "Other Note",
            initialBody = "Unrelated content."
        )
        coordinator.addTextBox("Secret text box on Note B", posX = 50f, posY = 120f)

        // Switch back to Note A and reset spy counters before calling askAi
        coordinator.selectNoteAsync(spyRepo.getNoteById(noteA.id)!!)
        spyRepo.resetCounters()

        val result = coordinator.askAi("Summarize the performance constraints")

        assertTrue(result.isSuccess)
        assertEquals("Latency target is under 16ms.", result.getOrNull())
        assertEquals(
            "askAi must query attachments scoped strictly to activeNoteId",
            listOf(noteA.id),
            spyRepo.getAttachmentsForNoteCalls
        )
        assertEquals(
            "askAi must NEVER scan all attachments across the repository",
            0,
            spyRepo.getAllAttachmentsSnapshotCalls
        )

        assertEquals(1, fakeAi.capturedRequests.size)
        val captured = fakeAi.capturedRequests.single()
        assertEquals("Architecture Spec", captured.noteTitle)
        assertEquals("Summarize the performance constraints", captured.userPrompt)
        assertTrue(captured.noteBody.contains("Core canvas pipeline."))
        assertTrue(captured.noteBody.contains("[Floating Text Boxes]"))
        assertTrue(captured.noteBody.contains("Latency target < 16ms"))
        assertTrue(captured.noteBody.contains("Offline-first Room storage"))
        assertFalse(
            "askAi must not leak TEXT_BOX attachments from other notes",
            captured.noteBody.contains("Secret text box on Note B")
        )
        assertFalse(
            "askAi must not inject non-TEXT_BOX attachments into the floating text box block",
            captured.noteBody.contains("https://example.com/spec")
        )
        assertTrue(noteB.id != noteA.id)
    }

    @Test
    fun updateAttachment_onTextBox_usesScopedAttachmentReadNeverFullTableScan() = runTest {
        val spyRepo = SpyNoteRepository()
        val computeDispatcher = CountingCoroutineDispatcher()
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = computeDispatcher
        )

        val note1 = coordinator.createNewNote(initialTitle = "Note 1", initialBody = "Body 1")
        val textBoxId = coordinator.addTextBox("Initial box text", posX = 40f, posY = 140f).getOrThrow()

        val note2 = coordinator.createNewNote(initialTitle = "Note 2", initialBody = "Body 2")
        coordinator.addTextBox("Note 2 box", posX = 80f, posY = 180f).getOrThrow()

        val originalBox = spyRepo.getAttachmentsForNote(note1.id).single { it.id == textBoxId }

        // 1. Content-only update
        spyRepo.resetCounters()
        val editedContentBox = originalBox.copy(uriOrUrl = "Updated box text")
        coordinator.updateAttachment(editedContentBox)
        assertEquals(listOf(note1.id), spyRepo.getAttachmentsForNoteCalls)
        assertEquals(0, spyRepo.getAllAttachmentsSnapshotCalls)
        assertEquals(1, spyRepo.updateAttachmentContentCalls)

        // 2. Geometry-only update
        spyRepo.resetCounters()
        val movedBox = editedContentBox.copy(posX = 160f, posY = 280f, widthDp = 300f, heightDp = 150f)
        coordinator.updateAttachment(movedBox)
        assertEquals(listOf(note1.id), spyRepo.getAttachmentsForNoteCalls)
        assertEquals(0, spyRepo.getAllAttachmentsSnapshotCalls)
        assertEquals(1, spyRepo.updateAttachmentGeometryCalls)

        // 3. Stale snapshot drag (carries initial text alongside new coordinates) preserves latest text
        spyRepo.resetCounters()
        val staleDragBox = originalBox.copy(posX = 220f, posY = 340f)
        coordinator.updateAttachment(staleDragBox)
        assertEquals(listOf(note1.id), spyRepo.getAttachmentsForNoteCalls)
        assertEquals(0, spyRepo.getAllAttachmentsSnapshotCalls)
        assertEquals(1, spyRepo.updateAttachmentGeometryCalls)

        val persisted = spyRepo.getAttachmentsForNote(note1.id).single { it.id == textBoxId }
        assertEquals("Updated box text", persisted.uriOrUrl)
        assertEquals(220f, persisted.posX, 0.001f)
        assertEquals(340f, persisted.posY, 0.001f)
        assertTrue(note2.id != note1.id)
    }

    @Test
    fun restoreFromBackupJson_withOrphanAttachment_failsAtomicallyAndPreservesExistingData() = runTest {
        val spyRepo = SpyNoteRepository()
        val computeDispatcher = CountingCoroutineDispatcher()
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = computeDispatcher
        )

        // Seed pre-existing repository state
        val existingNoteA = coordinator.createNewNote(
            initialTitle = "Existing Note A",
            initialBody = "Must survive rollback",
            folder = "Work"
        )
        coordinator.addStroke(penStroke(15f, 25f, 95f, 105f))
        coordinator.addTextBox("Keep this text box", posX = 30f, posY = 90f).getOrThrow()

        val existingNoteB = coordinator.createNewNote(
            initialTitle = "Existing Note B",
            initialBody = "Second intact note",
            folder = "Personal"
        )
        coordinator.addAttachment(AttachmentType.LINK, "https://example.org/keep", "Keep Link").getOrThrow()

        val notesBefore = spyRepo.getAllNotesSnapshot()
        val attachmentsBefore = spyRepo.getAllAttachmentsSnapshot()
        assertEquals(2, notesBefore.size)
        assertEquals(2, attachmentsBefore.size)

        // Build a checksum-valid backup payload containing a new note, a valid attachment,
        // and an orphan attachment pointing to a missing noteId (9999L).
        val orphanBackupJson = BackupCodec.encode(
            notes = listOf(
                NoteEntity(
                    id = 100L,
                    title = "Incoming Backup Note",
                    body = "Should be rolled back",
                    inkStrokesJson = "[]",
                    updatedAt = 5000L,
                    folder = "Imported"
                )
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = 200L,
                    noteId = 100L,
                    type = AttachmentType.TEXT_BOX.name,
                    uriOrUrl = "Valid attachment on incoming note",
                    label = "Text Box",
                    createdAt = 5001L
                ),
                AttachmentEntity(
                    id = 201L,
                    noteId = 9999L,
                    type = AttachmentType.LINK.name,
                    uriOrUrl = "https://orphan.example.com",
                    label = "Orphan Link",
                    createdAt = 5002L
                )
            )
        )

        spyRepo.resetCounters()
        computeDispatcher.reset()

        val restoreResult = coordinator.restoreFromBackupJson(orphanBackupJson)

        assertTrue("Restore with orphan attachment must fail", restoreResult.isFailure)
        assertTrue(
            "Backup decode should still run on computeDispatcher before repository validation",
            computeDispatcher.dispatchCount > 0
        )
        assertEquals(1, spyRepo.restoreSnapshotCalls)
        assertTrue(
            "Status message should report restore failure",
            coordinator.uiState.value.statusMessage?.startsWith("Restore failed:") == true
        )

        // Verify full atomic rollback: pre-existing notes and attachments are completely intact
        // and neither the incoming note (100L) nor its attachment (200L) leaked into storage.
        val notesAfter = spyRepo.getAllNotesSnapshot()
        val attachmentsAfter = spyRepo.getAllAttachmentsSnapshot()
        assertEquals(notesBefore, notesAfter)
        assertEquals(attachmentsBefore, attachmentsAfter)
        assertEquals(null, spyRepo.getNoteById(100L))
        assertTrue(existingNoteA.id != existingNoteB.id)
    }

    @Test
    fun backupAndRestoreRoundTrip_preservesMultipleNotesStrokesAndAttachmentsAtomically() = runTest {
        // Source workspace
        val sourceRepo = SpyNoteRepository()
        val sourceDispatcher = CountingCoroutineDispatcher()
        val sourceCoordinator = NotesCoordinator(
            repository = sourceRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = sourceDispatcher
        )

        val firstNote = sourceCoordinator.createNewNote(
            initialTitle = "Sprint Planning",
            initialBody = "Action items for STORY-02",
            folder = "Engineering"
        )
        sourceCoordinator.togglePinActiveNote()
        sourceCoordinator.updatePaperTemplate(PaperTemplate.GRID)
        sourceCoordinator.togglePagedMode()
        val stroke1 = penStroke(12f, 18f, 140f, 92f, timestampStart = 1000L, colorArgb = 0xFF112233L, width = 5f)
        val stroke2 = highlighterStroke(20f, 50f, 180f, 52f, timestampStart = 2000L)
        sourceCoordinator.addStroke(stroke1)
        sourceCoordinator.addStroke(stroke2)
        sourceCoordinator.addTextBox("Callout box on Sprint Planning", posX = 48f, posY = 160f).getOrThrow()
        sourceCoordinator.addAttachment(AttachmentType.LINK, "https://ideanotes.example/sprint", "Sprint Board").getOrThrow()

        val secondNote = sourceCoordinator.createNewNote(
            initialTitle = "Canvas Sketch",
            initialBody = "Table and wireframe notes",
            folder = "Design"
        )
        val stroke3 = penStroke(30f, 40f, 200f, 210f, timestampStart = 3000L)
        sourceCoordinator.addStroke(stroke3)
        sourceCoordinator.addBlankCanvasTable(
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "Metric", (0 to 1) to "Value")),
            posX = 60f,
            posY = 220f,
            widthDp = 400f,
            heightDp = 200f
        ).getOrThrow()

        sourceDispatcher.reset()
        val backupJson = sourceCoordinator.createBackupJson()
        assertTrue(
            "createBackupJson should execute encoding on computeDispatcher",
            sourceDispatcher.dispatchCount > 0
        )

        val expectedNotes = sourceRepo.getAllNotesSnapshot()
        val expectedAttachments = sourceRepo.getAllAttachmentsSnapshot()
        assertEquals(2, expectedNotes.size)
        assertEquals(3, expectedAttachments.size)

        // Restore into a fresh target workspace
        val targetRepo = SpyNoteRepository()
        val targetDispatcher = CountingCoroutineDispatcher()
        val targetCoordinator = NotesCoordinator(
            repository = targetRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = targetDispatcher
        )

        val restoreResult = targetCoordinator.restoreFromBackupJson(backupJson)

        assertTrue("Round-trip restore should succeed", restoreResult.isSuccess)
        assertEquals(1, targetRepo.restoreSnapshotCalls)
        assertTrue(
            "restoreFromBackupJson should use computeDispatcher for decode and note selection",
            targetDispatcher.dispatchCount >= 2
        )

        val restoredNotes = targetRepo.getAllNotesSnapshot()
        val restoredAttachments = targetRepo.getAllAttachmentsSnapshot()
        assertEquals(expectedNotes.size, restoredNotes.size)
        assertEquals(expectedAttachments.size, restoredAttachments.size)

        val restoredFirst = targetRepo.getNoteById(firstNote.id)
        assertNotNull(restoredFirst)
        assertEquals("Sprint Planning", restoredFirst!!.title)
        assertEquals("Action items for STORY-02", restoredFirst.body)
        assertEquals("Engineering", restoredFirst.folder)
        assertTrue(restoredFirst.isPinned)
        assertEquals(PaperTemplate.GRID.name, restoredFirst.paperTemplate)
        assertTrue(restoredFirst.isPaged)
        val restoredFirstStrokes = StrokeJsonCodec.decode(restoredFirst.inkStrokesJson)
        assertEquals(2, restoredFirstStrokes.size)
        assertEquals(0xFF112233L, restoredFirstStrokes[0].colorArgb)
        assertTrue(restoredFirstStrokes[1].isHighlighter)

        val restoredSecond = targetRepo.getNoteById(secondNote.id)
        assertNotNull(restoredSecond)
        assertEquals("Canvas Sketch", restoredSecond!!.title)
        assertEquals("Design", restoredSecond.folder)
        assertEquals(1, StrokeJsonCodec.decode(restoredSecond.inkStrokesJson).size)

        val firstNoteAttachments = targetRepo.getAttachmentsForNote(firstNote.id)
        assertEquals(2, firstNoteAttachments.size)
        assertTrue(firstNoteAttachments.any {
            it.type == AttachmentType.TEXT_BOX.name && it.uriOrUrl == "Callout box on Sprint Planning"
        })
        assertTrue(firstNoteAttachments.any {
            it.type == AttachmentType.LINK.name && it.uriOrUrl == "https://ideanotes.example/sprint"
        })

        val secondNoteAttachments = targetRepo.getAttachmentsForNote(secondNote.id)
        assertEquals(1, secondNoteAttachments.size)
        assertEquals(AttachmentType.TABLE.name, secondNoteAttachments.single().type)
        val decodedTable = CanvasTableData.decode(secondNoteAttachments.single().uriOrUrl)
        assertEquals("Metric", decodedTable.cells[0][0])
        assertEquals("Value", decodedTable.cells[0][1])

        // Coordinator automatically selects the first restored note and hydrates its strokes
        val activeState = targetCoordinator.uiState.value
        assertEquals(expectedNotes.first().id, activeState.activeNoteId)
        assertEquals(expectedNotes.first().title, activeState.title)
        assertEquals(
            StrokeJsonCodec.decode(expectedNotes.first().inkStrokesJson).size,
            activeState.strokes.size
        )
    }

    @Test
    fun selectNoteByIdAsync_andTitleBodyPersistence_dispatchJsonCodecOnComputeDispatcher() = runTest {
        val spyRepo = SpyNoteRepository()
        val computeDispatcher = CountingCoroutineDispatcher()
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = computeDispatcher
        )

        val note = coordinator.createNewNote(initialTitle = "Initial", initialBody = "Start")
        coordinator.addStroke(penStroke(5f, 5f, 50f, 50f))

        computeDispatcher.reset()
        coordinator.updateTitle("Renamed Title")
        assertTrue(
            "updateTitle should persist strokes via computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )

        computeDispatcher.reset()
        coordinator.updateBody("Updated Body")
        assertTrue(
            "updateBody should persist strokes via computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )

        computeDispatcher.reset()
        val loaded = coordinator.selectNoteByIdAsync(note.id)
        assertNotNull(loaded)
        assertTrue(
            "selectNoteByIdAsync should decode strokes via computeDispatcher",
            computeDispatcher.dispatchCount > 0
        )
        assertEquals("Renamed Title", coordinator.uiState.value.title)
        assertEquals("Updated Body", coordinator.uiState.value.body)
        assertEquals(1, coordinator.uiState.value.strokes.size)
    }
}

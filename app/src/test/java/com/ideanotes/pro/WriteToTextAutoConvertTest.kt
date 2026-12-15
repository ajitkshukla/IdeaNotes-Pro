package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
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
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for v3.1.6 Write-to-Text auto-convert via
 * [NotesCoordinator.commitHandwritingPreview] with `forceFreshRecognition = true`.
 */
class WriteToTextAutoConvertTest {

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

    private class FakeAiAssistantService : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("")
    }

    private fun penStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        timestampStart: Long = 1000L
    ): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 4f,
        isHighlighter = false,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestampStart, pressure = 0.6f),
            InkPoint(x = (startX + endX) / 2f, y = (startY + endY) / 2f, timestamp = timestampStart + 10L, pressure = 0.7f),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 20L, pressure = 0.5f)
        )
    )

    @Test
    fun commitHandwritingPreview_forceFreshRecognition_bypassesStalePreviewInsertsAtCaretAndClearsOcrStrokes() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeRecognizer = FakeHandwritingRecognitionService(
            nextResult = Result.success("Stale preview")
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = fakeRecognizer,
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(
            initialTitle = "Write-to-Text Note",
            initialBody = "Hello world"
        )

        val stroke1 = penStroke(startX = 10f, startY = 40f, endX = 80f, endY = 40f, timestampStart = 100L)
        coordinator.addStroke(stroke1)

        // Seed a liveHandwritingPreview that will become stale after another stroke is written
        val previewResult = coordinator.refreshHandwritingPreview()
        assertTrue(previewResult.isSuccess)
        assertEquals("Stale preview", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals(1, fakeRecognizer.capturedStrokesHistory.size)

        // User writes an additional stroke and recognizer would now return fresh text
        val stroke2 = penStroke(startX = 100f, startY = 40f, endX = 180f, endY = 40f, timestampStart = 200L)
        coordinator.addStroke(stroke2)
        fakeRecognizer.nextResult = Result.success("freshly recognized")

        // Commit at caret offset 5 (immediately after "Hello" in "Hello world") with forceFreshRecognition = true
        val commitResult = coordinator.commitHandwritingPreview(
            insertAtOffset = 5,
            forceFreshRecognition = true
        )

        assertTrue(commitResult.isSuccess)
        assertEquals("freshly recognized", commitResult.getOrNull())

        // Verify recognizer was invoked fresh with both current OCR strokes (did NOT reuse stale preview)
        assertEquals(2, fakeRecognizer.capturedStrokesHistory.size)
        assertEquals(listOf(stroke1, stroke2), fakeRecognizer.capturedStrokesHistory[1])

        // Verify exact caret insertion in both UI state and persisted repository note
        assertEquals("Hello freshly recognized world", coordinator.uiState.value.body)
        assertEquals("Hello freshly recognized world", repository.getNoteById(note.id)!!.body)

        // Verify OCR strokes and live preview are cleared
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertTrue(StrokeJsonCodec.decode(repository.getNoteById(note.id)!!.inkStrokesJson).isEmpty())
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertFalse(coordinator.uiState.value.isConvertingHandwriting)
        assertTrue(coordinator.uiState.value.canUndo)
    }

    @Test
    fun commitHandwritingPreview_forceFreshRecognition_preservesOcrStrokesWhenRecognizerReturnsBlank() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeRecognizer = FakeHandwritingRecognitionService(
            nextResult = Result.success("   ")
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = fakeRecognizer,
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(
            initialTitle = "Blank OCR Guard",
            initialBody = "Existing text"
        )

        val stroke1 = penStroke(startX = 15f, startY = 50f, endX = 65f, endY = 50f, timestampStart = 100L)
        val stroke2 = penStroke(startX = 75f, startY = 50f, endX = 125f, endY = 50f, timestampStart = 200L)
        coordinator.addStroke(stroke1)
        coordinator.addStroke(stroke2)

        val commitResult = coordinator.commitHandwritingPreview(
            insertAtOffset = 8,
            forceFreshRecognition = true
        )

        assertTrue(commitResult.isSuccess)
        assertEquals("", commitResult.getOrNull())
        assertEquals(1, fakeRecognizer.capturedStrokesHistory.size)
        assertEquals(listOf(stroke1, stroke2), fakeRecognizer.capturedStrokesHistory.single())

        // Body must remain untouched and all OCR strokes must stay intact
        assertEquals("Existing text", coordinator.uiState.value.body)
        assertEquals("Existing text", repository.getNoteById(note.id)!!.body)
        assertEquals(listOf(stroke1, stroke2), coordinator.uiState.value.strokes)
        assertEquals(
            listOf(stroke1, stroke2),
            StrokeJsonCodec.decode(repository.getNoteById(note.id)!!.inkStrokesJson)
        )
        assertEquals("No text detected in handwriting.", coordinator.uiState.value.statusMessage)
        assertFalse(coordinator.uiState.value.isConvertingHandwriting)
    }

    @Test
    fun commitHandwritingPreview_forceFreshRecognition_preservesOcrStrokesWhenRecognizerFails() = runTest {
        val repository = InMemoryNoteRepository()
        val fakeRecognizer = FakeHandwritingRecognitionService(
            nextResult = Result.failure(IllegalStateException("Recognizer model unavailable"))
        )
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = fakeRecognizer,
            aiService = FakeAiAssistantService()
        )

        val note = coordinator.createNewNote(
            initialTitle = "Failure OCR Guard",
            initialBody = "Existing text"
        )

        val stroke1 = penStroke(startX = 20f, startY = 60f, endX = 90f, endY = 60f, timestampStart = 100L)
        val stroke2 = penStroke(startX = 100f, startY = 60f, endX = 170f, endY = 60f, timestampStart = 200L)
        coordinator.addStroke(stroke1)
        coordinator.addStroke(stroke2)

        val commitResult = coordinator.commitHandwritingPreview(
            insertAtOffset = 8,
            forceFreshRecognition = true
        )

        assertTrue(commitResult.isFailure)
        assertTrue(commitResult.exceptionOrNull() is IllegalStateException)
        assertEquals("Recognizer model unavailable", commitResult.exceptionOrNull()?.message)
        assertEquals(1, fakeRecognizer.capturedStrokesHistory.size)
        assertEquals(listOf(stroke1, stroke2), fakeRecognizer.capturedStrokesHistory.single())

        // Body must remain untouched and all OCR strokes must stay intact
        assertEquals("Existing text", coordinator.uiState.value.body)
        assertEquals("Existing text", repository.getNoteById(note.id)!!.body)
        assertEquals(listOf(stroke1, stroke2), coordinator.uiState.value.strokes)
        assertEquals(
            listOf(stroke1, stroke2),
            StrokeJsonCodec.decode(repository.getNoteById(note.id)!!.inkStrokesJson)
        )
        assertFalse(coordinator.uiState.value.isConvertingHandwriting)
        val status = coordinator.uiState.value.statusMessage
        assertNotNull(status)
        assertTrue(status!!.contains("Recognizer model unavailable"))
    }
}

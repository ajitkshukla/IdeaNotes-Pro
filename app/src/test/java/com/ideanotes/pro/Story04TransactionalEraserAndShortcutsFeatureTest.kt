package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.ui.NotesCoordinator
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Story04TransactionalEraserAndShortcutsFeatureTest {

    private class CountingNoteRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {
        val updateNoteCount = AtomicInteger(0)
        val updatedNotes = CopyOnWriteArrayList<NoteEntity>()

        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCount.incrementAndGet()
            updatedNotes.add(note)
            delegate.updateNote(note)
        }
    }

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

    private fun horizontalStroke(y: Float, timestampStart: Long): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 4f,
        points = listOf(
            InkPoint(x = 50f, y = y, timestamp = timestampStart, pressure = 0.6f),
            InkPoint(x = 200f, y = y, timestamp = timestampStart + 14L, pressure = 0.6f)
        )
    )

    private suspend fun createCoordinatorWithStrokes(
        ys: List<Float>
    ): Triple<NotesCoordinator, CountingNoteRepository, NoteEntity> {
        val repo = CountingNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )
        val note = coordinator.createNewNote(initialTitle = "Story 04 Note")
        ys.forEachIndexed { idx, y ->
            coordinator.addStroke(horizontalStroke(y = y, timestampStart = 1_000L + idx * 100L))
        }
        return Triple(coordinator, repo, note)
    }

    @Test
    fun transactionalEraser_updatesInMemoryUiStateWithZeroRoomWritesUntilSingleCommitOnEnd() = runTest {
        val (coordinator, repo, note) = createCoordinatorWithStrokes(listOf(100f, 200f, 300f, 400f))
        assertEquals(4, coordinator.uiState.value.strokes.size)

        val writesBeforeErase = repo.updateNoteCount.get()

        coordinator.beginEraseTransaction()

        assertEquals(1, coordinator.eraseAtInTransaction(120f, 100f, 24f))
        assertEquals(3, coordinator.uiState.value.strokes.size)
        assertEquals(
            "Zero Room updateNote writes must occur during erase drag (step 1)",
            writesBeforeErase,
            repo.updateNoteCount.get()
        )

        assertEquals(1, coordinator.eraseAtInTransaction(120f, 200f, 24f))
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertEquals(
            "Zero Room updateNote writes must occur during erase drag (step 2)",
            writesBeforeErase,
            repo.updateNoteCount.get()
        )

        assertEquals(1, coordinator.eraseAtInTransaction(120f, 300f, 24f))
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(
            "Zero Room updateNote writes must occur during erase drag (step 3)",
            writesBeforeErase,
            repo.updateNoteCount.get()
        )

        val committed = coordinator.endEraseTransaction()
        assertTrue("endEraseTransaction should commit when strokes were erased", committed)
        assertEquals(
            "endEraseTransaction must commit exactly ONE Room updateNote write",
            writesBeforeErase + 1,
            repo.updateNoteCount.get()
        )

        val persistedNote = repo.getNoteById(note.id)
        assertNotNull(persistedNote)
        val persistedStrokes = StrokeJsonCodec.decode(persistedNote!!.inkStrokesJson)
        assertEquals(1, persistedStrokes.size)
        assertEquals(400f, persistedStrokes.first().points.first().y, 1e-3f)
    }

    @Test
    fun undoAndRedoAfterMultiStrokeEraseTransaction_restoresAndReErasesAllStrokesAtomically() = runTest {
        val (coordinator, repo, note) = createCoordinatorWithStrokes(listOf(100f, 200f, 300f))
        assertEquals(3, coordinator.uiState.value.strokes.size)

        coordinator.beginEraseTransaction()
        assertEquals(1, coordinator.eraseAtInTransaction(100f, 100f, 24f))
        assertEquals(1, coordinator.eraseAtInTransaction(100f, 200f, 24f))
        assertEquals(1, coordinator.eraseAtInTransaction(100f, 300f, 24f))
        assertTrue(coordinator.endEraseTransaction())

        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertTrue(coordinator.uiState.value.canUndo)
        assertFalse(coordinator.uiState.value.canRedo)

        // Single undo restores ALL 3 erased strokes at once
        coordinator.undoStroke()
        assertEquals(3, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.canRedo)
        val afterUndoPersisted = StrokeJsonCodec.decode(repo.getNoteById(note.id)!!.inkStrokesJson)
        assertEquals(3, afterUndoPersisted.size)

        // Single redo re-erases ALL 3 strokes at once
        coordinator.redoStroke()
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        val afterRedoPersisted = StrokeJsonCodec.decode(repo.getNoteById(note.id)!!.inkStrokesJson)
        assertTrue(afterRedoPersisted.isEmpty())
    }

    @Test
    fun endEraseTransaction_whenNothingHit_returnsFalseAndPerformsZeroRoomWrites() = runTest {
        val (coordinator, repo, note) = createCoordinatorWithStrokes(listOf(100f, 200f))
        val writesBefore = repo.updateNoteCount.get()

        coordinator.beginEraseTransaction()
        assertEquals(0, coordinator.eraseAtInTransaction(900f, 900f, 24f))
        assertEquals(0, coordinator.eraseAtInTransaction(1_200f, 1_200f, 24f))

        val committed = coordinator.endEraseTransaction()
        assertFalse("endEraseTransaction must return false when no stroke was hit", committed)
        assertEquals(
            "Zero Room writes must occur when eraser did not hit any stroke",
            writesBefore,
            repo.updateNoteCount.get()
        )
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertEquals(2, StrokeJsonCodec.decode(repo.getNoteById(note.id)!!.inkStrokesJson).size)
    }

    @Test
    fun eraseTransaction_preservesRedoStackOnNoOpAndClearsRedoStackOnlyOnCommit() = runTest {
        val (coordinator, _, _) = createCoordinatorWithStrokes(listOf(100f, 200f, 300f))
        coordinator.undoStroke()
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertTrue("Precondition: redo stack should be available", coordinator.uiState.value.canRedo)

        // Miss-only erase transaction must not clobber redo history
        coordinator.beginEraseTransaction()
        assertEquals(0, coordinator.eraseAtInTransaction(800f, 800f, 20f))
        assertFalse(coordinator.endEraseTransaction())
        assertTrue("No-op erase transaction must preserve redo availability", coordinator.uiState.value.canRedo)

        // Committed erase transaction clears stale redo stack and pushes a single undo frame
        coordinator.beginEraseTransaction()
        assertEquals(1, coordinator.eraseAtInTransaction(100f, 100f, 24f))
        assertEquals(1, coordinator.eraseAtInTransaction(100f, 200f, 24f))
        assertTrue(coordinator.endEraseTransaction())
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertFalse("Committed erase transaction must clear stale redo stack", coordinator.uiState.value.canRedo)

        coordinator.undoStroke()
        assertEquals(2, coordinator.uiState.value.strokes.size)
    }

    @Test
    fun stylusShortcutRouter_blocksPageAndVolumeKeysWhileTypingInPagedModeAndRoutesWhenUnfocused() {
        // IME visible / text input focused: never steal page or volume keys
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )

        // Text input not focused in paged mode: route to NEXT_PAGE / PREVIOUS_PAGE
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
    }

    @Test
    fun stylusShortcutRouter_respectsStylusProToggleContinuousModeAndHardwareBarrelButtons() {
        val allMappedKeys = listOf(
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
            StylusShortcutRouter.KEYCODE_PAGE_UP,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
            StylusShortcutRouter.KEYCODE_VOLUME_UP
        )

        // When Stylus Pro extension is disabled, every key returns null
        for (keyCode in allMappedKeys) {
            assertNull(
                "Key $keyCode must return null when Stylus Pro is disabled",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = false,
                    isPagedMode = true,
                    isTextInputFocused = false
                )
            )
        }

        // In continuous mode (isPagedMode = false), page/volume keys return null
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )

        // Stylus hardware barrel/tail buttons remain active even when text input is focused
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )

        // Unmapped / tertiary button returns null
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
    }
}

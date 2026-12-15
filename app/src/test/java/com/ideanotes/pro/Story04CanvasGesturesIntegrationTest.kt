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
import com.ideanotes.pro.ui.CanvasZoomHelper
import com.ideanotes.pro.ui.NotesCoordinator
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-04 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies end-to-end canvas gesture, transactional eraser, hardware page-turn,
 * and real IME detection integration across `:core:model`, `:feature:ink`, and `:app`:
 * - Transactional erase persistence round-trip (`beginEraseTransaction` -> 3x
 *   `eraseAtInTransaction` -> `endEraseTransaction` -> `selectNoteAsync` -> atomic `undoStroke`)
 * - Atomic pinch-pan + 2D inertial fling + [CanvasZoomHelper.screenToDoc] coordinate invariance
 * - [StylusShortcutRouter] hardware page-turn & IME suppression contract
 * - Source wiring across `MainActivity.kt`, `IdeaNotesScreen.kt`, `UnifiedNoteCanvas.kt`,
 *   `NotesViewModel.kt`, and `NotesCoordinator.kt`
 */
class Story04CanvasGesturesIntegrationTest {

    private class ImmediateCoroutineDispatcher : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = true
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            block.run()
        }
    }

    private class SpyNoteRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {
        var updateNoteCalls: Int = 0
            private set

        fun resetCounters() {
            updateNoteCalls = 0
        }

        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCalls++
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
        ): Result<String> = Result.success("ok")
    }

    private fun horizontalStroke(y: Float, timestampStart: Long): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 5f,
        isHighlighter = false,
        points = listOf(
            InkPoint(x = 40f, y = y, timestamp = timestampStart, pressure = 0.6f),
            InkPoint(x = 120f, y = y, timestamp = timestampStart + 10L, pressure = 0.7f),
            InkPoint(x = 200f, y = y, timestamp = timestampStart + 20L, pressure = 0.6f)
        )
    )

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

    @Test
    fun transactionalErase_erasesThreeOfFourStrokesInSingleTransaction_persistsReloadsAndSingleUndoRestoresAllFour() =
        runTest {
            val spyRepo = SpyNoteRepository()
            val coordinator = NotesCoordinator(
                repository = spyRepo,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = FakeAiAssistantService(),
                computeDispatcher = ImmediateCoroutineDispatcher()
            )
            val readerCoordinator = NotesCoordinator(
                repository = spyRepo,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = FakeAiAssistantService(),
                computeDispatcher = ImmediateCoroutineDispatcher()
            )

            val note = coordinator.createNewNote(
                initialTitle = "STORY-04 Transactional Erase",
                initialBody = "Four strokes"
            )

            coordinator.addStroke(horizontalStroke(y = 100f, timestampStart = 1000L))
            coordinator.addStroke(horizontalStroke(y = 240f, timestampStart = 2000L))
            coordinator.addStroke(horizontalStroke(y = 380f, timestampStart = 3000L))
            coordinator.addStroke(horizontalStroke(y = 520f, timestampStart = 4000L))
            assertEquals(4, coordinator.uiState.value.strokes.size)

            // Erase 3 strokes inside a single eraser drag transaction
            spyRepo.resetCounters()
            coordinator.beginEraseTransaction()
            assertEquals(1, coordinator.eraseAtInTransaction(x = 120f, y = 100f, radius = 28f))
            assertEquals(1, coordinator.eraseAtInTransaction(x = 120f, y = 240f, radius = 28f))
            assertEquals(1, coordinator.eraseAtInTransaction(x = 120f, y = 380f, radius = 28f))

            assertEquals(
                "Live UI state should reflect erased strokes immediately during drag",
                1,
                coordinator.uiState.value.strokes.size
            )
            assertEquals(
                "No repository persistence should occur before endEraseTransaction",
                0,
                spyRepo.updateNoteCalls
            )

            val committed = coordinator.endEraseTransaction()
            assertTrue("endEraseTransaction must commit when strokes were erased", committed)
            assertEquals(
                "endEraseTransaction must persist exactly once for the whole drag",
                1,
                spyRepo.updateNoteCalls
            )

            // Reload from repository via selectNoteAsync and verify only the untouched stroke persisted
            val persistedAfterErase = spyRepo.getNoteById(note.id)
            assertNotNull(persistedAfterErase)
            readerCoordinator.selectNoteAsync(persistedAfterErase!!)
            assertEquals(1, readerCoordinator.uiState.value.strokes.size)
            assertEquals(520f, readerCoordinator.uiState.value.strokes.single().points.first().y, 0.01f)

            // Single undo must atomically restore all 4 strokes and persist cleanly
            spyRepo.resetCounters()
            coordinator.undoStroke()
            assertEquals(4, coordinator.uiState.value.strokes.size)
            assertEquals(1, spyRepo.updateNoteCalls)

            val persistedAfterUndo = spyRepo.getNoteById(note.id)!!
            assertEquals(4, StrokeJsonCodec.decode(persistedAfterUndo.inkStrokesJson).size)
            readerCoordinator.selectNoteAsync(persistedAfterUndo)
            assertEquals(4, readerCoordinator.uiState.value.strokes.size)

            // Single redo must re-apply the entire 3-stroke erase transaction atomically
            coordinator.redoStroke()
            assertEquals(1, coordinator.uiState.value.strokes.size)
            assertEquals(
                1,
                StrokeJsonCodec.decode(spyRepo.getNoteById(note.id)!!.inkStrokesJson).size
            )
        }

    @Test
    fun transactionalErase_emptyDragDoesNotPersistOrPolluteUndoStack() = runTest {
        val spyRepo = SpyNoteRepository()
        val coordinator = NotesCoordinator(
            repository = spyRepo,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService(),
            computeDispatcher = ImmediateCoroutineDispatcher()
        )

        coordinator.createNewNote(initialTitle = "No-op Erase", initialBody = "")
        coordinator.addStroke(horizontalStroke(y = 100f, timestampStart = 1000L))
        coordinator.addStroke(horizontalStroke(y = 260f, timestampStart = 2000L))
        spyRepo.resetCounters()

        coordinator.beginEraseTransaction()
        assertEquals(0, coordinator.eraseAtInTransaction(x = 900f, y = 900f, radius = 28f))
        val committed = coordinator.endEraseTransaction()

        assertFalse("Empty erase transaction must not commit", committed)
        assertEquals("Empty erase transaction must not trigger repository write", 0, spyRepo.updateNoteCalls)
        assertEquals(2, coordinator.uiState.value.strokes.size)

        // Undo should immediately remove the second added stroke rather than a no-op erase entry
        coordinator.undoStroke()
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(100f, coordinator.uiState.value.strokes.single().points.first().y, 0.01f)
    }

    @Test
    fun atomicPinchPan_and2DInertialFling_integratedWithScreenToDoc_anchorsFocusAndDecaysWithinBounds() {
        val oldZoom = 1.0f
        val oldScrollX = 120f
        val oldScrollY = 260f
        val prevFocusX = 320f
        val prevFocusY = 440f
        val currFocusX = 360f
        val currFocusY = 410f
        val maxScrollX = 2000f
        val maxScrollY = 4000f

        val (anchoredDocX, anchoredDocY) = CanvasZoomHelper.screenToDoc(
            screenX = prevFocusX,
            screenY = prevFocusY,
            scrollX = oldScrollX,
            scrollY = oldScrollY,
            zoom = oldZoom
        )

        val pinchPan = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = 2.0f,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = prevFocusX,
            prevFocusY = prevFocusY,
            currFocusX = currFocusX,
            currFocusY = currFocusY,
            maxScrollX = maxScrollX,
            maxScrollY = maxScrollY
        )

        assertEquals(2.0f, pinchPan.newZoom, 0.0001f)
        assertTrue(pinchPan.newScrollX in 0f..maxScrollX)
        assertTrue(pinchPan.newScrollY in 0f..maxScrollY)

        // Document coordinate under the new focus must remain anchored to the original document point
        val (postDocX, postDocY) = CanvasZoomHelper.screenToDoc(
            screenX = currFocusX,
            screenY = currFocusY,
            scrollX = pinchPan.newScrollX,
            scrollY = pinchPan.newScrollY,
            zoom = pinchPan.newZoom
        )
        assertEquals("Anchored doc X must stay stable during 1.0x -> 2.0x pinch-pan", anchoredDocX, postDocX, 0.01f)
        assertEquals("Anchored doc Y must stay stable during 1.0x -> 2.0x pinch-pan", anchoredDocY, postDocY, 0.01f)

        // Follow up with a 2D inertial fling and verify smooth monotonic decay within canvas bounds
        var vx = -1400f
        var vy = -2200f
        var scrollX = pinchPan.newScrollX
        var scrollY = pinchPan.newScrollY
        val dtSec = 1f / 60f
        var prevSpeed = hypot(vx, vy)
        var frames = 0
        var stopped = false

        while (frames < 180) {
            frames++
            val next = CanvasZoomHelper.computeDampedFlingStep(
                vx = vx,
                vy = vy,
                dtSeconds = dtSec
            )
            if (next.isStopped) {
                stopped = true
                break
            }
            val nextSpeed = hypot(next.vx, next.vy)
            assertTrue("Fling speed must decay monotonically on frame $frames", nextSpeed < prevSpeed)
            prevSpeed = nextSpeed
            vx = next.vx
            vy = next.vy
            scrollX = (scrollX - vx * dtSec).coerceIn(0f, maxScrollX)
            scrollY = (scrollY - vy * dtSec).coerceIn(0f, maxScrollY)
            assertTrue("scrollX must remain bounded", scrollX in 0f..maxScrollX)
            assertTrue("scrollY must remain bounded", scrollY in 0f..maxScrollY)
        }

        assertTrue("2D inertial fling must decay to rest cleanly within 3s", stopped)
        assertTrue("Fling should advance horizontal scroll", scrollX > pinchPan.newScrollX)
        assertTrue("Fling should advance vertical scroll", scrollY > pinchPan.newScrollY)
    }

    @Test
    fun stylusShortcutRouter_hardwarePageTurnAndImeSuppression_matchesMainActivityContract() {
        // Paged mode with IME hidden allows page-turn shortcuts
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

        // Real IME visibility suppresses page-turn keys so typing/cursor navigation is never hijacked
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

        // Non-paged mode suppresses page turns while preserving stylus barrel shortcuts
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
    }

    @Test
    fun mainActivityIdeaNotesScreenAndUnifiedNoteCanvas_wireImeDetectionAndHardwarePageTurnScrolling() {
        val mainActivitySrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val screenSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val canvasSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()

        // MainActivity: real IME visibility via WindowInsetsCompat.Type.ime() & hardware page-turn state
        assertTrue(
            "MainActivity must inspect real IME visibility via WindowInsetsCompat.Type.ime()",
            mainActivitySrc.contains("WindowInsetsCompat.Type.ime()")
        )
        assertTrue(
            "MainActivity must drive hardwarePageTurnTrigger and hardwarePageTurnDirection on NEXT_PAGE / PREVIOUS_PAGE",
            mainActivitySrc.contains("hardwarePageTurnDirection = 1") &&
                mainActivitySrc.contains("hardwarePageTurnDirection = -1") &&
                mainActivitySrc.contains("hardwarePageTurnTrigger++")
        )
        assertTrue(
            "MainActivity must forward hardwarePageTurnTrigger and hardwarePageTurnDirection to IdeaNotesScreen",
            mainActivitySrc.contains("hardwarePageTurnTrigger = hardwarePageTurnTrigger") &&
                mainActivitySrc.contains("hardwarePageTurnDirection = hardwarePageTurnDirection")
        )

        // IdeaNotesScreen: accepts and forwards both hardware page-turn parameters into UnifiedNoteCanvas
        assertTrue(
            "IdeaNotesScreen must accept hardwarePageTurnTrigger and hardwarePageTurnDirection",
            screenSrc.contains("hardwarePageTurnTrigger: Int = 0") &&
                screenSrc.contains("hardwarePageTurnDirection: Int = 0")
        )
        assertTrue(
            "IdeaNotesScreen must forward hardwarePageTurnTrigger and hardwarePageTurnDirection to UnifiedNoteCanvas",
            screenSrc.contains("hardwarePageTurnTrigger = hardwarePageTurnTrigger") &&
                screenSrc.contains("hardwarePageTurnDirection = hardwarePageTurnDirection")
        )

        // UnifiedNoteCanvas: paged-mode LaunchedEffect animates scroll by pageStridePx * zoom
        assertTrue(
            "UnifiedNoteCanvas must accept hardwarePageTurnTrigger and hardwarePageTurnDirection",
            canvasSrc.contains("hardwarePageTurnTrigger: Int = 0") &&
                canvasSrc.contains("hardwarePageTurnDirection: Int = 0")
        )
        assertTrue(
            "UnifiedNoteCanvas must handle hardwarePageTurnTrigger in paged mode via pageScrollState.animateScrollTo",
            canvasSrc.contains("LaunchedEffect(hardwarePageTurnTrigger)") &&
                canvasSrc.contains("latestIsPaged") &&
                canvasSrc.contains("pageScrollState.animateScrollTo(targetY)")
        )
    }

    @Test
    fun unifiedNoteCanvasIdeaNotesScreenNotesViewModelAndCoordinator_wirePinchPanFlingAndTransactionalEraser() {
        val coordinatorSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        val viewModelSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        val screenSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val canvasSrc = resolveAppSourceFile("src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()

        // Coordinator & ViewModel transactional eraser APIs
        assertTrue(
            "NotesCoordinator must expose beginEraseTransaction, eraseAtInTransaction, and endEraseTransaction",
            coordinatorSrc.contains("fun beginEraseTransaction()") &&
                coordinatorSrc.contains("fun eraseAtInTransaction(") &&
                coordinatorSrc.contains("suspend fun endEraseTransaction()")
        )
        assertTrue(
            "NotesViewModel must forward beginEraseTransaction, eraseAtInTransaction, and endEraseTransaction to coordinator",
            viewModelSrc.contains("fun beginEraseTransaction()") &&
                viewModelSrc.contains("coordinator.beginEraseTransaction()") &&
                viewModelSrc.contains("fun eraseAtInTransaction(") &&
                viewModelSrc.contains("coordinator.eraseAtInTransaction(") &&
                viewModelSrc.contains("fun endEraseTransaction()") &&
                viewModelSrc.contains("coordinator.endEraseTransaction()")
        )

        // IdeaNotesScreen -> UnifiedNoteCanvas transactional eraser wiring
        assertTrue(
            "IdeaNotesScreen must wire transactional eraser callbacks from NotesViewModel into UnifiedNoteCanvas",
            screenSrc.contains("onBeginEraseTransaction = viewModel::beginEraseTransaction") &&
                screenSrc.contains("onEraseAtInTransaction = viewModel::eraseAtInTransaction") &&
                screenSrc.contains("onEndEraseTransaction = viewModel::endEraseTransaction")
        )

        // UnifiedNoteCanvas: atomic pinch-pan, 2D inertial fling, and transactional eraser callbacks
        assertTrue(
            "UnifiedNoteCanvas must wire container.onPinchPan to CanvasZoomHelper.computeAtomicPinchPan",
            canvasSrc.contains("container.onPinchPan =") &&
                canvasSrc.contains("CanvasZoomHelper.computeAtomicPinchPan(")
        )
        assertTrue(
            "UnifiedNoteCanvas must wire container.onTwoFingerFling to CanvasZoomHelper.computeDampedFlingStep",
            canvasSrc.contains("container.onTwoFingerFling =") &&
                canvasSrc.contains("CanvasZoomHelper.computeDampedFlingStep(")
        )
        assertTrue(
            "UnifiedNoteCanvas must invoke transactional eraser callbacks across gesture lifecycle",
            canvasSrc.contains("latestOnBeginEraseTransaction()") &&
                canvasSrc.contains("latestOnEraseAtInTransaction(") &&
                canvasSrc.contains("latestOnEndEraseTransaction()")
        )
    }
}

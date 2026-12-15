package com.ideanotes.pro.ui

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Independent Integration Testing & QA Sign-Off suite for IdeaNotes Pro v2.8.3.
 *
 * Exercises the end-to-end pipeline across StylusDoubleTapDetector, PenGestureDetector,
 * HandDrawnTableDetector, NotesCoordinator, InkEngine, and InMemoryNoteRepository
 * mirroring UnifiedNoteCanvas.kt's ACTION_UP dispatch semantics.
 */
class V283TableDoubleTapIntegrationTest {

    companion object {
        private const val INK_COLOR = 0xFF1A1C1EL
        private const val STROKE_WIDTH = 5f
        private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f
        private const val DENSITY = 2.0f
    }

    private data class DispatchResult(
        val outcome: TapEvaluationOutcome,
        val strokeCommitted: Boolean,
        val conversionTriggered: Boolean,
        val conversionResult: Result<String>? = null
    )

    private fun makeStroke(
        pts: List<Pair<Float, Float>>,
        startTimeMs: Long,
        stepMs: Long = 10L
    ): InkStroke {
        val inkPoints = pts.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = startTimeMs + idx * stepMs, pressure = 0.6f)
        }
        return InkStroke(
            colorArgb = INK_COLOR,
            strokeWidth = STROKE_WIDTH,
            points = inkPoints
        )
    }

    private fun maxTravelFromDown(stroke: InkStroke): Float {
        val down = stroke.points.first()
        var maxDist = 0f
        for (pt in stroke.points) {
            val d = hypot(pt.x - down.x, pt.y - down.y)
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun hasPendingHandwriting(strokes: List<InkStroke>): Boolean {
        return strokes.any { s ->
            !s.isHighlighter && !s.isShape && !s.isDrawing && s.points.size >= 2 &&
                (s.boundingBox()?.let { it.width >= 6f || it.height >= 6f } == true)
        }
    }

    /**
     * Mirrors UnifiedNoteCanvas.kt's ACTION_UP dispatch for Pen mode:
     * 1. StylusDoubleTapDetector.evaluateStroke
     * 2. DOUBLE_TAP -> findOcrClusterAt + commitHandwritingPreview
     * 3. FIRST_TAP -> preserve dot if within FIRST_TAP_NEAR_INK_PADDING_PX of existing OCR ink, else skip
     * 4. STROKE -> verify not a scribble, then commit stroke (skipping orphan tap dots)
     */
    private suspend fun dispatchPenStroke(
        detector: StylusDoubleTapDetector,
        coordinator: NotesCoordinator,
        stroke: InkStroke,
        density: Float = DENSITY
    ): DispatchResult {
        val currentStrokes = coordinator.uiState.value.strokes
        val down = stroke.points.first()
        val up = stroke.points.last()
        val maxTravelPx = maxTravelFromDown(stroke)

        val outcome = detector.evaluateStroke(
            stroke = stroke,
            downX = down.x,
            downY = down.y,
            downTimeMs = down.timestamp,
            upTimeMs = up.timestamp,
            maxTravelPx = maxTravelPx,
            hasPendingHandwriting = hasPendingHandwriting(currentStrokes)
        )

        return when (outcome) {
            TapEvaluationOutcome.DOUBLE_TAP -> {
                val cluster = coordinator.findOcrClusterAt(down.x, down.y)
                val res = coordinator.commitHandwritingPreview(
                    insertAtOffset = null,
                    isMathMode = false,
                    targetStrokeIndices = cluster.ifEmpty { null },
                    density = density
                )
                DispatchResult(
                    outcome = outcome,
                    strokeCommitted = false,
                    conversionTriggered = true,
                    conversionResult = res
                )
            }

            TapEvaluationOutcome.FIRST_TAP -> {
                val nearExistingInk = currentStrokes.any { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            down.x,
                            down.y,
                            padding = FIRST_TAP_NEAR_INK_PADDING_PX
                        ) == true)
                }
                if (nearExistingInk) {
                    coordinator.addStroke(stroke)
                }
                DispatchResult(
                    outcome = outcome,
                    strokeCommitted = nearExistingInk,
                    conversionTriggered = false
                )
            }

            TapEvaluationOutcome.STROKE -> {
                val isOrphanTapDot = maxTravelPx < 6f && currentStrokes.none { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            down.x,
                            down.y,
                            padding = 72f
                        ) == true)
                }
                if (!isOrphanTapDot) {
                    coordinator.addStroke(stroke)
                }
                DispatchResult(
                    outcome = outcome,
                    strokeCommitted = !isOrphanTapDot,
                    conversionTriggered = false
                )
            }
        }
    }

    private fun stubAiService(): AiAssistantService = object : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("ok")
    }

    @Test
    fun writingThisInTableCellR3C3_noPrematureConversionOnIDot_andIntentionalDoubleTapCommitsCleanly() = runTest {
        val repo = InMemoryNoteRepository()
        val recognitionBatches = mutableListOf<List<InkStroke>>()

        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                recognitionBatches.add(strokes)
                // Count non-micro-dot letter strokes vs micro-dot strokes to verify full word "this"
                val letterStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && (b.width >= 6f || b.height >= 6f)
                }
                val dotStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && b.width < 6f && b.height < 6f
                }
                return Result.success(
                    when {
                        letterStrokes >= 5 && dotStrokes >= 1 -> "this"
                        letterStrokes == 4 && dotStrokes >= 1 -> "thi"
                        else -> "partial($letterStrokes,$dotStrokes)"
                    }
                )
            }

            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()

        val note = coordinator.createNewNote(
            initialTitle = "v2.8.3 QA Table Test",
            initialBody = "Existing note body"
        )

        // 3x3 interactive table at (100, 200), 300dp x 150dp on density=2.0f -> 600x300 px
        // Columns: [100..300), [300..500), [500..700]
        // Rows:    [200..300), [300..400), [400..500]
        // Cell r3c3 = (2, 2): x in [500..700], y in [400..500]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        suspend fun readCell(row: Int, col: Int): String {
            val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
            return CanvasTableData.decode(tableAtt.uriOrUrl).cells[row][col]
        }

        // 1. 't' stem inside r3c3
        val tStem = makeStroke(
            pts = listOf(530f to 424f, 530f to 446f, 530f to 468f),
            startTimeMs = 1000L
        )
        assertNull(PenGestureDetector.detectScribble(tStem, compactMode = true))
        val resTStem = dispatchPenStroke(detector, coordinator, tStem)
        assertEquals(TapEvaluationOutcome.STROKE, resTStem.outcome)
        assertTrue(resTStem.strokeCommitted)
        assertEquals(false, resTStem.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // 2. 't' crossbar inside r3c3
        val tCrossbar = makeStroke(
            pts = listOf(520f to 440f, 531f to 440f, 542f to 440f),
            startTimeMs = 1120L
        )
        val resTCross = dispatchPenStroke(detector, coordinator, tCrossbar)
        assertEquals(TapEvaluationOutcome.STROKE, resTCross.outcome)
        assertTrue(resTCross.strokeCommitted)
        assertEquals(false, resTCross.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals(2, coordinator.uiState.value.strokes.size)

        // 3. 'h' inside r3c3
        val hStroke = makeStroke(
            pts = listOf(
                554f to 424f,
                554f to 468f,
                554f to 450f,
                564f to 444f,
                572f to 452f,
                572f to 468f
            ),
            startTimeMs = 1260L
        )
        assertNull(PenGestureDetector.detectScribble(hStroke, compactMode = true))
        val resH = dispatchPenStroke(detector, coordinator, hStroke)
        assertEquals(TapEvaluationOutcome.STROKE, resH.outcome)
        assertTrue(resH.strokeCommitted)
        assertEquals(false, resH.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals(3, coordinator.uiState.value.strokes.size)

        // 4. 'i' stem inside r3c3
        val iStem = makeStroke(
            pts = listOf(590f to 444f, 590f to 456f, 590f to 468f),
            startTimeMs = 1420L
        )
        val resIStem = dispatchPenStroke(detector, coordinator, iStem)
        assertEquals(TapEvaluationOutcome.STROKE, resIStem.outcome)
        assertTrue(resIStem.strokeCommitted)
        assertEquals(false, resIStem.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals(4, coordinator.uiState.value.strokes.size)

        // 5. 'i' dot right above 'i' stem (quick stationary tap < 6px, <= 180ms)
        val iDot = makeStroke(
            pts = listOf(590f to 433f, 591f to 434f),
            startTimeMs = 1520L,
            stepMs = 30L
        )
        val resIDot = dispatchPenStroke(detector, coordinator, iDot)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, resIDot.outcome)
        assertTrue("i-dot near existing ink must be preserved in inkEngine", resIDot.strokeCommitted)
        assertEquals("i-dot must NEVER trigger premature conversion", false, resIDot.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals(5, coordinator.uiState.value.strokes.size)

        // Simulate background live preview debounce firing after "thi" — must NOT convert or mutate table/body
        coordinator.refreshHandwritingPreview()
        assertEquals("thi", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("", readCell(2, 2))
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals(5, coordinator.uiState.value.strokes.size)
        assertNull(
            "Writing 'thi' in a table cell must not trigger HandDrawnTableDetector",
            HandDrawnTableDetector.detectTable(coordinator.uiState.value.strokes)
        )

        // 6. 's' inside r3c3 — normal stroke resets armed FIRST_TAP from 'i' dot!
        val sStroke = makeStroke(
            pts = listOf(
                622f to 444f,
                612f to 444f,
                608f to 452f,
                620f to 458f,
                622f to 466f,
                608f to 468f
            ),
            startTimeMs = 1660L
        )
        assertNull(PenGestureDetector.detectScribble(sStroke, compactMode = true))
        val resS = dispatchPenStroke(detector, coordinator, sStroke)
        assertEquals(TapEvaluationOutcome.STROKE, resS.outcome)
        assertTrue(resS.strokeCommitted)
        assertEquals(false, resS.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals(6, coordinator.uiState.value.strokes.size)

        // 7. Intentional stationary double-tap on cell (2, 2)
        // Tap 1: near "this" ink -> FIRST_TAP (committed temporarily, zero conversion)
        val tap1 = makeStroke(
            pts = listOf(600f to 454f, 601f to 455f),
            startTimeMs = 2000L,
            stepMs = 35L
        )
        val resTap1 = dispatchPenStroke(detector, coordinator, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, resTap1.outcome)
        assertTrue("Tap 1 near ink is committed while awaiting Tap 2", resTap1.strokeCommitted)
        assertEquals(false, resTap1.conversionTriggered)
        assertEquals("", readCell(2, 2))
        assertEquals(7, coordinator.uiState.value.strokes.size)

        // Tap 2: within 120ms (<= 340ms) and ~4.5px (<= 28px) -> DOUBLE_TAP converts "this"
        val tap2 = makeStroke(
            pts = listOf(604f to 456f, 605f to 457f),
            startTimeMs = 2155L,
            stepMs = 30L
        )
        val resTap2 = dispatchPenStroke(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, resTap2.outcome)
        assertTrue(resTap2.conversionTriggered)
        assertTrue(resTap2.conversionResult?.isSuccess == true)

        // Verify cell (2, 2) received "this" and all other cells remain empty
        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("this", decoded.cells[2][2])
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                if (r == 2 && c == 2) continue
                assertEquals("Unexpected text in cell ($r, $c)", "", decoded.cells[r][c])
            }
        }

        // Verify note.body is completely untouched
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals("Existing note body", repo.getNoteById(note.id)?.body)

        // Verify ALL r3c3 ink strokes (including i-dot and Tap 1's dot) are cleared from inkEngine
        assertTrue(
            "All r3c3 strokes including i-dot and Tap 1 dot must be cleared after conversion",
            coordinator.uiState.value.strokes.isEmpty()
        )
        assertTrue(recognitionBatches.isNotEmpty())
    }

    @Test
    fun orphanFirstTapInEmptySpace_skipsCommittingDot_andResetPreventsStaleDoubleTap() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("hi")
            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(initialTitle = "Orphan Tap & Reset", initialBody = "Body")

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Write a stroke inside r1c1 (around x=180, y=250)
        val stroke = makeStroke(
            pts = listOf(170f to 240f, 180f to 260f, 195f to 245f),
            startTimeMs = 1000L
        )
        val r1 = dispatchPenStroke(detector, coordinator, stroke)
        assertEquals(TapEvaluationOutcome.STROKE, r1.outcome)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // Tap 1 in empty space far away (> 36px from ink) at (800, 800)
        val orphanTap1 = makeStroke(
            pts = listOf(800f to 800f, 801f to 801f),
            startTimeMs = 1200L,
            stepMs = 30L
        )
        val rTap1 = dispatchPenStroke(detector, coordinator, orphanTap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, rTap1.outcome)
        assertEquals("Orphan tap in empty space must NOT commit a stray dot", false, rTap1.strokeCommitted)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // Simulate tool switch / cancel / scribble calling detector.reset()
        detector.reset()

        // Immediate tap at same location within 340ms must now be FIRST_TAP (NOT DOUBLE_TAP)
        val tapAfterReset = makeStroke(
            pts = listOf(802f to 801f, 803f to 802f),
            startTimeMs = 1320L,
            stepMs = 30L
        )
        val rAfterReset = dispatchPenStroke(detector, coordinator, tapAfterReset)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, rAfterReset.outcome)
        assertEquals(false, rAfterReset.conversionTriggered)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // Completing a genuine second tap after that converts the pending table cell cleanly
        val tap2 = makeStroke(
            pts = listOf(804f to 802f, 805f to 803f),
            startTimeMs = 1450L,
            stepMs = 30L
        )
        val rTap2 = dispatchPenStroke(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, rTap2.outcome)
        assertTrue(rTap2.conversionTriggered)

        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("hi", decoded.cells[0][0])
        assertEquals("Body", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }
}

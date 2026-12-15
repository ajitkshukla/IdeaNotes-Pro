package com.ideanotes.pro.ui

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Dedicated Integration QA suite for IdeaNotes Pro v2.8.5.
 *
 * Verifies the cross-module stylus pipeline across StylusDoubleTapDetector,
 * PenGestureDetector (compactMode = true), NotesCoordinator, InkEngine,
 * CanvasTableData/CanvasTableHitTest, and InMemoryNoteRepository mirroring
 * UnifiedNoteCanvas.kt's ACTION_UP dispatch order.
 */
class V285TableScribbleIntegrationTest {

    companion object {
        private const val INK_COLOR = 0xFF1A1C1EL
        private const val STROKE_WIDTH = 5f
        private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f
        private const val DENSITY = 2.0f
    }

    private data class DispatchResult(
        val outcome: TapEvaluationOutcome,
        val scribbleBounds: InkBounds?,
        val erasedInkCount: Int,
        val clearedTableCell: Boolean,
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

    /**
     * Generates a 144Hz (~7ms/sample) 4-pass horizontal scratch-out stroke centered at
     * ([centerX], [centerY]) with exact bounding box [width] x [height].
     */
    private fun make144HzHorizontalScratchOut(
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        passes: Int = 4,
        samplesPerPass: Int = 20,
        startTimeMs: Long = 3000L,
        stepMs: Long = 7L
    ): InkStroke {
        val minX = centerX - width / 2f
        val maxX = centerX + width / 2f
        val minY = centerY - height / 2f
        val totalSegments = passes * samplesPerPass
        val pts = ArrayList<Pair<Float, Float>>(totalSegments + 1)

        var segIdx = 0
        for (pass in 0 until passes) {
            val leftToRight = (pass % 2 == 0)
            val startX = if (leftToRight) minX else maxX
            val endX = if (leftToRight) maxX else minX
            val stepStart = if (pass == 0) 0 else 1
            for (s in stepStart..samplesPerPass) {
                val fracPass = s.toFloat() / samplesPerPass.toFloat()
                val fracTotal = segIdx.toFloat() / totalSegments.toFloat()
                val x = startX + (endX - startX) * fracPass
                val y = minY + height * fracTotal
                pts.add(x to y)
                segIdx++
            }
        }
        return makeStroke(pts = pts, startTimeMs = startTimeMs, stepMs = stepMs)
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
     * Mirrors UnifiedNoteCanvas.kt's ACTION_UP dispatch for Pen mode over a compact table cell:
     * 1. StylusDoubleTapDetector.evaluateStroke
     * 2. DOUBLE_TAP -> findOcrClusterAt + commitHandwritingPreview
     * 3. FIRST_TAP -> preserve dot if within FIRST_TAP_NEAR_INK_PADDING_PX of existing OCR ink
     * 4. STROKE -> PenGestureDetector.detectScribble(stroke, compactMode = true);
     *    if scribble -> reset doubleTapDetector, erase overlapping ink, clear target table cell;
     *    else -> commit stroke (skipping orphan tap dots).
     */
    private suspend fun dispatchTableCellPenStroke(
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
                    scribbleBounds = null,
                    erasedInkCount = 0,
                    clearedTableCell = false,
                    strokeCommitted = false,
                    conversionTriggered = true,
                    conversionResult = res
                )
            }

            TapEvaluationOutcome.FIRST_TAP -> {
                val scribbleBounds = PenGestureDetector.detectScribble(stroke, compactMode = true)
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
                    scribbleBounds = scribbleBounds,
                    erasedInkCount = 0,
                    clearedTableCell = false,
                    strokeCommitted = nearExistingInk,
                    conversionTriggered = false
                )
            }

            TapEvaluationOutcome.STROKE -> {
                val scribbleBounds = PenGestureDetector.detectScribble(stroke, compactMode = true)
                if (scribbleBounds != null) {
                    detector.reset()
                    val hitsExistingInk = currentStrokes.any { existing ->
                        existing.points.any { pt ->
                            scribbleBounds.intersectsPoint(pt.x, pt.y, padding = 4f)
                        }
                    }
                    val erasedCount = if (hitsExistingInk) {
                        coordinator.eraseInBounds(scribbleBounds)
                    } else {
                        0
                    }
                    val clearedCell = coordinator.clearTableCellAt(
                        centerX = scribbleBounds.centerX,
                        centerY = scribbleBounds.centerY,
                        density = density
                    )
                    return DispatchResult(
                        outcome = outcome,
                        scribbleBounds = scribbleBounds,
                        erasedInkCount = erasedCount,
                        clearedTableCell = clearedCell,
                        strokeCommitted = false,
                        conversionTriggered = false
                    )
                }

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
                    scribbleBounds = null,
                    erasedInkCount = 0,
                    clearedTableCell = false,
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
    fun writingThisIsSoGoodInCompactTableCell_neverTriggersScribbleOrPrematureConvert_andDoubleTapCommits() = runTest {
        val repo = InMemoryNoteRepository()
        val recognitionBatches = mutableListOf<List<InkStroke>>()

        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                recognitionBatches.add(strokes)
                val letterStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && (b.width >= 6f || b.height >= 6f)
                }
                val dotStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && b.width < 6f && b.height < 6f
                }
                return Result.success(
                    if (letterStrokes >= 13 && dotStrokes >= 2) {
                        "this is so good"
                    } else {
                        "partial($letterStrokes,$dotStrokes)"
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
            initialTitle = "v2.8.5 Table Scribble QA",
            initialBody = "Existing note body"
        )

        // 3x3 interactive table at (100, 200), 300dp x 150dp on density=2.0f -> 600x300 px
        // Columns: [100..300), [300..500), [500..700]
        // Rows:    [200..300), [300..400), [400..500]
        // Target cell (1, 1): x in [300..500), y in [300..400)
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

        // Realistic strokes for "this is so good" inside cell (1, 1) with adjacent letters 6–10 px apart:
        // Line 1 ("this is"): y in [318..342], Line 2 ("so good"): y in [350..384]
        val phraseStrokes = listOf(
            // "t" stem (x=316, y=318..342)
            "t-stem" to makeStroke(
                pts = listOf(316f to 318f, 316f to 330f, 316f to 342f),
                startTimeMs = 1000L
            ),
            // "t" crossbar (x=311..322, y=326)
            "t-crossbar" to makeStroke(
                pts = listOf(311f to 326f, 316f to 326f, 322f to 326f),
                startTimeMs = 1080L
            ),
            // "h" (8px from t-crossbar: x=330..342, y=318..342)
            "h" to makeStroke(
                pts = listOf(
                    330f to 318f,
                    330f to 342f,
                    330f to 331f,
                    336f to 327f,
                    342f to 331f,
                    342f to 342f
                ),
                startTimeMs = 1180L
            ),
            // "i" stem (8px from h: x=350, y=327..342)
            "i1-stem" to makeStroke(
                pts = listOf(350f to 327f, 350f to 334f, 350f to 342f),
                startTimeMs = 1300L
            ),
            // "i" dot (directly above i1 stem)
            "i1-dot" to makeStroke(
                pts = listOf(350f to 320f, 351f to 321f),
                startTimeMs = 1380L,
                stepMs = 30L
            ),
            // "s" (8px from i1: x=358..369, y=327..342)
            "s1" to makeStroke(
                pts = listOf(
                    369f to 327f,
                    361f to 327f,
                    358f to 332f,
                    368f to 336f,
                    369f to 341f,
                    358f to 342f
                ),
                startTimeMs = 1480L
            ),
            // "i" stem of "is" (10px from s1: x=379, y=327..342)
            "i2-stem" to makeStroke(
                pts = listOf(379f to 327f, 379f to 334f, 379f to 342f),
                startTimeMs = 1620L
            ),
            // "i" dot of "is"
            "i2-dot" to makeStroke(
                pts = listOf(379f to 320f, 380f to 321f),
                startTimeMs = 1700L,
                stepMs = 30L
            ),
            // "s" of "is" (8px from i2: x=387..398, y=327..342)
            "s2" to makeStroke(
                pts = listOf(
                    398f to 327f,
                    390f to 327f,
                    387f to 332f,
                    397f to 336f,
                    398f to 341f,
                    387f to 342f
                ),
                startTimeMs = 1800L
            ),
            // "s" of "so" (line 2: x=312..323, y=358..374)
            "s3" to makeStroke(
                pts = listOf(
                    323f to 358f,
                    315f to 358f,
                    312f to 363f,
                    322f to 368f,
                    323f to 373f,
                    312f to 374f
                ),
                startTimeMs = 1960L
            ),
            // "o" of "so" (7px from s3: x=330..342, y=358..374)
            "o1" to makeStroke(
                pts = listOf(
                    336f to 358f,
                    330f to 363f,
                    330f to 370f,
                    336f to 374f,
                    342f to 370f,
                    342f to 363f,
                    336f to 358f
                ),
                startTimeMs = 2100L
            ),
            // "g" of "good" (10px from o1: x=352..364, y=358..384)
            "g" to makeStroke(
                pts = listOf(
                    364f to 360f,
                    357f to 358f,
                    352f to 364f,
                    357f to 371f,
                    364f to 367f,
                    364f to 381f,
                    358f to 384f,
                    353f to 381f
                ),
                startTimeMs = 2240L
            ),
            // first "o" of "good" (7px from g: x=371..383, y=358..374)
            "o2" to makeStroke(
                pts = listOf(
                    377f to 358f,
                    371f to 363f,
                    371f to 370f,
                    377f to 374f,
                    383f to 370f,
                    383f to 363f,
                    377f to 358f
                ),
                startTimeMs = 2400L
            ),
            // second "o" of "good" (7px from o2: x=390..402, y=358..374)
            "o3" to makeStroke(
                pts = listOf(
                    396f to 358f,
                    390f to 363f,
                    390f to 370f,
                    396f to 374f,
                    402f to 370f,
                    402f to 363f,
                    396f to 358f
                ),
                startTimeMs = 2560L
            ),
            // "d" of "good" (7px from o3: x=409..422, y=350..374)
            "d" to makeStroke(
                pts = listOf(
                    422f to 362f,
                    415f to 358f,
                    409f to 364f,
                    415f to 374f,
                    422f to 370f,
                    422f to 350f,
                    422f to 374f
                ),
                startTimeMs = 2720L
            )
        )

        // Dispatch every stroke through BOTH StylusDoubleTapDetector and PenGestureDetector(compactMode = true)
        phraseStrokes.forEachIndexed { idx, (label, stroke) ->
            assertNull(
                "Letter stroke '$label' must never trigger compact scribble-to-delete",
                PenGestureDetector.detectScribble(stroke, compactMode = true)
            )

            val res = dispatchTableCellPenStroke(detector, coordinator, stroke)
            assertFalse(
                "Stroke '$label' must never trigger DOUBLE_TAP",
                res.outcome == TapEvaluationOutcome.DOUBLE_TAP
            )
            assertNull("Stroke '$label' must return null scribbleBounds", res.scribbleBounds)
            assertEquals("Stroke '$label' must erase zero ink", 0, res.erasedInkCount)
            assertFalse("Stroke '$label' must not clear table cell", res.clearedTableCell)
            assertFalse("Stroke '$label' must not trigger premature conversion", res.conversionTriggered)
            assertTrue("Stroke '$label' must be committed to inkEngine", res.strokeCommitted)
            assertEquals("Cell (1, 1) must stay empty before double-tap", "", readCell(1, 1))
            assertEquals("Stroke count must grow monotonically at '$label'", idx + 1, coordinator.uiState.value.strokes.size)
        }

        // Intentional stationary double-tap inside cell (1, 1) to commit "this is so good"
        val tap1 = makeStroke(
            pts = listOf(370f to 352f, 371f to 353f),
            startTimeMs = 3100L,
            stepMs = 30L
        )
        val resTap1 = dispatchTableCellPenStroke(detector, coordinator, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, resTap1.outcome)
        assertNull(resTap1.scribbleBounds)
        assertFalse(resTap1.conversionTriggered)
        assertEquals("", readCell(1, 1))

        val tap2 = makeStroke(
            pts = listOf(373f to 354f, 374f to 355f),
            startTimeMs = 3250L,
            stepMs = 30L
        )
        val resTap2 = dispatchTableCellPenStroke(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, resTap2.outcome)
        assertTrue(resTap2.conversionTriggered)
        assertTrue(resTap2.conversionResult?.isSuccess == true)

        // Verify cell (1, 1) received "this is so good", neighbors stay empty, body untouched, ink cleared
        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("this is so good", decoded.cells[1][1])
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                if (r == 1 && c == 1) continue
                assertEquals("Unexpected text in neighbor cell ($r, $c)", "", decoded.cells[r][c])
            }
        }
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals("Existing note body", repo.getNoteById(note.id)?.body)
        assertTrue(
            "All cell (1, 1) ink strokes must be cleared after double-tap conversion",
            coordinator.uiState.value.strokes.isEmpty()
        )
        assertTrue(recognitionBatches.isNotEmpty())
    }

    @Test
    fun intentional4PassHorizontalScratchOutInTableCell_clearsOnlyTargetCellAndPreservesNeighbors() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(
            initialTitle = "v2.8.5 Scratch-Out Cell Isolation",
            initialBody = "Preserve body text"
        )

        // 3x3 table at (100, 200), 300dp x 150dp on density=2.0f -> 600x300 px
        // Row 1 (y in [300..400)):
        //   (1, 0) x in [100..300) = "keep"
        //   (1, 1) x in [300..500) = "this is so good"
        //   (1, 2) x in [500..700] = "also keep"
        val initialTable = CanvasTableData.create(
            rows = 3,
            cols = 3,
            cellTexts = mapOf(
                (1 to 0) to "keep",
                (1 to 1) to "this is so good",
                (1 to 2) to "also keep"
            )
        )
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = initialTable,
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Genuine 144Hz 4-pass horizontal scratch-out (width = 28px, height = 10px) centered on cell (1, 1) at (400, 350)
        val scratchOut = make144HzHorizontalScratchOut(
            centerX = 400f,
            centerY = 350f,
            width = 28f,
            height = 10f,
            passes = 4,
            samplesPerPass = 20,
            startTimeMs = 4000L,
            stepMs = 7L
        )

        val detectedBounds = PenGestureDetector.detectScribble(scratchOut, compactMode = true)
        assertNotNull("4-pass 144Hz scratch-out (28x10px) must trigger detectScribble(compactMode = true)", detectedBounds)
        assertEquals(28f, detectedBounds!!.width, 0.5f)
        assertEquals(10f, detectedBounds.height, 0.5f)

        val res = dispatchTableCellPenStroke(detector, coordinator, scratchOut)
        assertEquals(TapEvaluationOutcome.STROKE, res.outcome)
        assertNotNull(res.scribbleBounds)
        assertTrue("clearTableCellAt must report true when clearing populated cell (1, 1)", res.clearedTableCell)
        assertFalse("Scribble gesture must not be committed as ink", res.strokeCommitted)
        assertFalse("Scribble gesture must not trigger handwriting conversion", res.conversionTriggered)

        // Verify ONLY (1, 1) is cleared to "", while (1, 0) and (1, 2) remain completely untouched
        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("keep", decoded.cells[1][0])
        assertEquals("", decoded.cells[1][1])
        assertEquals("also keep", decoded.cells[1][2])
        assertEquals("Preserve body text", coordinator.uiState.value.body)
        assertTrue("Scratch-out gesture must leave zero strokes in inkEngine", coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun compactScratchOutOverPendingInkInCell_erasesOnlyTargetCellInkAndResetsDoubleTapState() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("keep")
            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(
            initialTitle = "v2.8.5 Pending Ink Scratch-Out",
            initialBody = "Body"
        )

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Pending ink stroke in neighbor cell (1, 0) around x=180, y=350
        val neighborInk = makeStroke(
            pts = listOf(170f to 342f, 180f to 358f, 192f to 344f),
            startTimeMs = 1000L
        )
        val resNeighbor = dispatchTableCellPenStroke(detector, coordinator, neighborInk)
        assertTrue(resNeighbor.strokeCommitted)

        // Pending ink stroke in target cell (1, 1) around x=400, y=350
        val targetInk = makeStroke(
            pts = listOf(390f to 344f, 400f to 356f, 410f to 346f),
            startTimeMs = 1200L
        )
        val resTarget = dispatchTableCellPenStroke(detector, coordinator, targetInk)
        assertTrue(resTarget.strokeCommitted)
        assertEquals(2, coordinator.uiState.value.strokes.size)

        // Arm a FIRST_TAP near target cell before scratching out
        val preTap = makeStroke(
            pts = listOf(402f to 350f, 403f to 351f),
            startTimeMs = 1350L,
            stepMs = 30L
        )
        val resPreTap = dispatchTableCellPenStroke(detector, coordinator, preTap)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, resPreTap.outcome)

        // Perform a genuine 144Hz 4-pass horizontal scratch-out (28x10px) directly over cell (1, 1)'s ink
        val scratchOut = make144HzHorizontalScratchOut(
            centerX = 400f,
            centerY = 350f,
            width = 28f,
            height = 10f,
            passes = 4,
            samplesPerPass = 20,
            startTimeMs = 1480L,
            stepMs = 7L
        )
        val resScratch = dispatchTableCellPenStroke(detector, coordinator, scratchOut)
        assertNotNull(resScratch.scribbleBounds)
        assertTrue("Scratch-out over cell (1, 1) ink must erase target ink", resScratch.erasedInkCount >= 1)
        assertFalse(resScratch.strokeCommitted)

        // Only neighbor cell (1, 0)'s ink stroke must remain
        assertEquals(1, coordinator.uiState.value.strokes.size)
        val remainingBox = coordinator.uiState.value.strokes.single().boundingBox()
        assertNotNull(remainingBox)
        assertTrue("Remaining ink must belong to neighbor cell (1, 0)", remainingBox!!.centerX < 300f)

        // Immediate single tap after scratch-out must be FIRST_TAP (doubleTapDetector was reset, not stale DOUBLE_TAP)
        val postScratchTap = makeStroke(
            pts = listOf(403f to 351f, 404f to 352f),
            startTimeMs = 2120L,
            stepMs = 30L
        )
        val resPostTap = dispatchTableCellPenStroke(detector, coordinator, postScratchTap)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, resPostTap.outcome)
        assertFalse(resPostTap.conversionTriggered)
    }
}

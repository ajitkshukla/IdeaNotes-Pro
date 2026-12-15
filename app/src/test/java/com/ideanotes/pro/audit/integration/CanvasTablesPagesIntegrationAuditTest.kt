package com.ideanotes.pro.audit.integration

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PageTransferHelper
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import com.ideanotes.pro.ui.ImageCardInteractionHelper
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextDragReorderHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Independent Integration QA Audit Suite #5 for IdeaNotes Pro v2.8.3:
 * Canvas, Tables, Multi-Page, Ink, Lasso & Attachments End-to-End.
 *
 * Exercises NotesCoordinator, InMemoryNoteRepository, InkEngine, CanvasTableModel,
 * LassoSelectionHelper, HandDrawnTableDetector, StylusDoubleTapDetector, PenGestureDetector,
 * ImageCardInteractionHelper, PageTransferHelper, and TextDragReorderHelper working together.
 */
class CanvasTablesPagesIntegrationAuditTest {

    companion object {
        private const val INK_BLACK = 0xFF1A1C1EL
        private const val INK_BLUE = 0xFF0055FFL
        private const val HIGHLIGHT_YELLOW = 0x80FFEB3BL
        private const val DENSITY = 2.0f
        private const val PAGE_STRIDE_PX = 884f * DENSITY // 1768 px per page
        private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f
    }

    private data class AiCallRecord(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private class RecordingAiService(
        var nextReply: Result<String> = Result.success("AI Summary")
    ) : AiAssistantService {
        val calls = mutableListOf<AiCallRecord>()

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            calls.add(AiCallRecord(noteTitle, noteBody, userPrompt))
            return nextReply
        }
    }

    private class PositionAwareRecognizer(
        private val mapper: (cx: Float, cy: Float, spanX: Float, strokes: List<InkStroke>) -> String
    ) : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        val batches = mutableListOf<List<InkStroke>>()

        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
            batches.add(strokes)
            val minX = strokes.mapNotNull { it.boundingBox()?.minX }.minOrNull() ?: 0f
            val maxX = strokes.mapNotNull { it.boundingBox()?.maxX }.maxOrNull() ?: 0f
            val minY = strokes.mapNotNull { it.boundingBox()?.minY }.minOrNull() ?: 0f
            val maxY = strokes.mapNotNull { it.boundingBox()?.maxY }.maxOrNull() ?: 0f
            val cx = (minX + maxX) * 0.5f
            val cy = (minY + maxY) * 0.5f
            return Result.success(mapper(cx, cy, maxX - minX, strokes))
        }
    }

    private data class PenDispatchOutcome(
        val tapOutcome: TapEvaluationOutcome,
        val strokeCommitted: Boolean,
        val conversionTriggered: Boolean,
        val conversionResult: Result<String>? = null
    )

    private fun makeStroke(
        pts: List<Pair<Float, Float>>,
        startTimeMs: Long = 1000L,
        stepMs: Long = 10L,
        colorArgb: Long = INK_BLACK,
        strokeWidth: Float = 4f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        isHighlighter = isHighlighter,
        points = pts.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = startTimeMs + idx * stepMs, pressure = 0.65f)
        },
        isShape = isShape,
        isDrawing = isDrawing
    )

    private fun wordStroke(
        cx: Float,
        cy: Float,
        startTimeMs: Long = 1000L,
        colorArgb: Long = INK_BLACK
    ): InkStroke = makeStroke(
        pts = listOf(
            (cx - 14f) to (cy - 6f),
            cx to (cy + 6f),
            (cx + 14f) to (cy - 6f)
        ),
        startTimeMs = startTimeMs,
        colorArgb = colorArgb
    )

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        startTimeMs: Long
    ): InkStroke = makeStroke(
        pts = listOf(
            x1 to y1,
            ((x1 + x2) * 0.5f) to ((y1 + y2) * 0.5f),
            x2 to y2
        ),
        startTimeMs = startTimeMs
    )

    private fun rectLassoPolygon(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): List<InkPoint> = listOf(
        InkPoint(left, top, 100L),
        InkPoint(right, top, 110L),
        InkPoint(right, bottom, 120L),
        InkPoint(left, bottom, 130L),
        InkPoint(left, top, 140L)
    )

    private fun maxTravelFromDown(stroke: InkStroke): Float {
        val down = stroke.points.first()
        var maxDist = 0f
        for (pt in stroke.points) {
            val d = hypot(pt.x - down.x, pt.y - down.y)
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun hasPendingHandwriting(strokes: List<InkStroke>): Boolean =
        strokes.any { s ->
            !s.isHighlighter && !s.isShape && !s.isDrawing && s.points.size >= 2 &&
                (s.boundingBox()?.let { it.width >= 6f || it.height >= 6f } == true)
        }

    /**
     * Mirrors UnifiedNoteCanvas.kt ACTION_UP dispatch for Pen mode.
     */
    private suspend fun dispatchPenActionUp(
        detector: StylusDoubleTapDetector,
        coordinator: NotesCoordinator,
        stroke: InkStroke,
        density: Float = DENSITY
    ): PenDispatchOutcome {
        val currentStrokes = coordinator.uiState.value.strokes
        val down = stroke.points.first()
        val up = stroke.points.last()
        val maxTravel = maxTravelFromDown(stroke)

        val outcome = detector.evaluateStroke(
            stroke = stroke,
            downX = down.x,
            downY = down.y,
            downTimeMs = down.timestamp,
            upTimeMs = up.timestamp,
            maxTravelPx = maxTravel,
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
                PenDispatchOutcome(outcome, strokeCommitted = false, conversionTriggered = true, conversionResult = res)
            }

            TapEvaluationOutcome.FIRST_TAP -> {
                val nearInk = currentStrokes.any { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(down.x, down.y, FIRST_TAP_NEAR_INK_PADDING_PX) == true)
                }
                if (nearInk) {
                    coordinator.addStroke(stroke)
                }
                PenDispatchOutcome(outcome, strokeCommitted = nearInk, conversionTriggered = false)
            }

            TapEvaluationOutcome.STROKE -> {
                val isOrphanTapDot = maxTravel < 6f && currentStrokes.none { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(down.x, down.y, padding = 72f) == true)
                }
                if (!isOrphanTapDot) {
                    coordinator.addStroke(stroke)
                }
                PenDispatchOutcome(outcome, strokeCommitted = !isOrphanTapDot, conversionTriggered = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. MULTI-PAGE & MULTI-NOTE LIFECYCLE
    // -------------------------------------------------------------------------

    @Test
    fun multiPagePagedNoteLifecycle_pageIsolationReloadAndPage2ClearLeavesNoOrphans() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, RecordingAiService())

        val pagedNote = coordinator.createNewNote(
            initialTitle = "Paged Engineering Notebook",
            initialBody = "Page 1 overview"
        )
        coordinator.togglePagedMode()
        assertTrue(coordinator.uiState.value.isPaged)

        // Populate Page 1 (y ~ 200), Page 2 (y ~ PAGE_STRIDE_PX + 200), Page 3 (y ~ 2 * PAGE_STRIDE_PX + 200)
        val p1Stroke = wordStroke(180f, 220f, startTimeMs = 1000L)
        val p2Stroke = wordStroke(220f, PAGE_STRIDE_PX + 240f, startTimeMs = 2000L)
        val p3Stroke = wordStroke(260f, 2f * PAGE_STRIDE_PX + 260f, startTimeMs = 3000L)
        coordinator.addStroke(p1Stroke)
        coordinator.addStroke(p2Stroke)
        coordinator.addStroke(p3Stroke)

        val p1ImgId = coordinator.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "content://media/p1.png",
            label = "Page 1 Diagram",
            posX = 40f,
            posY = 300f
        ).getOrThrow()
        val p2BoxId = coordinator.addTextBox(
            initialText = "Page 2 callout",
            posX = 60f,
            posY = PAGE_STRIDE_PX + 320f
        ).getOrThrow()
        val p3TableId = coordinator.addCanvasTable(
            noteId = pagedNote.id,
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "P3")),
            posX = 80f,
            posY = 2f * PAGE_STRIDE_PX + 300f,
            widthDp = 280f,
            heightDp = 140f
        )

        val maxContentY = maxOf(
            coordinator.uiState.value.strokes.mapNotNull { it.boundingBox()?.maxY }.maxOrNull() ?: 0f,
            repo.getAllAttachmentsSnapshot().maxOf { it.posY + it.heightDp * DENSITY }
        )
        val pageCount = LassoSelectionHelper.computePageCount(
            contentMaxYPx = maxContentY,
            pageHeightPx = PAGE_STRIDE_PX,
            minPages = 1
        )
        assertEquals(3, pageCount)

        // Verify strict per-page index mapping
        assertEquals(0, PageTransferHelper.computePageIndex(p1Stroke.boundingBox()!!.centerY, PAGE_STRIDE_PX, pageCount))
        assertEquals(1, PageTransferHelper.computePageIndex(p2Stroke.boundingBox()!!.centerY, PAGE_STRIDE_PX, pageCount))
        assertEquals(2, PageTransferHelper.computePageIndex(p3Stroke.boundingBox()!!.centerY, PAGE_STRIDE_PX, pageCount))

        // Switch to a second note and verify strict isolation
        val otherNote = coordinator.createNewNote(initialTitle = "Scratch Note", initialBody = "Isolated")
        assertEquals(otherNote.id, coordinator.activeNoteId.value)
        assertFalse(coordinator.uiState.value.isPaged)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Switch back to paged note and verify all 3 pages' state reloads cleanly
        val reloadedPaged = repo.getNoteById(pagedNote.id)!!
        coordinator.selectNote(reloadedPaged)
        assertTrue(coordinator.uiState.value.isPaged)
        assertEquals(3, coordinator.uiState.value.strokes.size)

        // Clear Page 2 ink and Page 2 attachment; verify Page 1 and Page 3 remain intact with zero orphans
        val page2StrokeIndices = coordinator.uiState.value.strokes.mapIndexedNotNull { idx, stroke ->
            val cy = stroke.boundingBox()?.centerY ?: return@mapIndexedNotNull null
            if (PageTransferHelper.computePageIndex(cy, PAGE_STRIDE_PX, pageCount) == 1) idx else null
        }.toSet()
        assertEquals(setOf(1), page2StrokeIndices)
        coordinator.deleteSelectedStrokes(page2StrokeIndices)

        val page2Attachment = repo.getAllAttachmentsSnapshot().single { it.id == p2BoxId }
        coordinator.removeAttachment(page2Attachment)

        val remainingStrokes = coordinator.uiState.value.strokes
        assertEquals(2, remainingStrokes.size)
        assertEquals(
            setOf(0, 2),
            remainingStrokes.map { PageTransferHelper.computePageIndex(it.boundingBox()!!.centerY, PAGE_STRIDE_PX, pageCount) }.toSet()
        )
        val remainingAttachments = repo.getAllAttachmentsSnapshot()
        assertEquals(2, remainingAttachments.size)
        assertEquals(setOf(p1ImgId, p3TableId), remainingAttachments.map { it.id }.toSet())
        assertTrue(remainingAttachments.all { it.noteId == pagedNote.id })
    }

    @Test
    fun multiNoteLifecycle_switchIsolatesInkAndUndo_andDeletingMiddleNoteCascadesAttachments() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "text" }, RecordingAiService())

        val note1 = coordinator.createNewNote(initialTitle = "Page 1 Note", initialBody = "Body 1")
        coordinator.addStroke(wordStroke(100f, 100f, 1000L))
        val att1 = coordinator.addAttachment(AttachmentType.LINK, "example.com/1", "Link 1").getOrThrow()

        val note2 = coordinator.createNewNote(initialTitle = "Page 2 Note", initialBody = "Body 2")
        coordinator.updatePaperTemplate(PaperTemplate.GRID)
        coordinator.addStroke(wordStroke(200f, 200f, 2000L))
        coordinator.addStroke(wordStroke(260f, 200f, 2100L))
        val att2Table = coordinator.addCanvasTable(note2.id, CanvasTableData.create(2, 2), 40f, 100f, 260f, 140f)
        val att2Box = coordinator.addTextBox("Note 2 Box", 60f, 300f).getOrThrow()

        val note3 = coordinator.createNewNote(initialTitle = "Page 3 Note", initialBody = "Body 3")
        coordinator.addStroke(wordStroke(300f, 300f, 3000L))
        val att3 = coordinator.addAttachment(AttachmentType.IMAGE, "content://img/3", "Img 3").getOrThrow()

        // Switch back to Note 2: verify exact isolation and fresh undo stack on load
        coordinator.selectNote(repo.getNoteById(note2.id)!!)
        assertEquals("Body 2", coordinator.uiState.value.body)
        assertEquals(PaperTemplate.GRID, coordinator.uiState.value.paperTemplate)
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertFalse(coordinator.uiState.value.canUndo)

        // Delete middle Note 2 -> cascades its TABLE + TEXT_BOX attachments and switches cleanly
        coordinator.deleteNote(repo.getNoteById(note2.id)!!)
        assertNull(repo.getNoteById(note2.id))
        val remainingNotes = repo.getAllNotesSnapshot()
        assertEquals(setOf(note1.id, note3.id), remainingNotes.map { it.id }.toSet())
        assertTrue(coordinator.activeNoteId.value in setOf(note1.id, note3.id))

        val remainingAtts = repo.getAllAttachmentsSnapshot()
        assertEquals(setOf(att1, att3), remainingAtts.map { it.id }.toSet())
        assertTrue(remainingAtts.none { it.id == att2Table || it.id == att2Box || it.noteId == note2.id })
    }

    // -------------------------------------------------------------------------
    // 2. HAND-DRAWN TABLE -> INTERACTIVE TABLE -> IN-CELL INK -> KEEP AS INK
    // -------------------------------------------------------------------------

    @Test
    fun handDrawn2x2TableWithInCellInk_doubleTapConvertsToInteractiveTableAndPreservesOutsideInk() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, cy, _, _ ->
            when {
                cy < 220f && cx < 300f -> "Item"
                cy < 220f && cx >= 300f -> "Cost"
                cy >= 220f && cx < 300f -> "Pen"
                else -> "$12"
            }
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val detector = StylusDoubleTapDetector()

        val note = coordinator.createNewNote(
            initialTitle = "Hand-Drawn Table",
            initialBody = "Budget notes"
        )

        // Draw a 2x2 grid: x in [100..500], y in [100..340]
        coordinator.addStroke(lineStroke(100f, 100f, 500f, 100f, 1000L))
        coordinator.addStroke(lineStroke(100f, 220f, 500f, 220f, 1100L))
        coordinator.addStroke(lineStroke(100f, 340f, 500f, 340f, 1200L))
        coordinator.addStroke(lineStroke(100f, 100f, 100f, 340f, 1300L))
        coordinator.addStroke(lineStroke(300f, 100f, 300f, 340f, 1400L))
        coordinator.addStroke(lineStroke(500f, 100f, 500f, 340f, 1500L))

        // Write ink inside all 4 cells
        coordinator.addStroke(wordStroke(200f, 160f, 1600L))
        coordinator.addStroke(wordStroke(400f, 160f, 1700L))
        coordinator.addStroke(wordStroke(200f, 280f, 1800L))
        coordinator.addStroke(wordStroke(400f, 280f, 1900L))

        // Add one unrelated stroke outside the table (> inCellMargin away)
        val outsideStroke = wordStroke(640f, 210f, 2000L)
        coordinator.addStroke(outsideStroke)

        // Live preview detects 2x2 table without modifying note.body
        val preview = coordinator.refreshHandwritingPreview()
        assertTrue(preview.isSuccess)
        assertNotNull(coordinator.uiState.value.detectedTable)
        assertEquals(2, coordinator.uiState.value.detectedTable!!.rows)
        assertEquals(2, coordinator.uiState.value.detectedTable!!.cols)
        assertEquals("Table (2 × 2)", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("Budget notes", coordinator.uiState.value.body)

        // Double-tap on cell (0, 0) via StylusDoubleTapDetector
        val tap1 = makeStroke(listOf(202f to 162f, 203f to 163f), startTimeMs = 2400L, stepMs = 30L)
        val tap2 = makeStroke(listOf(204f to 163f, 205f to 164f), startTimeMs = 2540L, stepMs = 30L)
        val r1 = dispatchPenActionUp(detector, coordinator, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, r1.tapOutcome)
        assertFalse(r1.conversionTriggered)

        val r2 = dispatchPenActionUp(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, r2.tapOutcome)
        assertTrue(r2.conversionTriggered)
        assertTrue(r2.conversionResult?.isSuccess == true)

        // Verify TABLE attachment created with OCR'd 2x2 cells
        val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        assertEquals(note.id, tableAtt.noteId)
        val decoded = CanvasTableData.decode(tableAtt.uriOrUrl)
        assertEquals(2, decoded.rows)
        assertEquals(2, decoded.cols)
        assertEquals("Item", decoded.cells[0][0])
        assertEquals("Cost", decoded.cells[0][1])
        assertEquals("Pen", decoded.cells[1][0])
        assertEquals("$12", decoded.cells[1][1])

        // Note body untouched; grid + cell strokes deleted; outside stroke preserved
        assertEquals("Budget notes", coordinator.uiState.value.body)
        assertEquals("Budget notes", repo.getNoteById(note.id)!!.body)
        assertNull(coordinator.uiState.value.detectedTable)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(outsideStroke, coordinator.uiState.value.strokes.single())
    }

    @Test
    fun interactiveTable_multiCellSimultaneousHandwriting_convertsEachCellIndependentlyWithoutTouchingBody() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, cy, spanX, _ ->
            // Guard: if multiple cells were merged into one OCR batch, spanX would exceed 250px
            if (spanX > 250f) {
                "MERGED_ERROR"
            } else {
                when {
                    cy < 350f && cx < 400f -> "North"
                    cy < 350f && cx >= 400f -> "East"
                    else -> "South"
                }
            }
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val detector = StylusDoubleTapDetector()

        val note = coordinator.createNewNote(initialTitle = "Multi-Cell Ink", initialBody = "Header text")
        // 2x2 table at (100, 200), 300dp x 150dp on density=2.0f -> 600x300 px
        // Cols: [100..400), [400..700]; Rows: [200..350), [350..500]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Write simultaneously in (0,0), (0,1), and (1,1) — leave (1,0) blank
        coordinator.addStroke(wordStroke(240f, 270f, 1000L))
        coordinator.addStroke(wordStroke(540f, 270f, 1100L))
        coordinator.addStroke(wordStroke(540f, 420f, 1200L))

        // Double-tap on (0,0) -> expandToAllPendingInHitTables converts all 3 cells independently
        val tap1 = makeStroke(listOf(242f to 272f, 243f to 273f), startTimeMs = 1600L, stepMs = 25L)
        val tap2 = makeStroke(listOf(244f to 273f, 245f to 274f), startTimeMs = 1720L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, tap1).tapOutcome)
        val res = dispatchPenActionUp(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, res.tapOutcome)
        assertTrue(res.conversionResult?.isSuccess == true)

        val decoded = CanvasTableData.decode(
            repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("North", decoded.cells[0][0])
        assertEquals("East", decoded.cells[0][1])
        assertEquals("", decoded.cells[1][0])
        assertEquals("South", decoded.cells[1][1])

        // Recognizer must have received 3 separate per-cell batches
        assertEquals(3, recognizer.batches.size)
        assertEquals("Header text", coordinator.uiState.value.body)
        assertEquals("Header text", repo.getNoteById(note.id)!!.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun interactiveTable_selectiveLassoConversionAndKeepAsInkPreservesRemainingInkPermanently() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, _, _, _ ->
            if (cx < 400f) "SelectedCell" else "ShouldNotConvert"
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val note = coordinator.createNewNote(initialTitle = "Selective & Keep Ink", initialBody = "Fixed body")

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        val cell00Stroke = wordStroke(240f, 270f, 1000L)
        val cell11Stroke = wordStroke(540f, 420f, 1100L)
        coordinator.addStroke(cell00Stroke)
        coordinator.addStroke(cell11Stroke)

        // Lasso ONLY cell (0,0) and convert -> cell (1,1) remains unconverted ink
        val lasso = rectLassoPolygon(180f, 230f, 300f, 310f)
        val selected = LassoSelectionHelper.findStrokesInLasso(coordinator.uiState.value.strokes, lasso)
        assertEquals(setOf(0), selected)

        val convertRes = coordinator.convertSelectedStrokesToText(selected, density = DENSITY)
        assertTrue(convertRes.isSuccess)
        assertEquals("SelectedCell", convertRes.getOrNull())

        val tableAfterSelective = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("SelectedCell", tableAfterSelective.cells[0][0])
        assertEquals("", tableAfterSelective.cells[1][1])
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertFalse(coordinator.uiState.value.strokes.single().isDrawing)

        // Tap "Keep as Ink" -> locks cell (1,1) stroke permanently as drawing
        coordinator.keepPendingHandwritingAsInk()
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.strokes.single().isDrawing)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)

        // Subsequent commitHandwritingPreview must NOT convert or delete the locked ink
        val commitAfterLock = coordinator.commitHandwritingPreview(density = DENSITY)
        assertTrue(commitAfterLock.isSuccess)
        assertEquals("", commitAfterLock.getOrNull())
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.strokes.single().isDrawing)

        val tableFinal = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("SelectedCell", tableFinal.cells[0][0])
        assertEquals("", tableFinal.cells[1][1])
        assertEquals("Fixed body", coordinator.uiState.value.body)

        // Undo Keep as Ink restores stroke to pending OCR state
        coordinator.undoStroke()
        assertFalse(coordinator.uiState.value.strokes.single().isDrawing)
    }

    // -------------------------------------------------------------------------
    // 3. TABLE DRAG + PAGE MOVE WITH UNCONVERTED IN-CELL INK
    // -------------------------------------------------------------------------

    @Test
    fun interactiveTableDrag_movesEnclosedUnconvertedInkAndRoutesFutureOcrToNewPosition() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, _, _, _ ->
            if (cx < 540f) "LeftMoved" else "RightMoved"
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val note = coordinator.createNewNote(initialTitle = "Table Drag", initialBody = "Unchanged")

        // 2x2 table at (100, 200), 300dp x 150dp -> 600x300 px
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )
        val tableAtt = repo.getAllAttachmentsSnapshot().single()
        val oldBounds = CanvasTableGeometry.resolveBoundsPx(
            tableAtt.posX, tableAtt.posY, tableAtt.widthDp, tableAtt.heightDp, DENSITY
        )

        // Two unconverted strokes inside table + one outside stroke
        val inside00 = wordStroke(240f, 270f, 1000L)
        val inside11 = wordStroke(560f, 420f, 1100L)
        val outside = wordStroke(880f, 270f, 1200L)
        coordinator.addStroke(inside00)
        coordinator.addStroke(inside11)
        coordinator.addStroke(outside)

        // Mirror UnifiedNoteCanvas drag by dx = +140f, dy = +90f -> new origin (240, 290)
        val dx = 140f
        val dy = 90f
        val enclosed = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = coordinator.uiState.value.strokes,
            left = oldBounds.left,
            top = oldBounds.top,
            right = oldBounds.right,
            bottom = oldBounds.bottom
        )
        assertEquals(setOf(0, 1), enclosed)
        assertTrue(coordinator.moveStrokes(enclosed, dx, dy))
        coordinator.updateAttachmentGeometry(tableAtt.copy(posX = tableAtt.posX + dx, posY = tableAtt.posY + dy))

        val movedStrokes = coordinator.uiState.value.strokes
        assertEquals(240f + dx, movedStrokes[0].boundingBox()!!.centerX, 0.01f)
        assertEquals(270f + dy, movedStrokes[0].boundingBox()!!.centerY, 0.01f)
        assertEquals(560f + dx, movedStrokes[1].boundingBox()!!.centerX, 0.01f)
        assertEquals(420f + dy, movedStrokes[1].boundingBox()!!.centerY, 0.01f)
        // Outside stroke did NOT move
        assertEquals(880f, movedStrokes[2].boundingBox()!!.centerX, 0.01f)
        assertEquals(270f, movedStrokes[2].boundingBox()!!.centerY, 0.01f)

        // Committing handwriting now routes moved strokes into moved table's cells, leaving outside stroke
        val commitRes = coordinator.commitHandwritingPreview(density = DENSITY)
        assertTrue(commitRes.isSuccess)
        val decoded = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("LeftMoved", decoded.cells[0][0])
        assertEquals("RightMoved", decoded.cells[1][1])
        assertEquals("Unchanged", coordinator.uiState.value.body)
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(880f, coordinator.uiState.value.strokes.single().boundingBox()!!.centerX, 0.01f)
    }

    @Test
    fun interactiveTablePageTransferToPage3_movesTableAndEnclosedInkWhilePage1OutsideInkStaysOnPage1() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, _, _, _ ->
            if (cx < 400f) "P3_A" else "P3_B"
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val note = coordinator.createNewNote(initialTitle = "Page Transfer", initialBody = "Notes")
        coordinator.togglePagedMode()

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )
        val tableAtt = repo.getAllAttachmentsSnapshot().single()
        val oldBounds = CanvasTableGeometry.resolveBoundsPx(
            tableAtt.posX, tableAtt.posY, tableAtt.widthDp, tableAtt.heightDp, DENSITY
        )

        // Two unconverted strokes inside table on Page 1 + one outside stroke on Page 1
        val inside1 = wordStroke(220f, 260f, 1000L)
        val inside2 = wordStroke(550f, 430f, 1100L)
        val page1Outside = wordStroke(220f, 750f, 1200L)
        coordinator.addStroke(inside1)
        coordinator.addStroke(inside2)
        coordinator.addStroke(page1Outside)

        // Move table from Page 1 (index 0) -> Page 3 (index 2)
        val targetPageIndex = 2
        val targetY = PageTransferHelper.computeTargetPageY(
            currentY = oldBounds.top,
            targetPageIndex = targetPageIndex,
            pageStridePx = PAGE_STRIDE_PX,
            itemHeightPx = oldBounds.height,
            bottomMarginPx = 40f * DENSITY
        )
        val deltaY = targetY - oldBounds.top
        assertTrue(deltaY > PAGE_STRIDE_PX)

        val enclosed = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = coordinator.uiState.value.strokes,
            left = oldBounds.left,
            top = oldBounds.top,
            right = oldBounds.right,
            bottom = oldBounds.bottom
        )
        assertEquals(setOf(0, 1), enclosed)
        assertTrue(coordinator.moveStrokes(enclosed, 0f, deltaY))
        coordinator.updateAttachment(tableAtt.copy(posY = targetY))

        val movedTable = repo.getAllAttachmentsSnapshot().single()
        assertEquals(2, PageTransferHelper.computePageIndex(movedTable.posY, PAGE_STRIDE_PX, pageCount = 3))

        val afterStrokes = coordinator.uiState.value.strokes
        assertEquals(2, PageTransferHelper.computePageIndex(afterStrokes[0].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(2, PageTransferHelper.computePageIndex(afterStrokes[1].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(0, PageTransferHelper.computePageIndex(afterStrokes[2].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(750f, afterStrokes[2].boundingBox()!!.centerY, 0.01f)

        // Converting on Page 3 fills the moved table while Page 1 outside stroke stays on Page 1
        val cluster = coordinator.findOcrClusterAt(afterStrokes[0].boundingBox()!!.centerX, afterStrokes[0].boundingBox()!!.centerY)
        val commitRes = coordinator.commitHandwritingPreview(targetStrokeIndices = cluster, density = DENSITY)
        assertTrue(commitRes.isSuccess)
        val decoded = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("P3_A", decoded.cells[0][0])
        assertEquals("P3_B", decoded.cells[1][1])
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(750f, coordinator.uiState.value.strokes.single().boundingBox()!!.centerY, 0.01f)
    }

    // -------------------------------------------------------------------------
    // 4. SCRIBBLE-TO-DELETE END-TO-END
    // -------------------------------------------------------------------------

    @Test
    fun scribbleOverSingleInteractiveTableCell_clearsOnlyTargetCellTextAndInkLeavingAdjacentIntact() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, RecordingAiService())
        val note = coordinator.createNewNote(initialTitle = "Scribble Table", initialBody = "Body safe")

        // 2x2 table at (100, 200), 300dp x 150dp on density=2.0f -> 600x300 px
        // Cell (0,0): x=[100..400], y=[200..350]; Cell (0,1): x=[400..700], y=[200..350]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 2,
                cellTexts = mapOf(
                    (0 to 0) to "Alpha",
                    (0 to 1) to "Beta",
                    (1 to 0) to "Gamma",
                    (1 to 1) to "Delta"
                )
            ),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Add unconverted ink inside (0,0) and adjacent cell (0,1)
        val inkIn00 = wordStroke(220f, 270f, 1000L)
        val inkIn01 = wordStroke(550f, 270f, 1100L)
        coordinator.addStroke(inkIn00)
        coordinator.addStroke(inkIn01)

        // Dense compact horizontal zig-zag scribble strictly over cell (0,0)
        val scribbleIn00 = makeStroke(
            pts = listOf(
                180f to 260f, 220f to 262f, 260f to 264f,
                220f to 268f, 180f to 270f,
                220f to 274f, 260f to 276f,
                220f to 280f, 180f to 282f,
                220f to 284f, 260f to 286f
            ),
            startTimeMs = 1500L,
            stepMs = 15L
        )
        val scribbleBounds = PenGestureDetector.detectScribble(scribbleIn00, compactMode = true)
        assertNotNull("Compact scribble inside table cell must be detected", scribbleBounds)

        // Mirror UnifiedNoteCanvas scribble dispatch: erase ink in bounds + clear target cell text
        val erasedInkCount = coordinator.eraseInBounds(scribbleBounds!!)
        assertEquals(1, erasedInkCount)
        val clearedCell = coordinator.clearTableCellAt(scribbleBounds.centerX, scribbleBounds.centerY, density = DENSITY)
        assertTrue(clearedCell)

        // Verify ONLY cell (0,0) text and ink were cleared; adjacent cells and body intact
        val decoded = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("", decoded.cells[0][0])
        assertEquals("Beta", decoded.cells[0][1])
        assertEquals("Gamma", decoded.cells[1][0])
        assertEquals("Delta", decoded.cells[1][1])
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(inkIn01, coordinator.uiState.value.strokes.single())
        assertEquals("Body safe", coordinator.uiState.value.body)
    }

    @Test
    fun cursiveHeAndItInsideTableCell_neverTriggerScribbleEraseAndConvertCleanly() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { cx, _, _, _ ->
            if (cx < 400f) "He" else "it"
        }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(initialTitle = "Cursive Safety", initialBody = "Body")

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((1 to 0) to "Existing")),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Cursive "He" in cell (0,0) — monotonic left-to-right strokes
        val hLeftStem = makeStroke(listOf(180f to 242f, 180f to 266f, 180f to 290f), startTimeMs = 1000L)
        val hCrossAndE = makeStroke(
            pts = listOf(
                180f to 266f, 200f to 266f, 200f to 244f, 200f to 290f,
                214f to 276f, 224f to 268f, 218f to 265f, 214f to 278f,
                224f to 288f, 236f to 282f
            ),
            startTimeMs = 1120L
        )
        // Cursive "it" in cell (0,1)
        val iAndT = makeStroke(
            pts = listOf(
                480f to 262f, 480f to 288f, 494f to 286f,
                502f to 246f, 502f to 288f, 516f to 284f
            ),
            startTimeMs = 1320L
        )
        val tBar = makeStroke(listOf(492f to 260f, 502f to 260f, 514f to 260f), startTimeMs = 1460L)
        val iDot = makeStroke(listOf(480f to 250f, 481f to 251f), startTimeMs = 1540L, stepMs = 25L)

        // None of these cursive strokes may trigger scribble erase (compact OR standard mode)
        for (stroke in listOf(hLeftStem, hCrossAndE, iAndT, tBar, iDot)) {
            assertNull("Cursive stroke must NOT trigger compact scribble", PenGestureDetector.detectScribble(stroke, compactMode = true))
            assertNull("Cursive stroke must NOT trigger standard scribble", PenGestureDetector.detectScribble(stroke, compactMode = false))
            val dispatch = dispatchPenActionUp(detector, coordinator, stroke)
            assertFalse(dispatch.conversionTriggered)
        }

        // Now double-tap in cell (0,0) -> converts both cells cleanly
        val tap1 = makeStroke(listOf(210f to 272f, 211f to 273f), startTimeMs = 2000L, stepMs = 25L)
        val tap2 = makeStroke(listOf(212f to 273f, 213f to 274f), startTimeMs = 2120L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, tap1).tapOutcome)
        val commit = dispatchPenActionUp(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, commit.tapOutcome)
        assertTrue(commit.conversionResult?.isSuccess == true)

        val decoded = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("He", decoded.cells[0][0])
        assertEquals("it", decoded.cells[0][1])
        assertEquals("Existing", decoded.cells[1][0])
        assertEquals("Body", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    // -------------------------------------------------------------------------
    // 5. UNIVERSAL LASSO SELECTION & CROSS-PAGE MOVE
    // -------------------------------------------------------------------------

    @Test
    fun lassoSelection_selectMoveRecolorDuplicateAndDeleteWithUndoRedo() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, RecordingAiService())
        coordinator.createNewNote(initialTitle = "Lasso Ops")

        val s0 = wordStroke(120f, 150f, 1000L, colorArgb = INK_BLACK)
        val s1 = wordStroke(170f, 160f, 1100L, colorArgb = INK_BLACK)
        val s2Outside = wordStroke(520f, 450f, 1200L, colorArgb = INK_BLACK)
        coordinator.addStroke(s0)
        coordinator.addStroke(s1)
        coordinator.addStroke(s2Outside)

        val polygon = rectLassoPolygon(80f, 110f, 220f, 200f)
        val selected = LassoSelectionHelper.findStrokesInLasso(coordinator.uiState.value.strokes, polygon)
        assertEquals(setOf(0, 1), selected)

        // 1. Move on-page
        assertTrue(coordinator.moveStrokes(selected, dx = 60f, dy = 40f))
        assertEquals(180f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerX, 0.01f)
        assertEquals(190f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerY, 0.01f)
        assertEquals(520f, coordinator.uiState.value.strokes[2].boundingBox()!!.centerX, 0.01f)

        // 2. Recolor selected
        coordinator.recolorSelectedStrokes(selected, INK_BLUE)
        assertEquals(INK_BLUE, coordinator.uiState.value.strokes[0].colorArgb)
        assertEquals(INK_BLUE, coordinator.uiState.value.strokes[1].colorArgb)
        assertEquals(INK_BLACK, coordinator.uiState.value.strokes[2].colorArgb)

        // 3. Duplicate selected -> 5 strokes total
        val duplicatedIndices = coordinator.duplicateSelectedStrokes(selected)
        assertEquals(setOf(3, 4), duplicatedIndices)
        assertEquals(5, coordinator.uiState.value.strokes.size)

        // 4. Delete duplicated selection -> back to 3 strokes
        coordinator.deleteSelectedStrokes(duplicatedIndices)
        assertEquals(3, coordinator.uiState.value.strokes.size)

        // 5. Undo delete -> restores 5 strokes; Redo delete -> back to 3 strokes
        coordinator.undoStroke()
        assertEquals(5, coordinator.uiState.value.strokes.size)
        coordinator.redoStroke()
        assertEquals(3, coordinator.uiState.value.strokes.size)
    }

    @Test
    fun lassoCrossPageMove_translatesSelectedStrokesToPage3WhileIsolatingOtherPagesAndTextRange() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, RecordingAiService())
        coordinator.createNewNote(initialTitle = "Lasso Cross-Page", initialBody = "Alpha Beta Gamma")
        coordinator.togglePagedMode()

        // Page 1 strokes (2 inside lasso, 1 outside), Page 2 stroke
        val p1SelectedA = wordStroke(140f, 180f, 1000L)
        val p1SelectedB = wordStroke(200f, 200f, 1100L)
        val p1Unselected = wordStroke(600f, 200f, 1200L)
        val p2Stroke = wordStroke(180f, PAGE_STRIDE_PX + 200f, 1300L)
        coordinator.addStroke(p1SelectedA)
        coordinator.addStroke(p1SelectedB)
        coordinator.addStroke(p1Unselected)
        coordinator.addStroke(p2Stroke)

        val lasso = rectLassoPolygon(100f, 140f, 250f, 240f)
        val selected = LassoSelectionHelper.findStrokesInLasso(coordinator.uiState.value.strokes, lasso)
        assertEquals(setOf(0, 1), selected)

        val selBounds = LassoSelectionHelper.computeSelectionBounds(coordinator.uiState.value.strokes, selected)!!
        val targetY = PageTransferHelper.computeTargetPageY(
            currentY = selBounds.minY,
            targetPageIndex = 2, // Page 3
            pageStridePx = PAGE_STRIDE_PX,
            itemHeightPx = selBounds.height,
            bottomMarginPx = 40f * DENSITY
        )
        val deltaY = targetY - selBounds.minY
        assertTrue(coordinator.moveStrokes(selected, 0f, deltaY))

        val strokesAfter = coordinator.uiState.value.strokes
        assertEquals(2, PageTransferHelper.computePageIndex(strokesAfter[0].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(2, PageTransferHelper.computePageIndex(strokesAfter[1].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(0, PageTransferHelper.computePageIndex(strokesAfter[2].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(1, PageTransferHelper.computePageIndex(strokesAfter[3].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))

        // Verify LassoSelectionHelper.findCharRangeInLasso isolates "Beta" cleanly
        val body = coordinator.uiState.value.body // "Alpha Beta Gamma"
        val charCenters = body.indices.map { idx -> (40f + idx * 14f) to 100f }
        // "Beta" is indices 6..9 -> x in [124..166]
        val textLasso = rectLassoPolygon(118f, 80f, 174f, 120f)
        val charRange = LassoSelectionHelper.findCharRangeInLasso(body, charCenters, textLasso)
        assertEquals(6 to 10, charRange)
        assertEquals("Beta", body.substring(charRange!!.first, charRange.second))
    }

    // -------------------------------------------------------------------------
    // 6. TEXT BOX DETACH & RETURN-TO-NOTE + TEXT DRAG REORDER + UNDO/REDO
    // -------------------------------------------------------------------------

    @Test
    fun textBoxDetachEditReturnToNote_andAiContextIncludesFloatingTextBox() = runTest {
        val repo = InMemoryNoteRepository()
        val aiService = RecordingAiService(Result.success("Combined summary"))
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, aiService)

        val note = coordinator.createNewNote(
            initialTitle = "Architecture Spec",
            initialBody = "Intro line\nDetached insight\nClosing line"
        )

        // 1. Detach "Detached insight" into a floating TEXT_BOX and update note body
        val detachedText = "Detached insight"
        coordinator.updateBody("Intro line\nClosing line")
        val boxId = coordinator.addTextBox(initialText = detachedText, posX = 120f, posY = 300f).getOrThrow()

        val createdBox = repo.getAllAttachmentsSnapshot().single { it.id == boxId }
        assertEquals(AttachmentType.TEXT_BOX.name, createdBox.type)
        assertEquals(detachedText, createdBox.uriOrUrl)

        // 2. Edit floating TEXT_BOX content and move it
        val editedBox = createdBox.copy(uriOrUrl = "Edited floating insight", posX = 260f, posY = 420f)
        coordinator.updateAttachment(editedBox)
        val reloadedBox = repo.getAllAttachmentsSnapshot().single { it.id == boxId }
        assertEquals("Edited floating insight", reloadedBox.uriOrUrl)
        assertEquals(260f, reloadedBox.posX, 0.01f)

        // 3. Ask AI while text box is floating -> prompt context includes [Floating Text Boxes]
        val aiRes = coordinator.askAi("Summarize")
        assertTrue(aiRes.isSuccess)
        val sentBody = aiService.calls.single().noteBody
        assertTrue(sentBody.contains("Intro line\nClosing line"))
        assertTrue(sentBody.contains("[Floating Text Boxes]"))
        assertTrue(sentBody.contains("Edited floating insight"))

        // 4. Return text box to note body (mirroring IdeaNotesScreen.onMergeTextBoxToNote)
        coordinator.appendToBody(reloadedBox.uriOrUrl)
        coordinator.removeAttachment(reloadedBox)

        assertTrue(repo.getAllAttachmentsSnapshot().isEmpty())
        val expectedFinalBody = "Intro line\nClosing line\nEdited floating insight"
        assertEquals(expectedFinalBody, coordinator.uiState.value.body)
        assertEquals(expectedFinalBody, repo.getNoteById(note.id)!!.body)
    }

    @Test
    fun textDragReorderAndInkUndoRedo_sequenceRemainsConsistentAcrossEdits() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "ok" }, RecordingAiService())

        val note = coordinator.createNewNote(
            initialTitle = "Reorder & Undo",
            initialBody = "First second third\nLine two\nLine three"
        )

        // 1. Move "second" (indices 6..12) one word left via TextDragReorderHelper
        val movedLeft = TextDragReorderHelper.moveSelectedWordLeft(coordinator.uiState.value.body, 6, 12)
        assertEquals("second First third\nLine two\nLine three", movedLeft.text)
        coordinator.updateBody(movedLeft.text)

        // 2. Move "second" back right one word
        val movedRight = TextDragReorderHelper.moveSelectedWordRight(
            coordinator.uiState.value.body,
            movedLeft.newSelectionStart,
            movedLeft.newSelectionEnd
        )
        assertEquals("First second third\nLine two\nLine three", movedRight.text)
        coordinator.updateBody(movedRight.text)

        // 3. Move "Line two" down below "Line three"
        val lineTwoStart = coordinator.uiState.value.body.indexOf("Line two")
        val movedLinesDown = TextDragReorderHelper.moveSelectedLinesDown(
            coordinator.uiState.value.body,
            lineTwoStart,
            lineTwoStart + "Line two".length
        )
        assertEquals("First second third\nLine three\nLine two", movedLinesDown.text)
        coordinator.updateBody(movedLinesDown.text)

        // 4. Interleave ink strokes, move, undo, redo — verify body & attachments remain untouched
        val boxId = coordinator.addTextBox("Pinned note", 80f, 180f).getOrThrow()
        val s1 = wordStroke(120f, 120f, 1000L)
        val s2 = wordStroke(220f, 120f, 1100L)
        coordinator.addStroke(s1)
        coordinator.addStroke(s2)
        coordinator.moveStrokes(setOf(0), 50f, 25f)
        coordinator.deleteSelectedStrokes(setOf(1))
        assertEquals(1, coordinator.uiState.value.strokes.size)

        coordinator.undoStroke() // undo delete
        assertEquals(2, coordinator.uiState.value.strokes.size)
        coordinator.undoStroke() // undo move
        assertEquals(120f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerX, 0.01f)
        coordinator.redoStroke() // redo move
        assertEquals(170f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerX, 0.01f)

        // Persisted body and text box must remain completely consistent
        assertEquals("First second third\nLine three\nLine two", repo.getNoteById(note.id)!!.body)
        assertEquals("Pinned note", repo.getAllAttachmentsSnapshot().single { it.id == boxId }.uriOrUrl)
    }

    // -------------------------------------------------------------------------
    // 7. CONCURRENT TABLE GEOMETRY VS CELL CONTENT UPDATES & ADVERSARIAL CASES
    // -------------------------------------------------------------------------

    @Test
    fun concurrentTableGeometryAndCellContentUpdates_bidirectionalStaleSnapshotsNeverClobber() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, PositionAwareRecognizer { _, _, _, _ -> "" }, RecordingAiService())
        val note = coordinator.createNewNote(initialTitle = "Partial Update Concurrency")

        val initialData = CanvasTableData.create(2, 2)
        val tableId = coordinator.addCanvasTable(
            noteId = note.id,
            tableData = initialData,
            posX = 100f,
            posY = 200f,
            widthDp = 320f,
            heightDp = 160f
        )
        val staleSnapshot = repo.getAllAttachmentsSnapshot().single { it.id == tableId }

        // Direction A: Cell edit first, then stale-snapshot geometry update (both direct and via updateAttachment)
        val dataA = initialData.withCellText(0, 0, "Q1").withCellText(0, 1, "Q2")
        coordinator.updateCanvasTableData(staleSnapshot, dataA)
        coordinator.updateAttachmentGeometry(staleSnapshot.copy(posX = 340f, posY = 1880f, widthDp = 440f, heightDp = 220f))

        val afterA = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
        assertEquals(340f, afterA.posX, 0.01f)
        assertEquals(1880f, afterA.posY, 0.01f)
        assertEquals(440f, afterA.widthDp, 0.01f)
        assertEquals(220f, afterA.heightDp, 0.01f)
        assertEquals("Q1", CanvasTableData.decode(afterA.uriOrUrl).cells[0][0])
        assertEquals("Q2", CanvasTableData.decode(afterA.uriOrUrl).cells[0][1])

        // Direction B: Geometry update via updateAttachment (TABLE branch) + updateAttachmentGeometry(id, ...),
        // followed by stale-snapshot structural + content update (addRow + addCol + cell text)
        coordinator.updateAttachment(staleSnapshot.copy(posX = 480f, posY = 2120f, widthDp = 500f, heightDp = 260f))
        val dataB = dataA.addRow().addCol().withCellText(2, 2, "Total")
        coordinator.updateCanvasTableData(staleSnapshot, dataB)

        val afterB = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
        assertEquals(480f, afterB.posX, 0.01f)
        assertEquals(2120f, afterB.posY, 0.01f)
        assertEquals(500f, afterB.widthDp, 0.01f)
        assertEquals(260f, afterB.heightDp, 0.01f)
        assertEquals("3×3 Table", afterB.label)
        val decodedB = CanvasTableData.decode(afterB.uriOrUrl)
        assertEquals(3, decodedB.rows)
        assertEquals(3, decodedB.cols)
        assertEquals("Q1", decodedB.cells[0][0])
        assertEquals("Total", decodedB.cells[2][2])
    }

    @Test
    fun adversarialClampedTableAndIDot_doesNotPrematurelyCommitAndRoutesToClampedCell() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = PositionAwareRecognizer { _, _, _, _ -> "fit" }
        val coordinator = NotesCoordinator(repo, recognizer, RecordingAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(initialTitle = "Clamped i-dot", initialBody = "Untouched")

        // Negative origin and undersized dp: clamped at density=2.0f to (0, 0), 360x192 px
        // 2x2 cells: col0=[0..180), col1=[180..360], row0=[0..96), row1=[96..192]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = -40f,
            posY = -20f,
            widthDp = 80f,
            heightDp = 30f
        )

        // Write 'f', 'i' stem, 'i' dot, 't' inside clamped cell (0, 1) around x=260, y=50
        val fStroke = makeStroke(listOf(230f to 30f, 230f to 70f), startTimeMs = 1000L)
        val iStem = makeStroke(listOf(255f to 48f, 255f to 70f), startTimeMs = 1120L)
        val iDot = makeStroke(listOf(255f to 36f, 256f to 37f), startTimeMs = 1220L, stepMs = 25L)
        val tStroke = makeStroke(listOf(280f to 32f, 280f to 70f), startTimeMs = 1340L)

        assertEquals(TapEvaluationOutcome.STROKE, dispatchPenActionUp(detector, coordinator, fStroke).tapOutcome)
        assertEquals(TapEvaluationOutcome.STROKE, dispatchPenActionUp(detector, coordinator, iStem).tapOutcome)
        val dotOutcome = dispatchPenActionUp(detector, coordinator, iDot)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dotOutcome.tapOutcome)
        assertTrue(dotOutcome.strokeCommitted)
        assertFalse(dotOutcome.conversionTriggered)
        assertEquals(TapEvaluationOutcome.STROKE, dispatchPenActionUp(detector, coordinator, tStroke).tapOutcome)

        // Intentional stationary double-tap commits "fit" to clamped cell (0, 1)
        val tap1 = makeStroke(listOf(260f to 52f, 261f to 53f), startTimeMs = 1700L, stepMs = 25L)
        val tap2 = makeStroke(listOf(262f to 53f, 263f to 54f), startTimeMs = 1830L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, tap1).tapOutcome)
        val tap2Res = dispatchPenActionUp(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tap2Res.tapOutcome)
        assertTrue(tap2Res.conversionResult?.isSuccess == true)

        val decoded = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("fit", decoded.cells[0][1])
        assertEquals("Untouched", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun backupAndRestoreRoundTrip_preservesPagedModeTablesTextBoxesAndAllInkFlags() = runTest {
        val sourceRepo = InMemoryNoteRepository()
        val sourceCoordinator = NotesCoordinator(
            sourceRepo,
            PositionAwareRecognizer { _, _, _, _ -> "ok" },
            RecordingAiService()
        )

        val note = sourceCoordinator.createNewNote(initialTitle = "Full State Note", initialBody = "Body line")
        sourceCoordinator.togglePagedMode()
        sourceCoordinator.updatePaperTemplate(PaperTemplate.CORNELL)

        val pendingStroke = wordStroke(120f, 160f, 1000L)
        val lockedDrawing = wordStroke(220f, 160f, 1100L).copy(isDrawing = true)
        val highlight = makeStroke(
            pts = listOf(100f to 160f, 260f to 160f),
            startTimeMs = 1200L,
            colorArgb = HIGHLIGHT_YELLOW,
            strokeWidth = 20f,
            isHighlighter = true
        )
        sourceCoordinator.addStroke(pendingStroke)
        sourceCoordinator.addStroke(lockedDrawing)
        sourceCoordinator.addStroke(highlight)

        sourceCoordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "Key", (1 to 1) to "Val")),
            posX = 90f,
            posY = PAGE_STRIDE_PX + 120f,
            widthDp = 340f,
            heightDp = 170f
        )
        sourceCoordinator.addTextBox("Floating memo", posX = 140f, posY = 480f).getOrThrow()

        val backupJson = sourceCoordinator.createBackupJson()

        val destRepo = InMemoryNoteRepository()
        val destCoordinator = NotesCoordinator(
            destRepo,
            PositionAwareRecognizer { _, _, _, _ -> "ok" },
            RecordingAiService()
        )
        val restoreRes = destCoordinator.restoreFromBackupJson(backupJson)
        assertTrue(restoreRes.isSuccess)

        val restoredNote = destRepo.getNoteById(note.id)!!
        assertTrue(restoredNote.isPaged)
        assertEquals(PaperTemplate.CORNELL.name, restoredNote.paperTemplate)
        val restoredStrokes = StrokeJsonCodec.decode(restoredNote.inkStrokesJson)
        assertEquals(3, restoredStrokes.size)
        assertFalse(restoredStrokes[0].isDrawing)
        assertTrue(restoredStrokes[1].isDrawing)
        assertTrue(restoredStrokes[2].isHighlighter)

        val restoredAtts = destRepo.getAllAttachmentsSnapshot()
        assertEquals(2, restoredAtts.size)
        val restoredTable = restoredAtts.single { it.type == AttachmentType.TABLE.name }
        val decodedTable = CanvasTableData.decode(restoredTable.uriOrUrl)
        assertEquals("Key", decodedTable.cells[0][0])
        assertEquals("Val", decodedTable.cells[1][1])
        assertEquals(PAGE_STRIDE_PX + 120f, restoredTable.posY, 0.01f)

        val restoredBox = restoredAtts.single { it.type == AttachmentType.TEXT_BOX.name }
        assertEquals("Floating memo", restoredBox.uriOrUrl)
    }
}

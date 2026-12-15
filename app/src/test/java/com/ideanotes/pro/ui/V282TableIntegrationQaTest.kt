package com.ideanotes.pro.ui

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PageTransferHelper
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Independent Integration & QA Sign-Off test suite for IdeaNotes Pro v2.8.2.
 * Verifies C-1, M-1, M-4, and H-3 end-to-end across NotesCoordinator,
 * InMemoryNoteRepository, InkEngine, HandwritingRecognitionService, and AiAssistantService.
 */
class V282TableIntegrationQaTest {

    private fun wordStroke(cx: Float, cy: Float, baseTime: Long = 2000L): InkStroke {
        return InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(cx - 12f, cy - 6f, baseTime),
                InkPoint(cx, cy + 6f, baseTime + 10L),
                InkPoint(cx + 12f, cy - 6f, baseTime + 20L)
            )
        )
    }

    private fun positionAwareRecognizer(
        mapper: (cx: Float, cy: Float, spanX: Float) -> String
    ): HandwritingRecognitionService = object : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
            val minX = strokes.mapNotNull { it.boundingBox()?.minX }.minOrNull() ?: 0f
            val maxX = strokes.mapNotNull { it.boundingBox()?.maxX }.maxOrNull() ?: 0f
            val minY = strokes.mapNotNull { it.boundingBox()?.minY }.minOrNull() ?: 0f
            val maxY = strokes.mapNotNull { it.boundingBox()?.maxY }.maxOrNull() ?: 0f
            val cx = (minX + maxX) * 0.5f
            val cy = (minY + maxY) * 0.5f
            return Result.success(mapper(cx, cy, maxX - minX))
        }

        override suspend fun recognizeTableCells(
            table: DetectedTable,
            strokes: List<InkStroke>
        ): Map<Pair<Int, Int>, String> = emptyMap()
    }

    @Test
    fun polishAndInsertHandwriting_polishesEachTableCellIndependentlyWithoutTouchingNoteBody() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = positionAwareRecognizer { cx, _, spanX ->
            // If all 3 cells were mistakenly combined into a single recognition pass, return merged text
            if (spanX > 250f) {
                "he she it"
            } else {
                when {
                    cx < 300f -> "he"
                    cx < 500f -> "she"
                    else -> "it"
                }
            }
        }
        val polishedCalls = mutableListOf<String>()
        val capitalizingAi = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.success("ok")

            override suspend fun polishHandwriting(
                rawOcrText: String,
                isMarkdownTable: Boolean
            ): Result<String> {
                polishedCalls.add(rawOcrText)
                val capitalized = rawOcrText.trim().replaceFirstChar { it.uppercaseChar() }
                return Result.success(capitalized)
            }
        }

        val coordinator = NotesCoordinator(repo, recognizer, capitalizingAi)
        val note = coordinator.createNewNote(
            initialTitle = "C-1 AI Table Polish",
            initialBody = "Existing note body"
        )

        // 3x3 table at (100, 200), 300dp x 150dp on density = 2.0f -> 600x300 px (200px/col, 100px/row)
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Pending OCR strokes in r1c1 (200, 250), r1c2 (400, 250), r1c3 (600, 250)
        coordinator.addStroke(wordStroke(200f, 250f, baseTime = 1000L))
        coordinator.addStroke(wordStroke(400f, 250f, baseTime = 2000L))
        coordinator.addStroke(wordStroke(600f, 250f, baseTime = 3000L))

        val result = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = 2.0f)
        assertTrue(result.isSuccess)

        // Note body must NOT be polluted
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals("Existing note body", repo.getNoteById(note.id)?.body)

        // Each table cell should be polished independently
        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("He", decoded.cells[0][0])
        assertEquals("She", decoded.cells[0][1])
        assertEquals("It", decoded.cells[0][2])
        assertEquals(listOf("he", "she", "it"), polishedCalls)

        // Pending OCR strokes must be cleared
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun polishAndInsertHandwriting_fallsBackToRawCellOcrWhenAiFails() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = positionAwareRecognizer { cx, _, spanX ->
            if (spanX > 250f) {
                "he she it"
            } else {
                when {
                    cx < 300f -> "he"
                    cx < 500f -> "she"
                    else -> "it"
                }
            }
        }
        val failingAi = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.failure(RuntimeException("Model busy"))

            override suspend fun polishHandwriting(
                rawOcrText: String,
                isMarkdownTable: Boolean
            ): Result<String> = Result.failure(RuntimeException("Model busy"))
        }

        val coordinator = NotesCoordinator(repo, recognizer, failingAi)
        val note = coordinator.createNewNote(
            initialTitle = "C-1 Fallback",
            initialBody = "Existing note body"
        )

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        coordinator.addStroke(wordStroke(200f, 250f, baseTime = 1000L))
        coordinator.addStroke(wordStroke(400f, 250f, baseTime = 2000L))
        coordinator.addStroke(wordStroke(600f, 250f, baseTime = 3000L))

        val result = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = 2.0f)
        assertTrue(result.isSuccess)

        // Note body stays untouched
        assertEquals("Existing note body", coordinator.uiState.value.body)
        assertEquals("Existing note body", repo.getNoteById(note.id)?.body)

        // Cells still receive raw Stage-1 ML Kit OCR text
        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("he", decoded.cells[0][0])
        assertEquals("she", decoded.cells[0][1])
        assertEquals("it", decoded.cells[0][2])

        // Pending OCR strokes cleared
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun concurrentTableContentAndGeometryUpdates_doNotClobberEachOther() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = positionAwareRecognizer { _, _, _ -> "" }
        val ai = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.success("ok")
        }
        val coordinator = NotesCoordinator(repo, recognizer, ai)
        val note = coordinator.createNewNote(initialTitle = "M-1 Concurrency")

        val initialTable = CanvasTableData.create(3, 3)
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = initialTable,
            posX = 100f,
            posY = 1000f,
            widthDp = 360f,
            heightDp = 180f
        )

        // Capture stale AttachmentEntity snapshot BEFORE editing
        val staleSnapshot = repo.getAllAttachmentsSnapshot().single()
        assertEquals(1000f, staleSnapshot.posY, 0.01f)
        assertEquals("", CanvasTableData.decode(staleSnapshot.uriOrUrl).cells[0][0])

        // 1. Update table cell content using stale snapshot
        val updatedCellsWithH1 = initialTable.withCellText(0, 0, "H1")
        coordinator.updateCanvasTableData(staleSnapshot, updatedCellsWithH1)

        // 2. Rapid Move-to-Page-1 geometry update using the SAME stale snapshot (which still has empty cells)
        coordinator.updateAttachmentGeometry(staleSnapshot.copy(posY = 80f))

        // Reload from repository and assert BOTH geometry and content are preserved
        val reloaded = repo.getAllAttachmentsSnapshot().single()
        assertEquals(80f, reloaded.posY, 0.01f)
        assertEquals(100f, reloaded.posX, 0.01f)
        assertEquals("H1", CanvasTableData.decode(reloaded.uriOrUrl).cells[0][0])
    }

    @Test
    fun tableBoundsClamping_matchesHitTestingWhenAttachmentHasOutOfRangeDimensions() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = positionAwareRecognizer { _, _, _ -> "ClampedHit" }
        val ai = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.success("ok")
        }
        val coordinator = NotesCoordinator(repo, recognizer, ai)
        val note = coordinator.createNewNote(
            initialTitle = "M-4 Clamping",
            initialBody = "Untouched body"
        )

        // Undersized dimensions & negative origin:
        // Clamped rect at density = 2.0f -> left = 0f, top = 0f, width = 180 * 2 = 360f, height = 96 * 2 = 192f
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = -20f,
            posY = -10f,
            widthDp = 60f,
            heightDp = 40f
        )

        // Stroke at (300, 50): inside clamped col 2 (240..360), row 0 (0..64),
        // but would have missed unclamped width (60 * 2 = 120f)!
        coordinator.addStroke(wordStroke(300f, 50f))
        val result = coordinator.commitHandwritingPreview(density = 2.0f)
        assertTrue(result.isSuccess)

        // Must land in cell (0, 2) and NOT dump into note body
        val reloaded = repo.getAllAttachmentsSnapshot().single()
        val decoded = CanvasTableData.decode(reloaded.uriOrUrl)
        assertEquals("ClampedHit", decoded.cells[0][2])
        assertEquals("Untouched body", coordinator.uiState.value.body)
        assertEquals("Untouched body", repo.getNoteById(note.id)?.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun movingTableAcrossPages_translatesEnclosedUnconvertedInkStrokes() {
        val density = 2.0f
        val pageStridePx = 884f * density // 1768 px per page
        val page7Index = 6
        val page1Index = 0

        // Table on Page 7 at (120, page7Top + 200), 300dp x 150dp -> 600x300 px
        val tablePosX = 120f
        val tablePosY = page7Index * pageStridePx + 200f
        val tableBounds = CanvasTableGeometry.resolveBoundsPx(
            posX = tablePosX,
            posY = tablePosY,
            widthDp = 300f,
            heightDp = 150f,
            density = density
        )

        val targetPageY = PageTransferHelper.computeTargetPageY(
            currentY = tableBounds.top,
            targetPageIndex = page1Index,
            pageStridePx = pageStridePx,
            itemHeightPx = tableBounds.height,
            bottomMarginPx = 40f * density
        )
        val deltaY = targetPageY - tableBounds.top
        assertTrue("Expected negative deltaY moving from Page 7 to Page 1", deltaY < -5000f)

        val inkEngine = InkEngine()
        // Two unconverted strokes inside the table on Page 7
        val insideStroke1 = wordStroke(tableBounds.left + 100f, tableBounds.top + 60f, baseTime = 1000L)
        val insideStroke2 = wordStroke(tableBounds.left + 450f, tableBounds.top + 220f, baseTime = 2000L)
        // One stroke outside the table on Page 7 (below the table)
        val outsideStroke = wordStroke(tableBounds.left + 100f, tableBounds.bottom + 200f, baseTime = 3000L)

        inkEngine.addStroke(insideStroke1)
        inkEngine.addStroke(insideStroke2)
        inkEngine.addStroke(outsideStroke)

        val enclosedIndices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = inkEngine.strokes,
            left = tableBounds.left,
            top = tableBounds.top,
            right = tableBounds.right,
            bottom = tableBounds.bottom
        )
        assertEquals(setOf(0, 1), enclosedIndices)

        val moved = inkEngine.translateStrokes(enclosedIndices, dx = 0f, dy = deltaY)
        assertTrue(moved)

        val afterStrokes = inkEngine.strokes
        // Enclosed strokes shifted by exact deltaY, X unchanged
        assertEquals(insideStroke1.boundingBox()!!.centerX, afterStrokes[0].boundingBox()!!.centerX, 0.01f)
        assertEquals(insideStroke1.boundingBox()!!.centerY + deltaY, afterStrokes[0].boundingBox()!!.centerY, 0.01f)
        assertEquals(insideStroke2.boundingBox()!!.centerX, afterStrokes[1].boundingBox()!!.centerX, 0.01f)
        assertEquals(insideStroke2.boundingBox()!!.centerY + deltaY, afterStrokes[1].boundingBox()!!.centerY, 0.01f)

        // Outside stroke remained completely untouched
        assertEquals(outsideStroke.boundingBox()!!.centerX, afterStrokes[2].boundingBox()!!.centerX, 0.01f)
        assertEquals(outsideStroke.boundingBox()!!.centerY, afterStrokes[2].boundingBox()!!.centerY, 0.01f)
    }
}

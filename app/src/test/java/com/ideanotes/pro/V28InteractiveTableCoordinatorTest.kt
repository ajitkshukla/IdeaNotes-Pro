package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V28InteractiveTableCoordinatorTest {

    private class FakeAiService : AiAssistantService {
        override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> =
            Result.success("ok")
    }

    private class StubRecognizer(
        private val textResult: String = "CellValue",
        private val cellResults: Map<Pair<Int, Int>, String> = emptyMap()
    ) : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> =
            Result.success(textResult)

        override suspend fun recognizeTableCells(
            table: DetectedTable,
            strokes: List<InkStroke>
        ): Map<Pair<Int, Int>, String> = cellResults
    }

    private fun lineStroke(x1: Float, y1: Float, x2: Float, y2: Float): InkStroke {
        val pts = (0..8).map { i ->
            val t = i / 8f
            InkPoint(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, 1000L + i * 10L)
        }
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    private fun rectStroke(minX: Float, minY: Float, maxX: Float, maxY: Float): InkStroke {
        val pts = listOf(
            InkPoint(minX, minY, 1000L),
            InkPoint((minX + maxX) / 2f, minY, 1010L),
            InkPoint(maxX, minY, 1020L),
            InkPoint(maxX, (minY + maxY) / 2f, 1030L),
            InkPoint(maxX, maxY, 1040L),
            InkPoint((minX + maxX) / 2f, maxY, 1050L),
            InkPoint(minX, maxY, 1060L),
            InkPoint(minX, (minY + maxY) / 2f, 1070L),
            InkPoint(minX, minY, 1080L)
        )
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    private fun wordStroke(cx: Float, cy: Float): InkStroke {
        return InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(cx - 12f, cy - 6f, 2000L),
                InkPoint(cx, cy + 6f, 2010L),
                InkPoint(cx + 12f, cy - 6f, 2020L)
            )
        )
    }

    @Test
    fun polishRejectsMissingRowOrReplacedCellAndPersistsCompleteRawTable() = runTest {
        for (response in listOf(
            "| Task |  |\n| --- | --- |",
            "| Task |  |\n| --- | --- |\n|  | replacement |"
        )) {
            val repo = InMemoryNoteRepository()
            val recognizer = StubRecognizer(cellResults = mapOf((0 to 0) to "Task", (1 to 1) to "Important"))
            val ai = object : AiAssistantService by FakeAiService() {
                override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                    assertTrue(isMarkdownTable)
                    return Result.success(response)
                }
            }
            val editor = NotesCoordinator(repo, recognizer, ai)
            val note = editor.createNewNote(initialTitle = "Preserve rows")
            editor.addStroke(rectStroke(100f, 100f, 460f, 260f))
            editor.addStroke(lineStroke(100f, 180f, 460f, 180f))
            editor.addStroke(lineStroke(280f, 100f, 280f, 260f))
            editor.addStroke(wordStroke(160f, 140f))
            editor.addStroke(wordStroke(400f, 220f))
            val expected = "| Task |  |\n| --- | --- |\n|  | Important |"
            assertEquals(expected, editor.polishAndInsertHandwriting().getOrThrow())
            assertEquals("Inserted 2×2 Markdown table", editor.uiState.value.statusMessage)
            val reopened = NotesCoordinator(repo, recognizer, ai)
            reopened.selectNoteByIdAsync(note.id)
            assertEquals(expected, reopened.uiState.value.body)
            assertTrue(reopened.uiState.value.strokes.isEmpty())
        }
    }

    @Test
    fun initialTableConversionsRetainOutsideAndFailedCellInkAfterReopen() = runTest {
        for (format in listOf("canvas", "markdown", "polish")) {
            val repo = InMemoryNoteRepository()
            val recognizer = StubRecognizer(cellResults = mapOf((0 to 0) to "OK", (0 to 1) to "  "))
            val editor = NotesCoordinator(repo, recognizer, FakeAiService())
            val note = editor.createNewNote(initialTitle = format)
            val outside = wordStroke(50f, 145f)
            val blank = wordStroke(280f, 140f)
            val failed = wordStroke(400f, 140f)
            editor.addStroke(outside)
            editor.addStroke(rectStroke(100f, 100f, 460f, 260f))
            editor.addStroke(lineStroke(100f, 180f, 460f, 180f))
            editor.addStroke(lineStroke(220f, 100f, 220f, 260f))
            editor.addStroke(lineStroke(340f, 100f, 340f, 260f))
            editor.addStroke(wordStroke(160f, 140f))
            editor.addStroke(blank)
            editor.addStroke(failed)
            when (format) {
                "canvas" -> {
                    editor.convertDetectedTableToCanvasTable().getOrThrow()
                    val table = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
                    assertEquals("OK", table.cells[0][0])
                }
                "markdown" -> editor.insertDetectedTableAsMarkdown()
                "polish" -> editor.polishAndInsertHandwriting().getOrThrow()
            }
            val expected = listOf(outside, blank, failed)
            assertEquals(format, expected, editor.uiState.value.strokes)
            val reopened = NotesCoordinator(repo, recognizer, FakeAiService())
            reopened.selectNoteByIdAsync(note.id)
            assertEquals(format, expected.map { it.points }, reopened.uiState.value.strokes.map { it.points })
            if (format != "canvas") assertTrue(format, reopened.uiState.value.body.contains("OK"))
        }
    }

    @Test
    fun editDuringOcrPreservesNewerTableAndInkAfterReopen() = runTest {
        val repo = InMemoryNoteRepository()
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val recognizer = object : HandwritingRecognitionService by StubRecognizer() {
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                started.complete(Unit)
                resume.await()
                return Result.success("old OCR")
            }
        }
        val coordinator = NotesCoordinator(repo, recognizer, FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Race")
        val initial = CanvasTableData.create(2, 3)
        coordinator.addCanvasTable(note.id, initial, 100f, 200f, 300f, 200f)
        val stroke = wordStroke(350f, 350f)
        coordinator.addStroke(stroke)
        val conversion = async {
            coordinator.commitHandwritingPreview(targetStrokeIndices = setOf(0), density = 1f)
        }
        started.await()
        val newer = initial.withCellText(0, 0, "typed while waiting")
        coordinator.updateCanvasTableData(repo.getAllAttachmentsSnapshot().single(), newer)
        resume.complete(Unit)
        assertEquals("", conversion.await().getOrThrow())
        assertEquals(newer, CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl))
        assertEquals(listOf(stroke), coordinator.uiState.value.strokes)
        val reopened = NotesCoordinator(repo, StubRecognizer(), FakeAiService())
        reopened.selectNoteByIdAsync(note.id)
        assertEquals(stroke.points, reopened.uiState.value.strokes.single().points)
    }

    @Test
    fun deletionDuringPolishKeepsInkAndDoesNotResurrectTable() = runTest {
        val repo = InMemoryNoteRepository()
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val ai = object : AiAssistantService by FakeAiService() {
            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                started.complete(Unit)
                resume.await()
                return Result.success("polished")
            }
        }
        val coordinator = NotesCoordinator(repo, StubRecognizer(), ai)
        val note = coordinator.createNewNote(initialTitle = "Race")
        coordinator.addCanvasTable(note.id, CanvasTableData.create(2, 3), 100f, 200f, 300f, 200f)
        val stroke = wordStroke(350f, 350f)
        coordinator.addStroke(stroke)
        val conversion = async { coordinator.polishAndInsertHandwriting() }
        started.await()
        repo.deleteAttachment(repo.getAllAttachmentsSnapshot().single())
        resume.complete(Unit)
        assertEquals("", conversion.await().getOrThrow())
        assertTrue(repo.getAllAttachmentsSnapshot().isEmpty())
        assertEquals(listOf(stroke), coordinator.uiState.value.strokes)
    }

    @Test
    fun repositoryAddAndUpdateCanvasTablePersistsEncodedJsonAndLabel() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, StubRecognizer(), FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Table Test")

        val initial = CanvasTableData.create(2, 3, mapOf((0 to 0) to "H1", (0 to 1) to "H2"))
        coordinator.addCanvasTable(note.id, initial, posX = 60f, posY = 120f, widthDp = 360f, heightDp = 180f)

        val saved = repo.getAllAttachmentsSnapshot().single()
        assertEquals(AttachmentType.TABLE.name, saved.type)
        assertEquals("2×3 Table", saved.label)
        assertEquals(initial, CanvasTableData.decode(saved.uriOrUrl))

        val expanded = initial.addRow().withCellText(2, 0, "Row 3")
        coordinator.updateCanvasTableData(saved, expanded)

        val updated = repo.getAllAttachmentsSnapshot().single()
        assertEquals("3×3 Table", updated.label)
        assertEquals("Row 3", CanvasTableData.decode(updated.uriOrUrl).cells[2][0])
    }

    @Test
    fun doubleTapHandDrawnTableCreatesInteractiveTableWithCellTextsAndClearsStrokes() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = StubRecognizer(
            cellResults = mapOf(
                (0 to 0) to "H1",
                (0 to 1) to "H2",
                (0 to 2) to "H3"
            )
        )
        val coordinator = NotesCoordinator(repo, recognizer, FakeAiService())
        coordinator.createNewNote(initialTitle = "Grid Note", initialBody = "Intro")

        // Draw a 2x3 framed table from (100, 100) to (460, 260) + header strokes inside row 0
        coordinator.addStroke(rectStroke(100f, 100f, 460f, 260f))
        coordinator.addStroke(lineStroke(100f, 180f, 460f, 180f))
        coordinator.addStroke(lineStroke(220f, 100f, 220f, 260f))
        coordinator.addStroke(lineStroke(340f, 100f, 340f, 260f))
        coordinator.addStroke(wordStroke(160f, 140f))
        coordinator.addStroke(wordStroke(280f, 140f))
        coordinator.addStroke(wordStroke(400f, 140f))

        coordinator.refreshHandwritingPreview()
        assertEquals(2, coordinator.uiState.value.detectedTable?.rows)
        assertEquals(3, coordinator.uiState.value.detectedTable?.cols)

        coordinator.commitHandwritingPreview(density = 2f)

        val attachments = repo.getAllAttachmentsSnapshot()
        assertEquals(1, attachments.size)
        val tableAtt = attachments.single()
        assertEquals(AttachmentType.TABLE.name, tableAtt.type)
        assertEquals("2×3 Table", tableAtt.label)
        assertEquals(100f, tableAtt.posX, 1f)
        assertEquals(100f, tableAtt.posY, 1f)
        assertEquals(220f, tableAtt.widthDp, 1f) // (360 / 2) = 180 -> clamped to 220
        assertEquals(120f, tableAtt.heightDp, 1f) // (160 / 2) = 80 -> clamped to 120

        val decoded = CanvasTableData.decode(tableAtt.uriOrUrl)
        assertEquals("H1", decoded.cells[0][0])
        assertEquals("H2", decoded.cells[0][1])
        assertEquals("H3", decoded.cells[0][2])

        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertEquals("Intro", coordinator.uiState.value.body)
        assertEquals("Converted to 2×3 interactive table", coordinator.uiState.value.statusMessage)
    }

    @Test
    fun stylusHandwritingInsideExistingTableCellRoutesToCellAndDoesNotModifyBody() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, StubRecognizer(textResult = "42"), FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Cell Ink", initialBody = "Header text")

        // 2x3 table at (100, 200), size 300dp x 200dp at density=1 -> width 300px (100px/col), height 200px (100px/row)
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 3, mapOf((0 to 0) to "H1")),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 200f
        )

        // Write a stroke centered inside cell (row=1, col=2): x in 300..400, y in 300..400
        coordinator.addStroke(wordStroke(350f, 350f))
        // Write another stroke outside the table (should stay untouched when converting only cluster 0)
        coordinator.addStroke(wordStroke(50f, 50f))

        coordinator.commitHandwritingPreview(targetStrokeIndices = setOf(0), density = 1f)

        // Body must remain unchanged
        assertEquals("Header text", coordinator.uiState.value.body)
        // Only stroke 0 removed; stroke 1 stays
        assertEquals(1, coordinator.uiState.value.strokes.size)
        // Cell (1, 2) updated with "42"
        val updatedTable = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("42", updatedTable.cells[1][2])
        assertEquals("Added to table cell (2, 3)", coordinator.uiState.value.statusMessage)
    }

    @Test
    fun stylusHandwritingOutsideTableStillAppendsToNoteBody() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, StubRecognizer(textResult = "Outside note"), FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Outside Ink", initialBody = "Top")

        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 200f,
            heightDp = 120f
        )

        // Stroke far below the table
        coordinator.addStroke(wordStroke(150f, 500f))
        coordinator.commitHandwritingPreview(targetStrokeIndices = setOf(0), density = 1f)

        assertEquals("Top\nOutside note", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun multiCellHandwritingConvertsEachCellIndependentlyIntoOwnCell() = runTest {
        val repo = InMemoryNoteRepository()
        // Recognizer returns text based on horizontal position of the cell strokes
        val positionAwareRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                val minX = strokes.mapNotNull { it.boundingBox()?.minX }.minOrNull() ?: 0f
                val maxX = strokes.mapNotNull { it.boundingBox()?.maxX }.maxOrNull() ?: 0f
                // If all 3 cells were mistakenly combined into one call, it would return "he she it"
                if (maxX - minX > 120f) return Result.success("he she it")
                val cx = (minX + maxX) * 0.5f
                return Result.success(
                    when {
                        cx < 200f -> "He"
                        cx < 300f -> "she"
                        else -> "it"
                    }
                )
            }
            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, positionAwareRecognizer, FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Multi Cell", initialBody = "Intro")

        // 2x3 table at (100, 200), size 300dp x 120dp at density=1 -> 100px/col, 60px/row
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 120f
        )

        // Write "He" in r1c1 (150, 230), "she" in r1c2 (250, 230), "it" in r1c3 (350, 230)
        coordinator.addStroke(wordStroke(150f, 230f))
        coordinator.addStroke(wordStroke(250f, 230f))
        coordinator.addStroke(wordStroke(350f, 230f))

        // Even if live preview ran a combined pass ("he she it"), commit must bucket per cell!
        coordinator.refreshHandwritingPreview()
        assertEquals("he she it", coordinator.uiState.value.liveHandwritingPreview)

        coordinator.commitHandwritingPreview(density = 1f)

        val updatedTable = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("He", updatedTable.cells[0][0])
        assertEquals("she", updatedTable.cells[0][1])
        assertEquals("it", updatedTable.cells[0][2])
        assertEquals("Intro", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertEquals("Filled 3 table cells", coordinator.uiState.value.statusMessage)
    }

    @Test
    fun clearTableCellAt_clearsOnlyTargetCellAndLeavesOtherCellsIntact() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, StubRecognizer(), FakeAiService())
        val note = coordinator.createNewNote(initialTitle = "Scribble Table", initialBody = "Keep body")

        // 2x3 table at (100, 200), size 300dp x 120dp at density=1 -> 100px/col, 60px/row
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 3,
                cellTexts = mapOf(
                    (0 to 0) to "He",
                    (0 to 1) to "she",
                    (0 to 2) to "it"
                )
            ),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 120f
        )

        // Scribble over r1c2 -> center (250, 230)
        val cleared = coordinator.clearTableCellAt(centerX = 250f, centerY = 230f, density = 1f)
        assertTrue(cleared)
        assertEquals("Cleared table cell (1, 2)", coordinator.uiState.value.statusMessage)

        val afterClear = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single().uriOrUrl)
        assertEquals("He", afterClear.cells[0][0])
        assertEquals("", afterClear.cells[0][1])
        assertEquals("it", afterClear.cells[0][2])
        assertEquals("Keep body", coordinator.uiState.value.body)

        // Scribbling over already-empty cell or outside table returns false
        assertFalse(coordinator.clearTableCellAt(centerX = 250f, centerY = 230f, density = 1f))
        assertFalse(coordinator.clearTableCellAt(centerX = 20f, centerY = 20f, density = 1f))
    }
}

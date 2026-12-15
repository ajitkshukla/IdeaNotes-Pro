package com.ideanotes.pro.audit.unit

import android.content.SharedPreferences
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.cloud.DriveBackupManager
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.CanvasTableHitTest
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.PageTransferHelper
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.DailyNoteHelper
import com.ideanotes.pro.extensions.DataviewEngine
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.formatCountdown
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DataCloudExtensionsAdversarialUnitTest {

    // =========================================================================
    // 1. CanvasTableData, CanvasTableGeometry, CanvasTableHitTest, PageTransferHelper
    // =========================================================================

    @Test
    fun canvasTable_decodeMalformedBlankAndCorruptedJson_fallsBackToDefault2x2() {
        val malformedInputs = listOf(
            "",
            "   \n\t  ",
            "{not valid json",
            "[1, 2, 3]",
            "{}",
            """{"rows": "three", "cols": 2, "cells": [["a", "b"]]}""",
            """{"rows": 2, "cols": 2, "cells": "not-an-array"}"""
        )

        for (raw in malformedInputs) {
            val decoded = CanvasTableData.decode(raw)
            assertEquals("Expected 2 rows for input: $raw", 2, decoded.rows)
            assertEquals("Expected 2 cols for input: $raw", 2, decoded.cols)
            assertEquals(2, decoded.cells.size)
            assertTrue(decoded.cells.all { it.size == 2 && it.all { cell -> cell.isEmpty() } })
        }

        val clampedLow = CanvasTableData.decode("""{"rows": -5, "cols": 0, "cells": []}""")
        assertEquals(CanvasTableData.MIN_ROWS, clampedLow.rows)
        assertEquals(CanvasTableData.MIN_COLS, clampedLow.cols)

        val clampedHigh = CanvasTableData.decode("""{"rows": 999, "cols": 500, "cells": []}""")
        assertEquals(CanvasTableData.MAX_ROWS, clampedHigh.rows)
        assertEquals(CanvasTableData.MAX_COLS, clampedHigh.cols)
    }

    @Test
    fun canvasTable_decodeRaggedRowsAndJsonNullCells_normalizesGridSafely() {
        val raggedWithDims = """
            {
              "rows": 3,
              "cols": 3,
              "cells": [
                ["A", null],
                ["B", "C", "D", "EXTRA"],
                []
              ]
            }
        """.trimIndent()

        val decoded = CanvasTableData.decode(raggedWithDims)
        assertEquals(3, decoded.rows)
        assertEquals(3, decoded.cols)
        assertEquals(listOf("A", "", ""), decoded.cells[0])
        assertEquals(listOf("B", "C", "D"), decoded.cells[1])
        assertEquals(listOf("", "", ""), decoded.cells[2])

        // Without explicit dims, rows/cols are inferred from cells array and row 0 length.
        val raggedNoDims = """{"cells": [["X", "Y"], ["Z"]]}"""
        val inferred = CanvasTableData.decode(raggedNoDims)
        assertEquals(2, inferred.rows)
        assertEquals(2, inferred.cols)
        assertEquals(listOf("X", "Y"), inferred.cells[0])
        assertEquals(listOf("Z", ""), inferred.cells[1])
    }

    @Test
    fun canvasTable_encodeDecodeRoundTrip_preservesUnicodeEmojiQuotesNewlinesAndPipes() {
        val original = CanvasTableData.create(
            rows = 2,
            cols = 3,
            cellTexts = mapOf(
                (0 to 0) to "Header | \"Quoted\" \\ Slash",
                (0 to 1) to "日本語 & हिन्दी 🚀✨",
                (0 to 2) to "",
                (1 to 0) to "Line1\nLine2\r\nLine3",
                (1 to 1) to "a | b | c",
                (1 to 2) to "Tab\tChar & 'single'"
            )
        )

        val encoded = CanvasTableData.encode(original)
        val decoded = CanvasTableData.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun canvasTable_mutationBounds_addRemoveRowColAtMinAndMax_andOutOfBoundsCellOps() {
        val minTable = CanvasTableData.create(0, -3)
        assertEquals(1, minTable.rows)
        assertEquals(1, minTable.cols)
        assertEquals(minTable, minTable.removeRow())
        assertEquals(minTable, minTable.removeCol())

        var growing = minTable
        repeat(CanvasTableData.MAX_ROWS + 5) { growing = growing.addRow() }
        repeat(CanvasTableData.MAX_COLS + 5) { growing = growing.addCol() }
        assertEquals(CanvasTableData.MAX_ROWS, growing.rows)
        assertEquals(CanvasTableData.MAX_COLS, growing.cols)
        assertEquals(CanvasTableData.MAX_ROWS, growing.cells.size)
        assertTrue(growing.cells.all { it.size == CanvasTableData.MAX_COLS })

        val shrunk = growing.removeRow().removeCol()
        assertEquals(CanvasTableData.MAX_ROWS - 1, shrunk.rows)
        assertEquals(CanvasTableData.MAX_COLS - 1, shrunk.cols)

        // Out-of-bounds edits and blank appends must be safe no-ops.
        val t = CanvasTableData.create(2, 2, mapOf((0 to 0) to "Init"))
        assertEquals(t, t.withCellText(-1, 0, "Bad"))
        assertEquals(t, t.withCellText(2, 0, "Bad"))
        assertEquals(t, t.withCellText(0, -1, "Bad"))
        assertEquals(t, t.withCellText(0, 2, "Bad"))
        assertEquals(t, t.appendCellText(5, 5, "Bad"))
        assertEquals(t, t.appendCellText(0, 0, "   \n\t  "))

        val appended = t.appendCellText(0, 0, "  World ").appendCellText(1, 1, "Fresh")
        assertEquals("Init World", appended.cells[0][0])
        assertEquals("Fresh", appended.cells[1][1])
    }

    @Test
    fun canvasTable_toMarkdown_escapesPipesAndNewlines_andHandles1x1() {
        val table = CanvasTableData.create(
            rows = 2,
            cols = 2,
            cellTexts = mapOf(
                (0 to 0) to "  Col | 1  ",
                (0 to 1) to "Col\n2",
                (1 to 0) to "Val\r\nWith | Pipe",
                (1 to 1) to ""
            )
        )
        val expected = """
            | Col \| 1 | Col 2 |
            | --- | --- |
            | Val With \| Pipe |  |
        """.trimIndent()
        assertEquals(expected, table.toMarkdown())

        val single = CanvasTableData.create(1, 1, mapOf((0 to 0) to "Only"))
        assertEquals("| Only |\n| --- |", single.toMarkdown())

        val emptyInvalid = CanvasTableData(rows = 0, cols = 0, cells = emptyList())
        assertEquals("", emptyInvalid.toMarkdown())
    }

    @Test
    fun canvasTable_toMarkdownRaggedCellsAndBareCarriageReturn_andDecodeMaxColsWhenOmitted() {
        val raggedTable = CanvasTableData(
            rows = 3,
            cols = 3,
            cells = listOf(
                listOf("Head\rLine2"),
                listOf("R1C0", "R1C1\rNext", "R1C2")
            )
        )
        val expectedMarkdown = """
            | Head Line2 |  |  |
            | --- | --- | --- |
            | R1C0 | R1C1 Next | R1C2 |
            |  |  |  |
        """.trimIndent()
        assertEquals(expectedMarkdown, raggedTable.toMarkdown())

        // When cols is omitted, decode() must infer max column count across ALL rows, not just row 0.
        val widerLaterRowJson = """{"cells": [["A"], ["B", "C", "D"], ["E", "F"]]}"""
        val decoded = CanvasTableData.decode(widerLaterRowJson)
        assertEquals(3, decoded.rows)
        assertEquals(3, decoded.cols)
        assertEquals(listOf("A", "", ""), decoded.cells[0])
        assertEquals(listOf("B", "C", "D"), decoded.cells[1])
        assertEquals(listOf("E", "F", ""), decoded.cells[2])

        val emptyFirstRowJson = """{"rows": 2, "cells": [[], ["X", "Y", "Z"]]}"""
        val decodedEmptyFirst = CanvasTableData.decode(emptyFirstRowJson)
        assertEquals(2, decodedEmptyFirst.rows)
        assertEquals(3, decodedEmptyFirst.cols)
        assertEquals(listOf("", "", ""), decodedEmptyFirst.cells[0])
        assertEquals(listOf("X", "Y", "Z"), decodedEmptyFirst.cells[1])
    }

    @Test
    fun canvasTableGeometry_resolveBoundsPx_clampsNegativeZeroNaNInfinityAndExtremeDensity() {
        val clamped = CanvasTableGeometry.resolveBoundsPx(
            posX = -50f,
            posY = Float.NaN,
            widthDp = 0f,
            heightDp = -100f,
            density = 0.1f
        )
        assertEquals(0f, clamped.left, 0.001f)
        assertEquals(0f, clamped.top, 0.001f)
        assertEquals(CanvasTableGeometry.MIN_WIDTH_DP * 0.5f, clamped.width, 0.001f)
        assertEquals(CanvasTableGeometry.MIN_HEIGHT_DP * 0.5f, clamped.height, 0.001f)
        assertEquals(clamped.left + clamped.width, clamped.right, 0.001f)
        assertEquals(clamped.top + clamped.height, clamped.bottom, 0.001f)

        val nonFinite = CanvasTableGeometry.resolveBoundsPx(
            posX = Float.POSITIVE_INFINITY,
            posY = Float.NEGATIVE_INFINITY,
            widthDp = Float.NaN,
            heightDp = Float.POSITIVE_INFINITY,
            density = Float.NaN
        )
        assertEquals(0f, nonFinite.left, 0.001f)
        assertEquals(0f, nonFinite.top, 0.001f)
        assertEquals(CanvasTableGeometry.MIN_WIDTH_DP * 1f, nonFinite.width, 0.001f)
        assertEquals(CanvasTableGeometry.MIN_HEIGHT_DP * 1f, nonFinite.height, 0.001f)

        val maxZoom = CanvasTableGeometry.resolveBoundsPx(
            posX = 40f,
            posY = 80f,
            widthDp = 5000f,
            heightDp = 9000f,
            density = 8f
        )
        assertEquals(CanvasTableGeometry.MAX_WIDTH_DP * 8f, maxZoom.width, 0.001f)
        assertEquals(CanvasTableGeometry.MAX_HEIGHT_DP * 8f, maxZoom.height, 0.001f)
    }

    @Test
    fun canvasTableHitTest_findTargetCell_invalidDimensionsNaNAndOutsideBounds() {
        assertNull(CanvasTableHitTest.findTargetCell(50f, 50f, 0f, 0f, 0f, 100f, 2, 2))
        assertNull(CanvasTableHitTest.findTargetCell(50f, 50f, 0f, 0f, -200f, 100f, 2, 2))
        assertNull(CanvasTableHitTest.findTargetCell(50f, 50f, 0f, 0f, 200f, 0f, 2, 2))
        assertNull(CanvasTableHitTest.findTargetCell(50f, 50f, 0f, 0f, 200f, 100f, 0, 2))
        assertNull(CanvasTableHitTest.findTargetCell(50f, 50f, 0f, 0f, 200f, 100f, 2, -1))
        assertNull(CanvasTableHitTest.findTargetCell(Float.NaN, 50f, 0f, 0f, 200f, 100f, 2, 2))
        assertNull(CanvasTableHitTest.findTargetCell(50f, Float.POSITIVE_INFINITY, 0f, 0f, 200f, 100f, 2, 2))

        // Strictly outside table + margin
        assertNull(CanvasTableHitTest.findTargetCell(313f, 50f, 100f, 0f, 200f, 100f, 2, 2, marginPx = 12f))
        // Negative margin treated as 0f -> point at left - 1f is outside
        assertNull(CanvasTableHitTest.findTargetCell(99f, 50f, 100f, 0f, 200f, 100f, 2, 2, marginPx = -20f))
    }

    @Test
    fun canvasTableHitTest_findTargetCell_bordersCornersAndMarginTolerance() {
        // Table at [100..300] x [200..400], 2x2 => each cell is 100x100
        assertEquals(0 to 0, CanvasTableHitTest.findTargetCell(100f, 200f, 100f, 200f, 200f, 200f, 2, 2))
        // Interior border (x=200, y=300) maps to (1, 1) via floor(0.5 * 2)
        assertEquals(1 to 1, CanvasTableHitTest.findTargetCell(200f, 300f, 100f, 200f, 200f, 200f, 2, 2))
        // Bottom-right exact edge clamps to last cell (1, 1)
        assertEquals(1 to 1, CanvasTableHitTest.findTargetCell(300f, 400f, 100f, 200f, 200f, 200f, 2, 2))
        // Inside tolerance margin outside left/top clamps to (0, 0)
        assertEquals(0 to 0, CanvasTableHitTest.findTargetCell(90f, 190f, 100f, 200f, 200f, 200f, 2, 2, marginPx = 12f))
        // Inside tolerance margin outside right/bottom clamps to (1, 1)
        assertEquals(1 to 1, CanvasTableHitTest.findTargetCell(312f, 412f, 100f, 200f, 200f, 200f, 2, 2, marginPx = 12f))
    }

    @Test
    fun canvasTableHitTest_bucketStrokesIntoTableCells_spanningCellsOutsideAndEmptyStrokes() {
        val strokeIn00 = strokeOf(120f to 120f, 140f to 140f)
        // Spans col 0 (x=180) and col 1 (x=240); midpoint x=210 -> cell (0, 1)
        val spanningStroke = strokeOf(180f to 130f, 240f to 150f)
        // Starts inside (150, 150) but extends far outside (600, 150); midpoint x=375 > 312 -> dropped
        val mostlyOutsideStroke = strokeOf(150f to 150f, 600f to 150f)
        val secondStrokeIn00 = strokeOf(110f to 110f, 130f to 130f)
        val emptyStroke = InkStroke(colorArgb = 0xFF000000L, strokeWidth = 4f, points = emptyList())
        val nanStroke = strokeOf(Float.NaN to Float.NaN)

        val buckets = CanvasTableHitTest.bucketStrokesIntoTableCells(
            indexedStrokes = listOf(
                0 to strokeIn00,
                1 to spanningStroke,
                2 to mostlyOutsideStroke,
                3 to secondStrokeIn00,
                4 to emptyStroke,
                5 to nanStroke
            ),
            tableLeftPx = 100f,
            tableTopPx = 100f,
            tableWidthPx = 200f,
            tableHeightPx = 200f,
            rows = 2,
            cols = 2,
            marginPx = 12f
        )

        assertEquals(setOf(0 to 0, 0 to 1), buckets.keys)
        assertEquals(listOf(0, 3), buckets[0 to 0])
        assertEquals(listOf(1), buckets[0 to 1])
    }

    @Test
    fun pageTransferHelper_computeTargetPageYAndPageIndex_adversarialInputs() {
        // Zero/negative/NaN stride returns safeCurrentY
        assertEquals(0f, PageTransferHelper.computeTargetPageY(-50f, 2, 0f), 0.001f)
        assertEquals(120f, PageTransferHelper.computeTargetPageY(120f, 2, -500f), 0.001f)
        assertEquals(0f, PageTransferHelper.computeTargetPageY(Float.NaN, 2, Float.NaN), 0.001f)

        // Normal transfer preserving relative offset
        val movedY = PageTransferHelper.computeTargetPageY(
            currentY = 1200f,
            targetPageIndex = 3,
            pageStridePx = 1000f
        )
        assertEquals(3200f, movedY, 0.001f)

        // Item taller than page clamps localOffset to topMarginPx
        val tallItemY = PageTransferHelper.computeTargetPageY(
            currentY = 950f,
            targetPageIndex = 1,
            pageStridePx = 500f,
            topMarginPx = 56f,
            itemHeightPx = 600f,
            bottomMarginPx = 88f
        )
        assertEquals(556f, tallItemY, 0.001f)

        // computePageIndex edge cases
        assertEquals(0, PageTransferHelper.computePageIndex(500f, 1000f, pageCount = 1))
        assertEquals(0, PageTransferHelper.computePageIndex(-200f, 1000f, pageCount = 5))
        assertEquals(0, PageTransferHelper.computePageIndex(Float.NaN, 1000f, pageCount = 5))
        assertEquals(0, PageTransferHelper.computePageIndex(500f, 0f, pageCount = 5))
        assertEquals(4, PageTransferHelper.computePageIndex(99999f, 1000f, pageCount = 5))
        assertEquals(2, PageTransferHelper.computePageIndex(2000f, 1000f, pageCount = 5))
    }

    // =========================================================================
    // 2. NoteEntity, AttachmentEntity, InMemoryNoteRepository
    // =========================================================================

    @Test
    fun paperTemplate_fromName_caseInsensitiveTrimmedAndUnknownFallback() {
        assertEquals(PaperTemplate.DARK, PaperTemplate.fromName("  dark  "))
        assertEquals(PaperTemplate.CORNELL, PaperTemplate.fromName("CoRnElL"))
        assertEquals(PaperTemplate.DOTS, PaperTemplate.fromName("DOTS"))
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName(""))
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName("HEXAGONAL_UNKNOWN"))
    }

    @Test
    fun inMemoryNoteRepository_foreignKeyCascadeDeleteAndSorting() = runTest {
        val repo = InMemoryNoteRepository()

        val idOld = repo.insertNote(NoteEntity(title = "Old", updatedAt = 100L, isPinned = false))
        val idNew = repo.insertNote(NoteEntity(title = "New", updatedAt = 200L, isPinned = false))
        val idPinned = repo.insertNote(NoteEntity(title = "Pinned", updatedAt = 50L, isPinned = true))

        val ordered = repo.observeAllNotes().first()
        assertEquals(listOf(idPinned, idNew, idOld), ordered.map { it.id })

        // Foreign key enforcement on missing noteId
        try {
            repo.insertAttachment(
                AttachmentEntity(noteId = 9999L, type = AttachmentType.LINK.name, uriOrUrl = "https://a.com", label = "Bad")
            )
            fail("Expected IllegalArgumentException for missing foreign key noteId")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        val attId = repo.insertAttachment(
            AttachmentEntity(noteId = idOld, type = AttachmentType.IMAGE.name, uriOrUrl = "content://img/1", label = "Photo")
        )
        assertEquals(1, repo.observeAttachments(idOld).first().size)

        // Deleting parent note must cascade delete its attachments
        repo.deleteNote(repo.getNoteById(idOld)!!)
        assertNull(repo.getNoteById(idOld))
        assertTrue(repo.observeAttachments(idOld).first().isEmpty())
        assertTrue(repo.getAllAttachmentsSnapshot().none { it.id == attId })
    }

    @Test
    fun inMemoryNoteRepository_canvasTableHelpersAndGeometryUpdates() = runTest {
        val repo = InMemoryNoteRepository()
        val noteId = repo.insertNote(NoteEntity(title = "Board"))

        val initialTable = CanvasTableData.create(2, 3, mapOf((0 to 0) to "Task"))
        val tableAttId = repo.addCanvasTable(
            noteId = noteId,
            tableData = initialTable,
            posX = 12f,
            posY = 34f,
            widthDp = 360f,
            heightDp = 180f
        )

        val stored = repo.observeAttachments(noteId).first().single { it.id == tableAttId }
        assertEquals(AttachmentType.TABLE.name, stored.type)
        assertEquals("2×3 Table", stored.label)
        assertEquals(initialTable, CanvasTableData.decode(stored.uriOrUrl))

        val updatedTable = initialTable.addRow().withCellText(2, 0, "Added")
        repo.updateCanvasTableData(stored, updatedTable)
        repo.updateAttachmentGeometry(tableAttId, posX = 99f, posY = 88f, widthDp = 420f, heightDp = 260f)

        val refreshed = repo.observeAttachments(noteId).first().single { it.id == tableAttId }
        assertEquals("3×3 Table", refreshed.label)
        assertEquals(updatedTable, CanvasTableData.decode(refreshed.uriOrUrl))
        assertEquals(99f, refreshed.posX, 0.001f)
        assertEquals(88f, refreshed.posY, 0.001f)
        assertEquals(420f, refreshed.widthDp, 0.001f)
        assertEquals(260f, refreshed.heightDp, 0.001f)

        // Updating non-existent attachment ID must be a safe no-op
        repo.updateAttachmentGeometry(99999L, 1f, 2f, 3f, 4f)
        repo.updateAttachmentContent(99999L, "x", "y")
    }

    @Test
    fun inMemoryNoteRepository_restoreSnapshot_restoresMultipleNotesAndRejectsOrphanAttachments() = runTest {
        val repo = InMemoryNoteRepository()
        val notes = listOf(
            NoteEntity(id = 10L, title = "N1", folder = "Work"),
            NoteEntity(id = 20L, title = "N2", folder = "Daily", isPaged = true)
        )
        val attachments = listOf(
            AttachmentEntity(id = 100L, noteId = 10L, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "Hello", label = "Box"),
            AttachmentEntity(id = 200L, noteId = 20L, type = AttachmentType.TABLE.name, uriOrUrl = CanvasTableData.encode(CanvasTableData.create(2, 2)), label = "2×2 Table")
        )

        repo.restoreSnapshot(notes, attachments)
        assertEquals(2, repo.getAllNotesSnapshot().size)
        assertEquals(2, repo.getAllAttachmentsSnapshot().size)

        // Orphan attachment in snapshot must fail FK constraint
        val orphanRepo = InMemoryNoteRepository()
        try {
            orphanRepo.restoreSnapshot(
                notes = listOf(NoteEntity(id = 1L, title = "Only")),
                attachments = listOf(
                    AttachmentEntity(id = 5L, noteId = 999L, type = AttachmentType.LINK.name, uriOrUrl = "https://x", label = "Orphan")
                )
            )
            fail("Expected IllegalArgumentException for orphan attachment in restoreSnapshot")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    // =========================================================================
    // 3. BackupCodec, AppSettingsStore, DriveBackupManager
    // =========================================================================

    @Test
    fun backupCodec_roundTrip_multipleFoldersMultiPageAndAllAttachmentTypes() {
        val tableJson = CanvasTableData.encode(
            CanvasTableData.create(2, 2, mapOf((0 to 0) to "A | B", (1 to 1) to "Emoji 🎉"))
        )
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Physics — Quantum \"Quotes\" & \\Slashes\\ 🚀",
                body = "Line 1\nLine 2\tTabbed\n日本語\n- [ ] Task",
                inkStrokesJson = """{"v":1,"strokes":[{"c":4279901214,"w":4.5,"h":false,"pts":[{"x":10.5,"y":20.5,"t":1000,"p":0.5}]}]}""",
                updatedAt = 1_700_000_001L,
                folder = "STEM / Physics",
                isPinned = true,
                paperTemplate = PaperTemplate.CORNELL.name,
                isPaged = true
            ),
            NoteEntity(
                id = 2L,
                title = "2026-12-12",
                body = "Daily log",
                inkStrokesJson = "[]",
                updatedAt = 1_700_000_002L,
                folder = "Daily",
                isPinned = false,
                paperTemplate = PaperTemplate.DARK.name,
                isPaged = false
            )
        )
        val attachments = listOf(
            AttachmentEntity(
                id = 11L, noteId = 1L, type = AttachmentType.TABLE.name,
                uriOrUrl = tableJson, label = "2×2 Table", createdAt = 100L,
                posX = 24f, posY = 48f, widthDp = 380f, heightDp = 220f
            ),
            AttachmentEntity(
                id = 12L, noteId = 1L, type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://media/img/42", label = "Diagram", createdAt = 200L,
                posX = 10f, posY = 300f, widthDp = 400f, heightDp = 250f,
                cropLeft = 0.1f, cropTop = 0.2f, cropRight = 0.9f, cropBottom = 0.8f
            ),
            AttachmentEntity(
                id = 13L, noteId = 1L, type = AttachmentType.TEXT_BOX.name,
                uriOrUrl = "Sticky note\nwith newline", label = "Callout", createdAt = 300L
            ),
            AttachmentEntity(
                id = 14L, noteId = 2L, type = "PDF",
                uriOrUrl = "content://docs/lecture.pdf", label = "Lecture.pdf", createdAt = 400L
            )
        )

        val encoded = BackupCodec.encode(notes, attachments, exportedAt = 1_700_000_999L)
        val decoded = BackupCodec.decode(encoded)

        assertEquals(BackupCodec.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(1_700_000_999L, decoded.exportedAt)
        assertEquals(notes, decoded.notes)
        assertEquals(attachments, decoded.attachments)

        val meta = BackupCodec.inspect(encoded).getOrThrow()
        assertEquals(2, meta.noteCount)
        assertEquals(4, meta.attachmentCount)
        assertTrue(meta.checksumVerified)
    }

    @Test
    fun backupCodec_corruptedTruncatedAndUnsupportedSchema_throwsBackupCodecException() {
        val badPayloads = listOf(
            "",
            "   ",
            """{"schemaVersion": 1, "notes": [""",
            """{"schemaVersion": 99, "notes": []}""",
            """{"schemaVersion": 0, "notes": []}""",
            """{"notes": []}""",
            """{"schemaVersion": 1}""",
            """{"schemaVersion": 1, "notes": ["not-an-object"]}""",
            """{"schemaVersion": 1, "notes": [], "attachments": [12345]}"""
        )

        for (raw in badPayloads) {
            try {
                BackupCodec.decode(raw)
                fail("Expected BackupCodecException for payload: $raw")
            } catch (_: BackupCodecException) {
                // Expected
            }
            assertTrue("inspect() should fail for payload: $raw", BackupCodec.inspect(raw).isFailure)
        }
    }

    @Test
    fun backupCodec_checksumTamperingDetection_andInspectMetadata() {
        val notes = listOf(NoteEntity(id = 1L, title = "Original", body = "Secret", updatedAt = 500L))
        val encoded = BackupCodec.encode(notes, emptyList(), exportedAt = 1000L)

        val tampered = encoded.replace("\"Secret\"", "\"Altered\"")
        try {
            BackupCodec.decode(tampered)
            fail("Expected BackupCodecException on checksum mismatch")
        } catch (e: BackupCodecException) {
            assertTrue(e.message.orEmpty().contains("checksum", ignoreCase = true))
        }
        assertTrue(BackupCodec.inspect(tampered).isFailure)
    }

    @Test
    fun backupCodec_forwardAndBackwardCompatibility_unknownAndMissingOptionalFields() {
        val compatJson = """
            {
              "app": "IdeaNotesPro",
              "schemaVersion": 1,
              "exportedAt": 42000,
              "futureTopLevelFlag": true,
              "notes": [
                {
                  "id": 7,
                  "title": "Minimal Note",
                  "unknownFutureField": {"nested": [1, 2, 3]}
                }
              ]
            }
        """.trimIndent()

        val payload = BackupCodec.decode(compatJson)
        assertEquals(1, payload.notes.size)
        val note = payload.notes.single()
        assertEquals(7L, note.id)
        assertEquals("Minimal Note", note.title)
        assertEquals("", note.body)
        assertEquals("[]", note.inkStrokesJson)
        assertEquals("General", note.folder)
        assertFalse(note.isPinned)
        assertEquals(PaperTemplate.RULED.name, note.paperTemplate)
        assertFalse(note.isPaged)
        assertTrue(payload.attachments.isEmpty())

        val meta = BackupCodec.inspect(compatJson).getOrThrow()
        assertFalse(meta.checksumVerified)
        assertEquals(1, meta.noteCount)
        assertEquals(0, meta.attachmentCount)
    }

    @Test
    fun backupCodec_encodeNonFiniteAttachmentGeometry_sanitizesAndRoundTripsFiniteDefaults() {
        val note = NoteEntity(id = 1L, title = "NaN Test")
        val badAttachment = AttachmentEntity(
            id = 1L,
            noteId = 1L,
            type = AttachmentType.IMAGE.name,
            uriOrUrl = "content://img/1",
            label = "Img",
            posX = Float.NaN,
            posY = Float.POSITIVE_INFINITY,
            widthDp = Float.NEGATIVE_INFINITY,
            heightDp = Float.NaN,
            cropLeft = Float.NaN,
            cropTop = Float.POSITIVE_INFINITY,
            cropRight = Float.NEGATIVE_INFINITY,
            cropBottom = Float.NaN
        )

        val encoded = BackupCodec.encode(listOf(note), listOf(badAttachment), exportedAt = 1000L)
        val decoded = BackupCodec.decode(encoded)
        val restored = decoded.attachments.single()

        assertEquals(-1f, restored.posX, 1e-4f)
        assertEquals(-1f, restored.posY, 1e-4f)
        assertEquals(320f, restored.widthDp, 1e-4f)
        assertEquals(240f, restored.heightDp, 1e-4f)
        assertEquals(0f, restored.cropLeft, 1e-4f)
        assertEquals(0f, restored.cropTop, 1e-4f)
        assertEquals(1f, restored.cropRight, 1e-4f)
        assertEquals(1f, restored.cropBottom, 1e-4f)
        assertTrue(BackupCodec.inspect(encoded).getOrThrow().checksumVerified)
    }

    @Test
    fun backupCodec_computeChecksum_detectsTamperingInMetadataAndAttachmentGeometry() {
        val baseNote = NoteEntity(
            id = 1L,
            title = "Spec",
            body = "Body",
            updatedAt = 500L,
            folder = "Work",
            isPinned = false,
            paperTemplate = PaperTemplate.RULED.name,
            isPaged = false
        )
        val baseAttachment = AttachmentEntity(
            id = 10L,
            noteId = 1L,
            type = AttachmentType.IMAGE.name,
            uriOrUrl = "content://img/10",
            label = "Figure",
            createdAt = 600L,
            posX = 24f,
            posY = 48f,
            widthDp = 320f,
            heightDp = 240f
        )

        val baseChecksum = BackupCodec.computeChecksum(listOf(baseNote), listOf(baseAttachment))

        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote.copy(folder = "Personal")), listOf(baseAttachment))
        )
        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote.copy(isPinned = true)), listOf(baseAttachment))
        )
        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote.copy(paperTemplate = PaperTemplate.DOTS.name)), listOf(baseAttachment))
        )
        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote.copy(isPaged = true)), listOf(baseAttachment))
        )
        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote), listOf(baseAttachment.copy(posX = 128f)))
        )
        assertNotEquals(
            baseChecksum,
            BackupCodec.computeChecksum(listOf(baseNote), listOf(baseAttachment.copy(widthDp = 480f)))
        )

        // End-to-end decode rejects tampered folder in serialized backup JSON
        val encoded = BackupCodec.encode(listOf(baseNote), listOf(baseAttachment), exportedAt = 1000L)
        val tamperedFolderJson = encoded.replace("\"Work\"", "\"Tampered\"")
        try {
            BackupCodec.decode(tamperedFolderJson)
            fail("Expected BackupCodecException when folder is tampered in JSON")
        } catch (e: BackupCodecException) {
            assertTrue(e.message.orEmpty().contains("checksum", ignoreCase = true))
        }
    }

    @Test
    fun appSettingsStore_apiKeyFallbackModelBackendAndBackupRecording() {
        val prefs = FakeSharedPreferences()
        val store = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "  build-key-123  ")

        assertEquals("build-key-123", store.getGeminiApiKey())
        assertTrue(store.settings.value.hasApiKey)
        assertFalse(store.settings.value.isCustomApiKey)
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals(AppSettingsStore.DEFAULT_GEMINI_MODEL, store.getPreferredModel())
        assertEquals(AiBackendMode.GEMINI_CLOUD, store.getAiBackendMode())
        assertNull(store.getActiveLocalModelId())

        store.setGeminiApiKey("  user-key-999  ")
        assertEquals("user-key-999", store.getGeminiApiKey())
        assertTrue(store.settings.value.isCustomApiKey)

        store.setGeminiApiKey("   ")
        assertEquals("build-key-123", store.getGeminiApiKey())
        assertFalse(store.settings.value.isCustomApiKey)

        store.setPreferredModel("   ")
        assertEquals(AppSettingsStore.DEFAULT_GEMINI_MODEL, store.getPreferredModel())
        store.setPreferredModel(" gemini-2.5-pro ")
        assertEquals("gemini-2.5-pro", store.getPreferredModel())

        store.setAiBackendMode(AiBackendMode.LOCAL_ON_DEVICE)
        assertEquals(AiBackendMode.LOCAL_ON_DEVICE, store.getAiBackendMode())
        store.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        assertEquals(AiBackendMode.GEMINI_CLOUD, store.getAiBackendMode())
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("unknown_mode"))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(null))

        store.setActiveLocalModelId("  gemma-3-1b  ")
        assertEquals("gemma-3-1b", store.getActiveLocalModelId())
        store.setActiveLocalModelId("   ")
        assertNull(store.getActiveLocalModelId())

        store.recordBackup("content://drive/backup.json", timestampMillis = 123456789L)
        assertEquals(123456789L, store.settings.value.lastBackupAtMillis)
        assertEquals("content://drive/backup.json", store.settings.value.lastBackupUri)

        store.recordBackup("   ", timestampMillis = 223456789L)
        assertEquals(223456789L, store.settings.value.lastBackupAtMillis)
        assertNull(store.settings.value.lastBackupUri)

        assertFalse(AppSettings(geminiApiKey = "   ").hasApiKey)
    }

    @Test
    fun driveBackupManager_suggestedBackupFilenameAndMimeTypes() {
        val ts = 1_765_555_200_000L
        val expectedStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
        val filename = DriveBackupManager.suggestedBackupFilename(ts)

        assertEquals("IdeaNotesPro_Backup_$expectedStamp.json", filename)
        assertTrue(Regex("""^IdeaNotesPro_Backup_\d{4}-\d{2}-\d{2}\.json$""").matches(filename))
        assertEquals("application/json", DriveBackupManager.BACKUP_MIME_TYPE)
        assertTrue("application/json" in DriveBackupManager.RESTORE_MIME_TYPES)
    }

    // =========================================================================
    // 4. ExtensionModels, ExtensionEngines, Pomodoro helpers
    // =========================================================================

    @Test
    fun extensionPackCodec_roundTripAndAdversarialDecoding() {
        val starter = ExtensionPackCodec.starterStudyPack()
        val encoded = ExtensionPackCodec.encodePack(starter)
        val decoded = ExtensionPackCodec.decodePack(encoded).getOrThrow()
        assertEquals(starter, decoded)

        assertEquals(CoreExtensionId.values().size, CoreExtensionId.defaultEnabledIds().size)
        assertEquals(CoreExtensionId.DAILY_NOTES, CoreExtensionId.fromId("daily_notes"))
        assertNull(CoreExtensionId.fromId("DAILY_NOTES"))
        assertNull(CoreExtensionId.fromId("nonexistent"))

        val builtIns = ExtensionPackCodec.builtInTemplates()
        assertTrue(builtIns.size >= 4)
        assertEquals(builtIns.size, builtIns.map { it.id }.toSet().size)
        assertTrue(builtIns.all { it.slashCommand.startsWith("/") && it.body.isNotBlank() })

        assertTrue(ExtensionPackCodec.decodePack("").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("{bad").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("""{"name": "   "}""").isFailure)

        val minimalPackJson = """
            {
              "name": "🚀✨",
              "enabled": null,
              "templates": [
                {"name": "Quick Todo", "slashCommand": "todo", "body": "- [ ] {{title}}"},
                {"name": "Missing Slash", "body": "Body"},
                {"name": "   ", "body": "Ignored"},
                {"name": "Blank Body", "body": "   "}
              ],
              "aiActions": [
                {"label": "Summarize", "prompt": "Summarize this"},
                {"label": " ", "prompt": "Ignored"}
              ]
            }
        """.trimIndent()
        val parsed = ExtensionPackCodec.decodePack(minimalPackJson).getOrThrow()
        assertEquals("pack_custom", parsed.id)
        assertEquals("1.0", parsed.version)
        assertTrue(parsed.enabled)
        assertEquals(2, parsed.templates.size)
        assertEquals("/todo", parsed.templates[0].slashCommand)
        assertEquals("/missing_slash", parsed.templates[1].slashCommand)
        assertEquals(1, parsed.aiActions.size)

        val mixedArray = """
            [
              {"name": "Valid Pack", "templates": [], "aiActions": []},
              {"name": ""},
              "not-an-object"
            ]
        """.trimIndent()
        val packs = ExtensionPackCodec.decodePacks(mixedArray)
        assertEquals(1, packs.size)
        assertEquals("Valid Pack", packs[0].name)
        assertTrue(ExtensionPackCodec.decodePacks("not-a-json-array").isEmpty())
    }

    @Test
    fun templateEngine_renderAndTrailingSlashCommand_boundariesAndFalsePositives() {
        val rendered = TemplateEngine.render(
            templateBody = "# {{title}} ({{folder}}) on {{date}} at {{time}}",
            noteTitle = "Sprint Plan",
            folder = "Work",
            dateStr = "2026-12-12",
            timeStr = "09:30"
        )
        assertEquals("# Sprint Plan (Work) on 2026-12-12 at 09:30", rendered)

        val templates = listOf(
            CustomTemplateExtension("t1", "Short", "/exam", "SHORT:{{title}}"),
            CustomTemplateExtension("t2", "Long", "/exam-review", "LONG:{{date}}"),
            CustomTemplateExtension("t3", "NoSlash", "todo", "- [ ] {{title}}")
        )

        // Longest command takes precedence (/exam-review beats /exam)
        assertEquals(
            "Notes:\nLONG:2026-12-12",
            TemplateEngine.expandTrailingSlashCommand(
                body = "Notes:\n/exam-review",
                templates = templates,
                noteTitle = "Bio",
                folder = "School",
                dateStr = "2026-12-12",
                timeStr = "10:00"
            )
        )

        // Start-of-body, case-insensitive, and auto-prefixed slashCommand
        assertEquals(
            "- [ ] Bio",
            TemplateEngine.expandTrailingSlashCommand(
                body = "/TODO",
                templates = templates,
                noteTitle = "Bio",
                folder = "School",
                dateStr = "2026-12-12",
                timeStr = "10:00"
            )
        )

        // False positives that MUST NOT trigger
        val nonTriggers = listOf(
            "Visit http://example.com/exam",
            "Read https://site.org/todo",
            "Options: pass/exam",
            "and/or",
            "Unknown /table",
            "/todo ",
            ""
        )
        for (input in nonTriggers) {
            assertNull(
                "Expected no slash expansion for: $input",
                TemplateEngine.expandTrailingSlashCommand(input, templates, "T", "F", "2026-12-12", "10:00")
            )
        }
    }

    @Test
    fun templateEngine_render_doesNotDoubleExpandPlaceholdersInsideNoteTitleOrFolder() {
        val rendered = TemplateEngine.render(
            templateBody = "Title={{title}} | Folder={{folder}} | Date={{date}}",
            noteTitle = "Meeting {{date}} {{time}}",
            folder = "Logs/{{date}}/{{title}}",
            dateStr = "2026-12-12",
            timeStr = "14:30"
        )
        assertEquals(
            "Title=Meeting {{date}} {{time}} | Folder=Logs/{{date}}/{{title}} | Date=2026-12-12",
            rendered
        )
    }

    @Test
    fun flashcardEngine_extractCards_formatsEdgeCasesAndBlankFiltering() {
        val note = NoteEntity(
            id = 42L,
            title = "",
            body = """
                Mitochondria :: Powerhouse of the cell
                - [ ] Q: What is HTTP? :: A: Hypertext Transfer Protocol
                ☐ q: Ratio :: a: 16::9 aspect ratio
                * Bullet term :: Bullet definition
                :: Missing front
                Missing back ::   
                Q: :: A:
                Normal line without separator
            """.trimIndent()
        )

        val cards = FlashcardEngine.extractCardsFromNote(note)
        assertEquals(4, cards.size)

        assertEquals("42_0", cards[0].id)
        assertEquals("Untitled", cards[0].sourceNoteTitle)
        assertEquals("Mitochondria", cards[0].front)
        assertEquals("Powerhouse of the cell", cards[0].back)

        assertEquals("What is HTTP?", cards[1].front)
        assertEquals("Hypertext Transfer Protocol", cards[1].back)

        assertEquals("Ratio", cards[2].front)
        assertEquals("16::9 aspect ratio", cards[2].back)

        assertEquals("Bullet term", cards[3].front)
        assertEquals("Bullet definition", cards[3].back)
    }

    @Test
    fun flashcardEngine_sm2Review_fullProgressionAndFloorBounds() {
        var state = Sm2State()

        state = FlashcardEngine.review(state, RecallRating.GOOD)
        assertEquals(1, state.repetitions)
        assertEquals(1, state.intervalDays)
        assertEquals(2.5, state.easeFactor, 0.0001)

        state = FlashcardEngine.review(state, RecallRating.GOOD)
        assertEquals(2, state.repetitions)
        assertEquals(6, state.intervalDays)

        state = FlashcardEngine.review(state, RecallRating.GOOD)
        assertEquals(3, state.repetitions)
        assertEquals(15, state.intervalDays)

        val easyFirst = FlashcardEngine.review(Sm2State(), RecallRating.EASY)
        assertEquals(1, easyFirst.repetitions)
        assertEquals(4, easyFirst.intervalDays)
        assertEquals(2.6, easyFirst.easeFactor, 0.0001)

        val hardSecond = FlashcardEngine.review(Sm2State(repetitions = 1, intervalDays = 1, easeFactor = 2.5), RecallRating.HARD)
        assertEquals(2, hardSecond.repetitions)
        assertEquals(5, hardSecond.intervalDays)
        assertEquals(2.36, hardSecond.easeFactor, 0.0001)

        var failing = state
        repeat(20) { failing = FlashcardEngine.review(failing, RecallRating.AGAIN) }
        assertEquals(0, failing.repetitions)
        assertEquals(1, failing.intervalDays)
        assertEquals(1.3, failing.easeFactor, 0.0001)
    }

    @Test
    fun flashcardEngine_review_guardsNonFiniteEaseFactorAndNegativeRepetitions() {
        val corrupted = Sm2State(repetitions = -5, intervalDays = -10, easeFactor = Double.NaN)

        val good = FlashcardEngine.review(corrupted, RecallRating.GOOD)
        assertEquals(1, good.repetitions)
        assertEquals(1, good.intervalDays)
        assertTrue(good.easeFactor.isFinite())
        assertEquals(2.5, good.easeFactor, 0.0001)

        val again = FlashcardEngine.review(corrupted, RecallRating.AGAIN)
        assertEquals(0, again.repetitions)
        assertEquals(1, again.intervalDays)
        assertTrue(again.easeFactor.isFinite())
        assertEquals(2.3, again.easeFactor, 0.0001)

        val infState = Sm2State(repetitions = -2, intervalDays = 0, easeFactor = Double.POSITIVE_INFINITY)
        val easy = FlashcardEngine.review(infState, RecallRating.EASY)
        assertEquals(1, easy.repetitions)
        assertEquals(4, easy.intervalDays)
        assertTrue(easy.easeFactor.isFinite())
        assertEquals(2.6, easy.easeFactor, 0.0001)
    }

    @Test
    fun dataviewEngine_buildSummary_tasksFoldersTagsAndWordCounts() {
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Sprint #Work",
                body = """
                    - [ ] Ship v2.8.3 #release
                    ☐ Verify backup #work
                    - [x] Run unit tests
                    - [X] Merge PR
                    ☑ Tag release
                    - [ ]   
                    - [x]   
                """.trimIndent(),
                folder = "Engineering",
                isPinned = true
            ),
            NoteEntity(
                id = 2L,
                title = "",
                body = "Just notes #work #alpha",
                folder = "   ",
                isPinned = false
            )
        )

        val summary = DataviewEngine.buildSummary(notes)
        assertEquals(2, summary.totalNotes)
        assertEquals(1, summary.pinnedNotes)
        assertEquals(2, summary.openTasks.size)
        assertEquals(3, summary.completedTasksCount)
        assertEquals("Ship v2.8.3 #release", summary.openTasks[0].text)
        assertEquals("Verify backup #work", summary.openTasks[1].text)
        assertEquals(mapOf("Engineering" to 1, "General" to 1), summary.notesByFolder)
        assertEquals(listOf("Engineering", "General"), summary.notesByFolder.keys.toList())
        assertEquals(2, summary.tagCounts["#work"])
        assertEquals(1, summary.tagCounts["#release"])
        assertEquals(1, summary.tagCounts["#alpha"])
        assertTrue(summary.totalWords > 10)
    }

    @Test
    fun dailyNoteHelper_formatDateTitleAndBuildDailyNoteBody() {
        val ts = 1_765_555_200_000L
        val dateStr = DailyNoteHelper.formatDateTitle(ts)
        val expected = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
        assertEquals(expected, dateStr)

        val body = DailyNoteHelper.buildDailyNoteBody(dateStr)
        assertTrue(body.contains("# Daily Note — $dateStr"))
        assertTrue(body.contains("## Top Priorities"))
        assertTrue(body.contains("#daily"))

        val dailyNote = NoteEntity(id = 9L, title = dateStr, body = body, folder = "Daily")
        val summary = DataviewEngine.buildSummary(listOf(dailyNote))
        assertTrue(summary.openTasks.isEmpty())
        assertEquals(0, summary.completedTasksCount)
        assertEquals(1, summary.tagCounts["#daily"])
    }

    @Test
    fun pomodoroHelpers_formatCountdownAndModes_boundaryValues() {
        assertEquals(25, PomodoroMode.CLASSIC.focusMinutes)
        assertEquals(5, PomodoroMode.CLASSIC.breakMinutes)
        assertEquals(50, PomodoroMode.DEEP.focusMinutes)
        assertEquals(10, PomodoroMode.DEEP.breakMinutes)

        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:00", formatCountdown(-1))
        assertEquals("00:00", formatCountdown(Int.MIN_VALUE))
        assertEquals("00:09", formatCountdown(9))
        assertEquals("00:59", formatCountdown(59))
        assertEquals("01:00", formatCountdown(60))
        assertEquals("25:00", formatCountdown(25 * 60))
        assertEquals("61:01", formatCountdown(3661))
    }

    // =========================================================================
    // Test helpers
    // =========================================================================

    private fun strokeOf(vararg coords: Pair<Float, Float>): InkStroke {
        val points = coords.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = 1000L + idx * 10L, pressure = 0.5f)
        }
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = points)
    }

    private class FakeSharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            if (key != null && data.containsKey(key)) data[key] as? String else defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            if (key != null && data.containsKey(key)) (data[key] as? Set<String>)?.toMutableSet() else defValues

        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = key != null && data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = value }
                return this
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = values?.toSet() }
                return this
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = value }
                return this
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = value }
                return this
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = value }
                return this
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                if (key != null) { removals.remove(key); pending[key] = value }
                return this
            }

            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) { pending.remove(key); removals.add(key) }
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearAll = true
                pending.clear()
                removals.clear()
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                for (k in removals) data.remove(k)
                for ((k, v) in pending) {
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }
}

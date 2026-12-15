package com.ideanotes.pro

import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V22LassoAndPagedTest {

    private fun squarePolygon(minX: Float, minY: Float, maxX: Float, maxY: Float): List<InkPoint> = listOf(
        InkPoint(minX, minY, 1L),
        InkPoint(maxX, minY, 2L),
        InkPoint(maxX, maxY, 3L),
        InkPoint(minX, maxY, 4L)
    )

    private fun strokeAt(
        points: List<Pair<Float, Float>>,
        colorArgb: Long = 0xFF1A1C1EL,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = 6f,
        isHighlighter = isHighlighter,
        points = points.mapIndexed { idx, (x, y) -> InkPoint(x, y, 1000L + idx * 10L) },
        isShape = isShape,
        isDrawing = isDrawing
    )

    // --- LassoSelectionHelper.computeLassoBounds ---

    @Test
    fun computeLassoBounds_returnsPolygonBoundsOrNullForFewerThanThreePoints() {
        assertNull(LassoSelectionHelper.computeLassoBounds(emptyList()))
        assertNull(LassoSelectionHelper.computeLassoBounds(listOf(InkPoint(10f, 20f, 1L))))
        assertNull(
            LassoSelectionHelper.computeLassoBounds(
                listOf(InkPoint(10f, 20f, 1L), InkPoint(50f, 60f, 2L))
            )
        )

        val polygon = listOf(
            InkPoint(25f, 40f, 1L),
            InkPoint(140f, 15f, 2L),
            InkPoint(110f, 180f, 3L),
            InkPoint(10f, 95f, 4L)
        )
        val bounds = LassoSelectionHelper.computeLassoBounds(polygon)
        assertNotNull(bounds)
        assertEquals(InkBounds(10f, 15f, 140f, 180f), bounds)
    }

    // --- LassoSelectionHelper.isPointInPolygon ---

    @Test
    fun isPointInPolygon_insideOutsideAndDegenerate() {
        val square = squarePolygon(0f, 0f, 100f, 100f)
        assertTrue(LassoSelectionHelper.isPointInPolygon(50f, 50f, square))
        assertTrue(LassoSelectionHelper.isPointInPolygon(1f, 99f, square))
        assertFalse(LassoSelectionHelper.isPointInPolygon(-5f, 50f, square))
        assertFalse(LassoSelectionHelper.isPointInPolygon(120f, 50f, square))
        assertFalse(LassoSelectionHelper.isPointInPolygon(50f, 150f, square))

        // Fewer than 3 points must always return false
        assertFalse(LassoSelectionHelper.isPointInPolygon(50f, 50f, emptyList()))
        assertFalse(LassoSelectionHelper.isPointInPolygon(50f, 50f, listOf(InkPoint(0f, 0f, 1L))))
        assertFalse(
            LassoSelectionHelper.isPointInPolygon(
                50f,
                50f,
                listOf(InkPoint(0f, 0f, 1L), InkPoint(100f, 100f, 2L))
            )
        )
    }

    // --- LassoSelectionHelper.findCharRangeInLasso ---

    @Test
    fun findCharRangeInLasso_lassoRisingIntoBlankSpaceAboveSelectsOnlyTargetWords() {
        val line1 = "16*16 = 256w"
        val line2Prefix = "okay so I'm checking if I could write "
        val target = "just by"
        val text = "$line1\n$line2Prefix$target"

        val centers = mutableListOf<Pair<Float, Float>?>()
        // Line 1: y = 100, x = 50..210
        for (i in line1.indices) {
            centers.add((50f + i * (160f / (line1.length - 1))) to 100f)
        }
        // Newline
        centers.add(null)
        // Line 2 prefix ("okay so I'm checking if I could write "): y = 140, x = 50..585
        for (i in line2Prefix.indices) {
            centers.add((50f + i * (535f / (line2Prefix.length - 1))) to 140f)
        }
        // Line 2 target ("just by"): y = 140, x = 610..710
        for (i in target.indices) {
            centers.add((610f + i * (100f / (target.length - 1))) to 140f)
        }

        // Lasso rises above line 2 into the blank space right of "16*16 = 256w"
        val lasso = squarePolygon(595f, 90f, 725f, 160f)
        val range = LassoSelectionHelper.findCharRangeInLasso(text, centers, lasso)

        assertNotNull(range)
        assertEquals("just by", text.substring(range!!.first, range.second))
    }

    @Test
    fun findCharRangeInLasso_emptyMarginReturnsNull() {
        val text = "16*16 = 256w\nokay so I'm checking if I could write just by"
        val centers = text.mapIndexed { idx, ch ->
            when {
                ch == '\n' -> null
                idx < 12 -> (50f + idx * 14f) to 100f
                else -> (50f + (idx - 13) * 14f) to 140f
            }
        }
        val emptyMarginLasso = squarePolygon(300f, 80f, 500f, 115f)
        assertNull(LassoSelectionHelper.findCharRangeInLasso(text, centers, emptyMarginLasso))
    }

    // --- LassoSelectionHelper.findStrokesInLasso ---

    @Test
    fun findStrokesInLasso_selectsAcrossPenDrawingShapeAndIgnoresOutside() {
        val lasso = squarePolygon(0f, 0f, 200f, 200f)

        val penInside = strokeAt(listOf(20f to 20f, 80f to 80f))
        val drawingInside = strokeAt(listOf(100f to 100f, 150f to 120f), isDrawing = true)
        val shapeInside = strokeAt(listOf(30f to 140f, 170f to 140f, 170f to 180f, 30f to 180f), isShape = true)
        val outside = strokeAt(listOf(300f to 300f, 400f to 350f))
        // 2 of 5 points inside (40%) with center outside -> should be selected
        val partial40Percent = strokeAt(
            listOf(180f to 50f, 190f to 50f, 250f to 50f, 300f to 50f, 350f to 50f)
        )
        // 1 of 5 points inside (20%) with center outside -> should NOT be selected
        val partial20Percent = strokeAt(
            listOf(190f to 80f, 250f to 80f, 300f to 80f, 350f to 80f, 400f to 80f)
        )

        val strokes = listOf(penInside, drawingInside, shapeInside, outside, partial40Percent, partial20Percent)
        val selected = LassoSelectionHelper.findStrokesInLasso(strokes, lasso)

        assertEquals(setOf(0, 1, 2, 4), selected)
    }

    @Test
    fun findStrokesInLasso_lessThanThreeVertices_returnsEmpty() {
        val strokes = listOf(strokeAt(listOf(10f to 10f, 20f to 20f)))
        assertTrue(
            LassoSelectionHelper.findStrokesInLasso(
                strokes,
                listOf(InkPoint(0f, 0f, 1L), InkPoint(50f, 50f, 2L))
            ).isEmpty()
        )
    }

    // --- LassoSelectionHelper.computeSelectionBounds & computePageCount ---

    @Test
    fun computeSelectionBounds_returnsUnionOrNull() {
        val s0 = strokeAt(listOf(10f to 20f, 50f to 40f))
        val s1 = strokeAt(listOf(80f to 15f, 120f to 90f))
        val s2 = strokeAt(listOf(500f to 500f, 600f to 600f))
        val strokes = listOf(s0, s1, s2)

        assertNull(LassoSelectionHelper.computeSelectionBounds(strokes, emptySet()))
        assertNull(LassoSelectionHelper.computeSelectionBounds(strokes, setOf(99)))

        val bounds = LassoSelectionHelper.computeSelectionBounds(strokes, setOf(0, 1))
        assertNotNull(bounds)
        assertEquals(InkBounds(10f, 15f, 120f, 90f), bounds)
    }

    @Test
    fun computePageCount_respectsMinPagesBufferAndMaxCap() {
        assertEquals(1, LassoSelectionHelper.computePageCount(0f, 1000f))
        assertEquals(1, LassoSelectionHelper.computePageCount(800f, 1000f))
        assertEquals(2, LassoSelectionHelper.computePageCount(900f, 1000f))
        assertEquals(3, LassoSelectionHelper.computePageCount(100f, 1000f, minPages = 3))
        assertEquals(30, LassoSelectionHelper.computePageCount(100_000f, 1000f))
    }

    // --- InkEngine v2.2.0 undoable batch operations ---

    @Test
    fun inkEngine_duplicateStrokes_clonesWithOffsetAndSupportsUndoRedo() {
        val engine = InkEngine()
        val s0 = strokeAt(listOf(10f to 20f, 30f to 40f), colorArgb = 0xFF111111L)
        val s1 = strokeAt(listOf(50f to 60f, 70f to 80f), colorArgb = 0xFF222222L)
        val s2 = strokeAt(listOf(90f to 100f, 110f to 120f), colorArgb = 0xFF333333L)
        engine.load(listOf(s0, s1, s2))

        val newIndices = engine.duplicateStrokes(setOf(2, 0, 99), dx = 28f, dy = 14f)
        assertEquals(setOf(3, 4), newIndices)
        assertEquals(5, engine.strokes.size)
        // Sorted order: index 3 is clone of s0, index 4 is clone of s2
        assertEquals(38f, engine.strokes[3].points[0].x, 0.001f)
        assertEquals(34f, engine.strokes[3].points[0].y, 0.001f)
        assertEquals(0xFF111111L, engine.strokes[3].colorArgb)
        assertEquals(118f, engine.strokes[4].points[0].x, 0.001f)
        assertEquals(114f, engine.strokes[4].points[0].y, 0.001f)
        assertEquals(0xFF333333L, engine.strokes[4].colorArgb)

        assertTrue(engine.undo())
        assertEquals(3, engine.strokes.size)
        assertTrue(engine.redo())
        assertEquals(5, engine.strokes.size)
        assertEquals(38f, engine.strokes[3].points[0].x, 0.001f)
    }

    @Test
    fun inkEngine_recolorStrokes_updatesColorAndSupportsUndoRedo() {
        val engine = InkEngine()
        val s0 = strokeAt(listOf(10f to 10f, 20f to 20f), colorArgb = 0xFF000000L)
        val s1 = strokeAt(listOf(30f to 30f, 40f to 40f), colorArgb = 0xFF00FF00L)
        engine.load(listOf(s0, s1))

        // Recoloring to the exact same color is a no-op
        assertFalse(engine.recolorStrokes(setOf(0), 0xFF000000L))
        assertFalse(engine.canUndo)

        assertTrue(engine.recolorStrokes(setOf(0, 1), 0xFFFF0000L))
        assertEquals(0xFFFF0000L, engine.strokes[0].colorArgb)
        assertEquals(0xFFFF0000L, engine.strokes[1].colorArgb)

        assertTrue(engine.undo())
        assertEquals(0xFF000000L, engine.strokes[0].colorArgb)
        assertEquals(0xFF00FF00L, engine.strokes[1].colorArgb)

        assertTrue(engine.redo())
        assertEquals(0xFFFF0000L, engine.strokes[0].colorArgb)
        assertEquals(0xFFFF0000L, engine.strokes[1].colorArgb)
    }

    @Test
    fun inkEngine_deleteStrokes_removesSelectedAndSupportsUndoRedo() {
        val engine = InkEngine()
        val s0 = strokeAt(listOf(1f to 1f), colorArgb = 0xFF101010L)
        val s1 = strokeAt(listOf(2f to 2f), colorArgb = 0xFF202020L)
        val s2 = strokeAt(listOf(3f to 3f), colorArgb = 0xFF303030L)
        engine.load(listOf(s0, s1, s2))

        assertEquals(0, engine.deleteStrokes(setOf(10, -1)))
        assertFalse(engine.canUndo)

        val removed = engine.deleteStrokes(setOf(0, 2, 99))
        assertEquals(2, removed)
        assertEquals(1, engine.strokes.size)
        assertEquals(0xFF202020L, engine.strokes[0].colorArgb)

        assertTrue(engine.undo())
        assertEquals(3, engine.strokes.size)
        assertEquals(0xFF101010L, engine.strokes[0].colorArgb)
        assertEquals(0xFF303030L, engine.strokes[2].colorArgb)

        assertTrue(engine.redo())
        assertEquals(1, engine.strokes.size)
        assertEquals(0xFF202020L, engine.strokes[0].colorArgb)
    }

    // --- BackupCodec v4 isPaged round-trip and legacy restore ---

    @Test
    fun backupCodec_roundTripsIsPagedTrueAndFalse() {
        val pagedNote = NoteEntity(
            id = 1L,
            title = "Paged Notebook",
            body = "Page 1 content",
            inkStrokesJson = "[]",
            updatedAt = 1700000100000L,
            isPaged = true
        )
        val infiniteNote = NoteEntity(
            id = 2L,
            title = "Infinite Canvas",
            body = "Canvas content",
            inkStrokesJson = "[]",
            updatedAt = 1700000200000L,
            isPaged = false
        )

        val encoded = BackupCodec.encode(listOf(pagedNote, infiniteNote), emptyList(), exportedAt = 1700000300000L)
        val decoded = BackupCodec.decode(encoded)

        assertEquals(2, decoded.notes.size)
        assertTrue(decoded.notes[0].isPaged)
        assertFalse(decoded.notes[1].isPaged)
    }

    @Test
    fun backupCodec_legacyJsonWithoutIsPaged_defaultsToFalseAndVerifiesChecksum() {
        val legacyNote = NoteEntity(
            id = 7L,
            title = "Legacy v2.1 Note",
            body = "Created before schema v4",
            inkStrokesJson = "[]",
            updatedAt = 1700000400000L,
            isPaged = false
        )
        // Encode and strip the "isPaged" key to simulate a v1.x/v2.0/v2.1 backup JSON
        val root = JSONObject(BackupCodec.encode(listOf(legacyNote), emptyList(), exportedAt = 1700000500000L))
        val noteObj = root.getJSONArray("notes").getJSONObject(0)
        noteObj.remove("isPaged")
        assertFalse(noteObj.has("isPaged"))

        val decoded = BackupCodec.decode(root.toString())
        assertEquals(1, decoded.notes.size)
        assertEquals("Legacy v2.1 Note", decoded.notes[0].title)
        assertFalse(decoded.notes[0].isPaged)
    }
}

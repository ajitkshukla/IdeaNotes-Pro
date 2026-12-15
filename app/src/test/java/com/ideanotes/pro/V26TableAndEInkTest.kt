package com.ideanotes.pro

import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V26TableAndEInkTest {

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        steps: Int = 8,
        wobble: Float = 0f
    ): InkStroke {
        val pts = (0..steps).map { i ->
            val t = i.toFloat() / steps.toFloat()
            val x = x1 + (x2 - x1) * t
            val y = y1 + (y2 - y1) * t + if (i % 2 == 0) wobble else -wobble
            InkPoint(x = x, y = y, timestamp = 1000L + i * 10L)
        }
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    private fun rectStroke(minX: Float, minY: Float, maxX: Float, maxY: Float): InkStroke {
        val pts = listOf(
            InkPoint(minX, minY, 1000L),
            InkPoint((minX + maxX) / 2f, minY + 2f, 1010L),
            InkPoint(maxX, minY, 1020L),
            InkPoint(maxX - 2f, (minY + maxY) / 2f, 1030L),
            InkPoint(maxX, maxY, 1040L),
            InkPoint((minX + maxX) / 2f, maxY - 2f, 1050L),
            InkPoint(minX, maxY, 1060L),
            InkPoint(minX + 2f, (minY + maxY) / 2f, 1070L),
            InkPoint(minX, minY, 1080L)
        )
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    @Test
    fun detectTable_recognizesFramed3x3HandDrawnGrid() {
        val strokes = listOf(
            rectStroke(100f, 100f, 400f, 340f),
            lineStroke(102f, 180f, 405f, 182f, wobble = 2f),
            lineStroke(100f, 260f, 408f, 258f, wobble = 2f),
            lineStroke(200f, 100f, 202f, 345f, wobble = 2f),
            lineStroke(300f, 102f, 298f, 342f, wobble = 2f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(3, detected!!.rows)
        assertEquals(3, detected.cols)
        assertEquals(100f, detected.bounds.minX, 1f)
        assertEquals(100f, detected.bounds.minY, 1f)
    }

    @Test
    fun detectTable_recognizesFramed2x4Grid() {
        val strokes = listOf(
            rectStroke(50f, 80f, 450f, 240f),
            lineStroke(50f, 160f, 450f, 160f),
            lineStroke(150f, 80f, 150f, 240f),
            lineStroke(250f, 80f, 250f, 240f),
            lineStroke(350f, 80f, 350f, 240f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(4, detected.cols)
    }

    @Test
    fun detectTable_recognizesLargeUnframedGrid() {
        val strokes = listOf(
            lineStroke(100f, 170f, 340f, 170f),
            lineStroke(100f, 240f, 340f, 240f),
            lineStroke(180f, 100f, 180f, 310f),
            lineStroke(260f, 100f, 260f, 310f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(3, detected!!.rows)
        assertEquals(3, detected.cols)
    }

    @Test
    fun detectTable_rejectsSmallHashSymbol() {
        val strokes = listOf(
            lineStroke(100f, 114f, 140f, 114f),
            lineStroke(100f, 128f, 140f, 128f),
            lineStroke(114f, 100f, 114f, 142f),
            lineStroke(128f, 100f, 128f, 142f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNull(detected)
    }

    @Test
    fun detectTable_rejectsSingleRectangleWithoutDividers() {
        val singleRect = listOf(rectStroke(100f, 100f, 400f, 300f))
        assertNull(HandDrawnTableDetector.detectTable(singleRect))

        val fourStrokeEmptyBox = listOf(
            lineStroke(100f, 100f, 400f, 100f),
            lineStroke(100f, 300f, 400f, 300f),
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(400f, 100f, 400f, 300f)
        )
        assertNull(HandDrawnTableDetector.detectTable(fourStrokeEmptyBox))
    }

    @Test
    fun detectTable_rejectsNormalHandwritingWithStrayLines() {
        val strokes = mutableListOf(
            rectStroke(50f, 50f, 450f, 350f),
            lineStroke(50f, 150f, 450f, 150f),
            lineStroke(50f, 250f, 450f, 250f),
            lineStroke(200f, 50f, 200f, 350f),
            lineStroke(320f, 50f, 320f, 350f)
        )
        // Add 10 handwriting strokes outside the grid bounds so grid strokes are only 5/15 (33% < 60%)
        for (i in 0 until 10) {
            val baseX = 70f + (i % 5) * 65f
            val baseY = 410f + (i / 5) * 60f
            strokes.add(
                InkStroke(
                    colorArgb = 0xFF1A1C1EL,
                    strokeWidth = 4f,
                    points = listOf(
                        InkPoint(baseX, baseY, 2000L + i * 50L),
                        InkPoint(baseX + 12f, baseY - 14f, 2010L + i * 50L),
                        InkPoint(baseX + 24f, baseY + 10f, 2020L + i * 50L),
                        InkPoint(baseX + 34f, baseY - 8f, 2030L + i * 50L)
                    )
                )
            )
        }

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNull(detected)
    }

    @Test
    fun generateTable_createsExactRowAndColumnShapeStrokes() {
        val bounds = InkBounds(minX = 100f, minY = 200f, maxX = 500f, maxY = 500f)
        val strokes = ShapeStrokeGenerator.generateTable(
            bounds = bounds,
            rows = 3,
            cols = 4,
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 3.5f,
            timestamp = 5000L
        )

        // (3 + 1) horizontal + (4 + 1) vertical = 9 strokes
        assertEquals(9, strokes.size)
        assertTrue(strokes.all { it.isShape })
        assertTrue(strokes.all { it.points.size == 2 })

        val horizontal = strokes.take(4)
        val expectedYs = listOf(200f, 300f, 400f, 500f)
        horizontal.forEachIndexed { idx, stroke ->
            assertEquals(100f, stroke.points.first().x, 0.01f)
            assertEquals(500f, stroke.points.last().x, 0.01f)
            assertEquals(expectedYs[idx], stroke.points.first().y, 0.01f)
            assertEquals(expectedYs[idx], stroke.points.last().y, 0.01f)
        }

        val vertical = strokes.drop(4)
        val expectedXs = listOf(100f, 200f, 300f, 400f, 500f)
        vertical.forEachIndexed { idx, stroke ->
            assertEquals(expectedXs[idx], stroke.points.first().x, 0.01f)
            assertEquals(expectedXs[idx], stroke.points.last().x, 0.01f)
            assertEquals(200f, stroke.points.first().y, 0.01f)
            assertEquals(500f, stroke.points.last().y, 0.01f)
        }
    }

    @Test
    fun toMarkdownTable_generatesValidMarkdownGrid() {
        val md = HandDrawnTableDetector.toMarkdownTable(rows = 3, cols = 3)
        val lines = md.split("\n")

        assertEquals(4, lines.size) // header + separator + 2 body rows
        assertEquals("| Col 1 | Col 2 | Col 3 |", lines[0])
        assertEquals("| --- | --- | --- |", lines[1])
        assertEquals("|   |   |   |", lines[2])
        assertEquals("|   |   |   |", lines[3])

        val singleRowMd = HandDrawnTableDetector.toMarkdownTable(rows = 1, cols = 2)
        val singleRowLines = singleRowMd.split("\n")
        assertEquals(3, singleRowLines.size) // header + separator + at least 1 body row
        assertEquals("| Col 1 | Col 2 |", singleRowLines[0])
        assertEquals("| --- | --- |", singleRowLines[1])
        assertEquals("|   |   |", singleRowLines[2])
    }
}

package com.ideanotes.pro.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandDrawnTableDetectorTest {

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        steps: Int = 10,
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

    private fun polylineStroke(vararg vertices: Pair<Float, Float>, stepsPerEdge: Int = 8): InkStroke {
        val pts = mutableListOf<InkPoint>()
        var ts = 1000L
        for (edge in 0 until vertices.size - 1) {
            val (x1, y1) = vertices[edge]
            val (x2, y2) = vertices[edge + 1]
            val startStep = if (edge == 0) 0 else 1
            for (s in startStep..stepsPerEdge) {
                val t = s.toFloat() / stepsPerEdge.toFloat()
                pts.add(InkPoint(x = x1 + (x2 - x1) * t, y = y1 + (y2 - y1) * t, timestamp = ts))
                ts += 10L
            }
        }
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    private fun letterHStrokes(x: Float, y: Float, w: Float = 24f, h: Float = 36f): List<InkStroke> {
        return listOf(
            lineStroke(x, y, x, y + h, steps = 4),
            lineStroke(x + w, y, x + w, y + h, steps = 4),
            lineStroke(x, y + h * 0.5f, x + w, y + h * 0.5f, steps = 4)
        )
    }

    private fun digitStroke(x: Float, y: Float, w: Float = 18f, h: Float = 36f): InkStroke {
        return polylineStroke(
            x to y,
            (x + w) to (y + h * 0.35f),
            x to (y + h * 0.7f),
            (x + w) to (y + h),
            stepsPerEdge = 3
        )
    }

    @Test
    fun detectTable_clean2x2FramedSixSeparateStrokes() {
        val strokes = listOf(
            // Outer box (4 strokes)
            lineStroke(100f, 100f, 400f, 100f),
            lineStroke(100f, 300f, 400f, 300f),
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(400f, 100f, 400f, 300f),
            // 1 horizontal + 1 vertical interior divider
            lineStroke(100f, 200f, 400f, 200f),
            lineStroke(250f, 100f, 250f, 300f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
    }

    @Test
    fun detectTable_2x2ContinuousRectangularOuterStrokePlusTwoDividers() {
        val outerBox = polylineStroke(
            100f to 100f,
            400f to 100f,
            400f to 300f,
            100f to 300f,
            100f to 100f
        )
        val strokes = listOf(
            outerBox,
            lineStroke(102f, 200f, 398f, 202f, wobble = 2f),
            lineStroke(250f, 102f, 248f, 298f, wobble = 2f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
    }

    @Test
    fun detectTable_2x2WithSlightlySlantedOuterHorizontalEdge_doesNotMiscountAs3x4() {
        // Regression test for the exact 3x4 bug:
        // Top edge slants by 95px over 300px (> max(38, 300*0.28)=84px), so it fails horizontal
        // classification -> hClusters has 2 lines (middle + bottom) while vClusters has 3 lines
        // (left + middle + right). Per-axis border awareness must still yield 2x2, never 3x4.
        val strokes = listOf(
            lineStroke(100f, 100f, 400f, 195f), // slanted top outer edge
            lineStroke(100f, 320f, 400f, 320f), // bottom outer edge
            lineStroke(100f, 100f, 100f, 320f), // left outer edge
            lineStroke(400f, 195f, 400f, 320f), // right outer edge
            lineStroke(100f, 215f, 400f, 215f), // interior horizontal divider
            lineStroke(250f, 145f, 250f, 320f)  // interior vertical divider
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
    }

    @Test
    fun detectTable_2x2WithLShapedOuterStrokesPlusTwoDividers() {
        val topLeftL = polylineStroke(
            100f to 300f,
            100f to 100f,
            400f to 100f
        )
        val bottomRightL = polylineStroke(
            400f to 100f,
            400f to 300f,
            100f to 300f
        )
        val strokes = listOf(
            topLeftL,
            bottomRightL,
            lineStroke(100f, 200f, 400f, 200f),
            lineStroke(250f, 100f, 250f, 300f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
    }

    @Test
    fun detectTable_3x3FramedTable() {
        val outerBox = polylineStroke(
            80f to 80f,
            440f to 80f,
            440f to 350f,
            80f to 350f,
            80f to 80f
        )
        val strokes = listOf(
            outerBox,
            lineStroke(80f, 170f, 440f, 170f, wobble = 2f),
            lineStroke(80f, 260f, 440f, 260f, wobble = 2f),
            lineStroke(200f, 80f, 200f, 350f, wobble = 2f),
            lineStroke(320f, 80f, 320f, 350f, wobble = 2f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(3, detected!!.rows)
        assertEquals(3, detected.cols)
    }

    @Test
    fun detectTable_unframedHashGrid3x3() {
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
    fun detectTable_rejectsSingleBoxWithoutDividers() {
        val oneStrokeBox = listOf(
            polylineStroke(
                100f to 100f,
                400f to 100f,
                400f to 300f,
                100f to 300f,
                100f to 100f
            )
        )
        assertNull(HandDrawnTableDetector.detectTable(oneStrokeBox))

        val fourStrokeBox = listOf(
            lineStroke(100f, 100f, 400f, 100f),
            lineStroke(100f, 300f, 400f, 300f),
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(400f, 100f, 400f, 300f)
        )
        assertNull(HandDrawnTableDetector.detectTable(fourStrokeBox))
    }

    @Test
    fun detectTable_rejectsLettersAndHandwrittenWords() {
        // Large letter 'H'
        val letterH = listOf(
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(260f, 100f, 260f, 300f),
            lineStroke(100f, 200f, 260f, 200f)
        )
        assertNull(HandDrawnTableDetector.detectTable(letterH))

        // Large letter 'E'
        val letterE = listOf(
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(100f, 100f, 260f, 100f),
            lineStroke(100f, 200f, 240f, 200f),
            lineStroke(100f, 300f, 260f, 300f)
        )
        assertNull(HandDrawnTableDetector.detectTable(letterE))

        // Large letter 'F'
        val letterF = listOf(
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(100f, 100f, 260f, 100f),
            lineStroke(100f, 200f, 240f, 200f)
        )
        assertNull(HandDrawnTableDetector.detectTable(letterF))

        // Handwritten word "HELLO" across a wide span
        val wordHello = listOf(
            // H
            lineStroke(50f, 100f, 50f, 220f),
            lineStroke(110f, 100f, 110f, 220f),
            lineStroke(50f, 160f, 110f, 160f),
            // E
            lineStroke(140f, 100f, 140f, 220f),
            lineStroke(140f, 100f, 200f, 100f),
            lineStroke(140f, 160f, 190f, 160f),
            lineStroke(140f, 220f, 200f, 220f),
            // L
            polylineStroke(230f to 100f, 230f to 220f, 290f to 220f),
            // L
            polylineStroke(320f to 100f, 320f to 220f, 380f to 220f),
            // O
            polylineStroke(410f to 100f, 470f to 100f, 470f to 220f, 410f to 220f, 410f to 100f)
        )
        assertNull(HandDrawnTableDetector.detectTable(wordHello))
    }

    @Test
    fun detectTable_rejectsSinglePlusCross() {
        val twoStrokePlus = listOf(
            lineStroke(100f, 200f, 340f, 200f),
            lineStroke(220f, 100f, 220f, 300f)
        )
        assertNull(HandDrawnTableDetector.detectTable(twoStrokePlus))

        // Even if drawn with 3 strokes (e.g., horizontal split into two overlapping strokes)
        val threeStrokePlus = listOf(
            lineStroke(100f, 200f, 230f, 200f),
            lineStroke(210f, 200f, 340f, 200f),
            lineStroke(220f, 100f, 220f, 300f)
        )
        assertNull(HandDrawnTableDetector.detectTable(threeStrokePlus))
    }

    @Test
    fun detectTable_3x3WithHandwrittenH1H2H3HeadersInRow0() {
        // 3x3 framed table: x in [80, 440], y in [80, 350]
        // Row bounds: [80, 170, 260, 350]; Col bounds: [80, 200, 320, 440]
        val strokes = mutableListOf<InkStroke>()
        // 0..7: 8 grid strokes (4 outer + 2 interior horizontal + 2 interior vertical)
        strokes.add(lineStroke(80f, 80f, 440f, 80f))
        strokes.add(lineStroke(80f, 350f, 440f, 350f))
        strokes.add(lineStroke(80f, 80f, 80f, 350f))
        strokes.add(lineStroke(440f, 80f, 440f, 350f))
        strokes.add(lineStroke(80f, 170f, 440f, 170f, wobble = 1.5f))
        strokes.add(lineStroke(80f, 260f, 440f, 260f, wobble = 1.5f))
        strokes.add(lineStroke(200f, 80f, 200f, 350f, wobble = 1.5f))
        strokes.add(lineStroke(320f, 80f, 320f, 350f, wobble = 1.5f))

        // 8..11: "H1" inside cell (0, 0) [x: 80..200, y: 80..170]
        val h1Start = strokes.size
        strokes.addAll(letterHStrokes(105f, 105f))
        strokes.add(lineStroke(145f, 105f, 145f, 141f, steps = 4))
        val h1Indices = (h1Start until strokes.size).toList()

        // 12..15: "H2" inside cell (0, 1) [x: 200..320, y: 80..170]
        val h2Start = strokes.size
        strokes.addAll(letterHStrokes(225f, 105f))
        strokes.add(digitStroke(265f, 105f))
        val h2Indices = (h2Start until strokes.size).toList()

        // 16..19: "H3" inside cell (0, 2) [x: 320..440, y: 80..170]
        val h3Start = strokes.size
        strokes.addAll(letterHStrokes(345f, 105f))
        strokes.add(digitStroke(385f, 105f))
        val h3Indices = (h3Start until strokes.size).toList()

        val detected = HandDrawnTableDetector.detect(strokes)

        assertNotNull(detected)
        assertEquals(3, detected!!.rows)
        assertEquals(3, detected.cols)
        assertEquals((0..7).toSet(), detected.gridStrokeIndices)
        assertEquals(h1Indices, detected.cellStrokeIndices[0 to 0])
        assertEquals(h2Indices, detected.cellStrokeIndices[0 to 1])
        assertEquals(h3Indices, detected.cellStrokeIndices[0 to 2])
        assertEquals(4, detected.rowBounds.size)
        assertEquals(4, detected.colBounds.size)
        assertEquals(20, detected.strokeCount)
    }

    @Test
    fun detectTable_2x2WithHandwritingInAllFourCells() {
        // 2x2 framed table: x in [100, 400], y in [100, 300]
        // Row bounds: [100, 200, 300]; Col bounds: [100, 250, 400]
        val strokes = mutableListOf<InkStroke>(
            lineStroke(100f, 100f, 400f, 100f),
            lineStroke(100f, 300f, 400f, 300f),
            lineStroke(100f, 100f, 100f, 300f),
            lineStroke(400f, 100f, 400f, 300f),
            lineStroke(100f, 200f, 400f, 200f),
            lineStroke(250f, 100f, 250f, 300f)
        )

        val cell00Start = strokes.size
        strokes.addAll(letterHStrokes(140f, 130f))
        val cell00Indices = (cell00Start until strokes.size).toList()

        val cell01Start = strokes.size
        strokes.addAll(letterHStrokes(290f, 130f))
        val cell01Indices = (cell01Start until strokes.size).toList()

        val cell10Start = strokes.size
        strokes.add(digitStroke(150f, 230f))
        strokes.add(digitStroke(180f, 230f))
        val cell10Indices = (cell10Start until strokes.size).toList()

        val cell11Start = strokes.size
        strokes.add(digitStroke(300f, 230f))
        strokes.add(digitStroke(330f, 230f))
        val cell11Indices = (cell11Start until strokes.size).toList()

        val detected = HandDrawnTableDetector.detectTable(strokes)

        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
        assertEquals((0..5).toSet(), detected.gridStrokeIndices)
        assertEquals(cell00Indices, detected.cellStrokeIndices[0 to 0])
        assertEquals(cell01Indices, detected.cellStrokeIndices[0 to 1])
        assertEquals(cell10Indices, detected.cellStrokeIndices[1 to 0])
        assertEquals(cell11Indices, detected.cellStrokeIndices[1 to 1])
        assertTrue(detected.rowBounds.size == 3 && detected.colBounds.size == 3)
    }

    @Test
    fun buildMarkdownTable_populatesRecognizedHeadersAndBodyCells() {
        val md = HandDrawnTableDetector.buildMarkdownTable(
            rows = 3,
            cols = 3,
            cellTexts = mapOf(
                (0 to 0) to "H1",
                (0 to 1) to "H2",
                (0 to 2) to "H3",
                (1 to 0) to "A1"
            )
        )

        val expected = listOf(
            "| H1 | H2 | H3 |",
            "| --- | --- | --- |",
            "| A1 |  |  |",
            "|  |  |  |"
        ).joinToString("\n")
        assertEquals(expected, md)
    }
}

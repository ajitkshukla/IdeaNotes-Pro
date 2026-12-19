package com.ideanotes.pro

import com.ideanotes.pro.ink.*
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class FreehandShapeTest {
    private fun draw(points: List<Pair<Float, Float>>) = InkStroke(
        0xff001122L, 3f, points = points.mapIndexed { i, (x, y) -> InkPoint(x, y, i.toLong()) },
        isDrawing = true
    )

    private val line = draw((0..100).map { it.toFloat() to 2f * it + sin(it.toFloat()) })
    private val ellipse = draw((0..60).map {
        val angle = PI * it / 30
        (80f * cos(angle).toFloat() + sin(it.toFloat())) to 40f * sin(angle).toFloat()
    })

    @Test fun straightensOnceAndSupportsUndo() {
        val stroke = FreehandShape.tidy(line)
        assertTrue(stroke.isShape)
        assertEquals(2, stroke.points.size)
        assertEquals(line.colorArgb, stroke.colorArgb)
        assertEquals(line.strokeWidth, stroke.strokeWidth, 0f)
        val engine = InkEngine()
        assertTrue(engine.addStroke(stroke))
        assertTrue(engine.ocrStrokes().isEmpty())
        assertTrue(engine.undo())
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.undo())
        assertTrue(engine.redo())
        assertEquals(listOf(stroke), engine.strokes)
    }

    @Test fun fitsClosedLoopsInEitherDirection() {
        val box = draw(listOf(0f to 0f, 50f to 1f, 100f to 0f, 99f to 50f,
            100f to 100f, 50f to 99f, 0f to 100f, 0f to 50f, 0f to 2f))
        val diamond = draw(listOf(50f to 0f, 75f to 25f, 100f to 50f, 75f to 75f,
            50f to 100f, 25f to 75f, 0f to 50f, 25f to 25f, 50f to 0f))
        for ((sketch, kind) in listOf(box to ShapeKind.RECTANGLE, diamond to ShapeKind.DIAMOND, ellipse to ShapeKind.CIRCLE)) {
            for (pts in listOf(sketch.points, sketch.points.reversed())) {
                val b = requireNotNull(sketch.boundingBox())
                val expected = ShapeStrokeGenerator.generate(kind, b.minX, b.minY, b.maxX, b.maxY,
                    sketch.colorArgb, sketch.strokeWidth, pts.first().timestamp)
                assertEquals(expected, FreehandShape.tidy(sketch.copy(points = pts)))
            }
        }
    }

    @Test fun leavesAmbiguousAndIneligibleStrokesAlone() {
        for (stroke in listOf(
            line.copy(isDrawing = false), line.copy(isHighlighter = true), line.copy(isShape = true),
            line.copy(points = line.points.take(9)), line.copy(points = line.points + InkPoint(Float.NaN, 0f, 10)),
            line.copy(points = line.points + line.points.reversed()),
            ellipse.copy(points = ellipse.points.take(35)),
            ellipse.copy(points = ellipse.points + ellipse.points.reversed()),
            ellipse.copy(points = ellipse.points + ellipse.points)
        )) assertSame(stroke, FreehandShape.tidy(stroke))
    }

    private fun tiltedBox(degrees: Double, noise: Float = 1f): InkStroke {
        val a = Math.toRadians(degrees)
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        val corners = listOf(0f to 0f, 200f to 0f, 200f to 140f, 0f to 140f)
        return draw((0..80).map { step ->
            val i = (step + 10) % 80 // Start halfway along the top edge.
            val (x, y) = corners[i / 20]
            val (u, v) = corners[(i / 20 + 1) % 4]
            val t = (i % 20) / 20f
            val px = x + t * (u - x) + noise * sin(i * 1.7f)
            val py = y + t * (v - y) + noise * cos(i * 1.3f)
            (px * c - py * s) to (px * s + py * c)
        })
    }

    @Test fun noisyTiltedRectanglesNeverBecomeOvals() {
        for (degrees in listOf(8.0, 25.0)) {
            val box = tiltedBox(degrees)
            for (points in listOf(box.points, box.points.reversed())) {
                val fit = FreehandShape.tidy(box.copy(points = points))
                assertTrue("angle $degrees", fit.isShape)
                assertEquals("angle $degrees", 5, fit.points.size)
                assertEquals(fit.points.first().x, fit.points.last().x, .01f)
                assertEquals(fit.points.first().y, fit.points.last().y, .01f)
            }
        }
        assertEquals(37, FreehandShape.tidy(ellipse).points.size)
    }

    @Test fun rightTriangleKeepsItsUpperRightCornerInBothDirections() {
        val vertices = listOf(0f to 0f, 180f to 0f, 180f to 120f)
        val triangle = draw(vertices + vertices.first())
        for (points in listOf(triangle.points, triangle.points.reversed())) {
            val fit = FreehandShape.tidy(triangle.copy(points = points))
            assertTrue(fit.isShape)
            assertEquals(4, fit.points.size)
            for ((x, y) in vertices) {
                assertTrue(fit.points.any { hypot(it.x - x, it.y - y) < 2f })
            }
        }
    }

    @Test fun openAndRetracedBoxesStayFreehand() {
        val box = tiltedBox(8.0)
        for (pts in listOf(box.points.take(61), box.points + box.points.reversed())) {
            val raw = box.copy(points = pts)
            assertSame(raw, FreehandShape.tidy(raw))
        }
    }

    @Test fun unevenTriangleOutlinesInPenAndDraw() {
        // Approximate single-stroke traces from the tablet report, including the gap at the apex.
        val outlines = listOf(
            listOf(324 to 110, 306 to 137, 282 to 173, 256 to 208, 231 to 241,
                248 to 228, 281 to 222, 318 to 221, 361 to 221, 394 to 216, 425 to 207,
                408 to 201, 387 to 185, 365 to 171, 346 to 150, 319 to 124, 318 to 115),
            listOf(423 to 395, 409 to 423, 380 to 464, 352 to 496, 329 to 525,
                307 to 550, 323 to 543, 360 to 535, 395 to 530, 432 to 524, 465 to 518,
                480 to 516, 470 to 504, 463 to 463, 458 to 441, 441 to 413, 428 to 386)
        )
        for (outline in outlines) {
            val sketch = draw(outline.map { it.first.toFloat() to it.second.toFloat() })
            for (pts in listOf(sketch.points, sketch.points.reversed())) {
                val raw = sketch.copy(points = pts)
                for (fit in listOf(FreehandShape.tidy(raw),
                    PenShape.recognize(raw.copy(isDrawing = false), 2f))) {
                    assertTrue(fit.isShape)
                    assertEquals(4, fit.points.size)
                    assertEquals(3, fit.points.map { it.x to it.y }.distinct().size)
                    assertEquals(raw.colorArgb, fit.colorArgb)
                    assertEquals(raw.strokeWidth, fit.strokeWidth, 0f)
                }
            }
        }
    }

    private fun roundedTiltedBox(): InkStroke {
        val a = Math.toRadians(8.0)
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        val centers = listOf(170f to 30f, 170f to 110f, 30f to 110f, 30f to 30f)
        val rim = mutableListOf<Pair<Float, Float>>()
        for ((i, center) in centers.withIndex()) {
            val (cx, cy) = center
            val (nx, ny) = centers[(i + 1) % 4]
            for (j in 0..10) {
                val theta = (i - 1 + j / 10.0) * PI / 2
                rim.add((cx + 30f * cos(theta).toFloat()) to
                    (cy + 30f * sin(theta).toFloat()))
            }
            val (x, y) = rim.last()
            for (j in 1..15) {
                rim.add((x + (nx - cx) * j / 16f) to (y + (ny - cy) * j / 16f))
            }
        }
        return draw((rim + rim.first()).map { (x, y) ->
            (x * c - y * s) to (x * s + y * c)
        })
    }

    @Test fun noisyAndRoundedBoxesRetainFourCorners() {
        for (box in listOf(tiltedBox(12.0, 4f), roundedTiltedBox())) {
            for (points in listOf(box.points, box.points.reversed())) {
                val fit = FreehandShape.tidy(box.copy(points = points))
                assertTrue(fit.isShape)
                assertEquals(5, fit.points.size)
                assertEquals(fit.points.first().x, fit.points.last().x, .01f)
                assertEquals(fit.points.first().y, fit.points.last().y, .01f)
            }
        }
    }
}

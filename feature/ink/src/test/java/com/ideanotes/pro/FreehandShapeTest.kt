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
}

package com.ideanotes.pro

import com.ideanotes.pro.ink.*
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos
import org.junit.Assert.*
import org.junit.Test

class PenShapeTest {
    private fun circle(radius: Float) = InkStroke(0xff112233L, 4f, points = (0..60).map {
        val a = PI * it / 30
        InkPoint(200f + radius * cos(a).toFloat(), 200f + radius * sin(a).toFloat(), it.toLong())
    })
    private fun line(length: Float) = InkStroke(0xff112233L, 4f, points = (0..40).map {
        InkPoint(it * length / 40f, 205f, it.toLong())
    })

    @Test fun largePenMarksBecomeShapesExcludedFromRecognition() {
        val engine = InkEngine()
        for (stroke in listOf(circle(90f), line(180f))) {
            val shape = PenShape.recognize(stroke, 2f)
            assertTrue(shape.isShape)
            assertEquals(stroke.colorArgb, shape.colorArgb)
            assertEquals(stroke.strokeWidth, shape.strokeWidth, 0f)
            assertTrue(engine.addStroke(shape))
        }
        assertTrue(engine.ocrStrokes().isEmpty())
    }

    @Test fun zoomPreservesVisualSizeThreshold() {
        for (zoom in listOf(0.5f, 1f, 2f, 3f)) {
            assertTrue(PenShape.recognize(circle(100f / zoom), 2f, zoom).isShape)
            val small = circle(32f / zoom)
            assertSame(small, PenShape.recognize(small, 2f, zoom))
        }
    }

    @Test fun leaveSmallLettersAndAmbiguousInkUntouched() {
        val big = circle(100f)
        for (stroke in listOf(circle(32f), line(110f), big.copy(isHighlighter = true),
            big.copy(points = big.points + big.points.reversed()), big.copy(isDrawing = true))) {
            assertSame(stroke, PenShape.recognize(stroke, 2f))
        }
        assertSame(big, PenShape.recognize(big, Float.NaN))
    }

    @Test fun movingShapeTargetRejectsStaleOrMixedSelection() {
        val shape = PenShape.recognize(circle(100f), 2f)
        val ink = listOf(line(20f), shape)
        assertNull(ShapeTarget.from(setOf(0), ink))
        assertNull(ShapeTarget.from(setOf(0, 1), ink))
        assertNull(ShapeTarget.from(setOf(2), ink))
        val target = requireNotNull(ShapeTarget.from(setOf(1), ink))
        assertTrue(target.matches(ink.toList()))
        assertFalse(target.matches(ink.reversed()))
        assertFalse(target.matches(listOf(ink.first(), shape.copy())))
        assertFalse(target.matches(ink.drop(1)))
    }

    @Test fun deleteOnlyTappedOutlineAndUndo() {
        val engine = InkEngine()
        val shape = PenShape.recognize(circle(100f), 2f)
        val inner = circle(10f)
        engine.addStroke(shape)
        engine.addStroke(inner)
        val hit = engine.findStrokeGroupAt(300f, 200f)
        val target = requireNotNull(ShapeTarget.from(hit, engine.strokes))
        assertTrue(target.matches(engine.strokes))
        assertEquals(1, engine.deleteStrokes(setOf(target.index)))
        assertEquals(listOf(inner), engine.strokes)
        assertTrue(engine.undo())
        assertEquals(listOf(shape, inner), engine.strokes)
    }

    private fun unevenOval(steps: Int, zoom: Float = 1f) =
        InkStroke(0xff112233L, 4f, points = (0..steps).map { i ->
            val a = 2 * PI * i / 100
            val r = (1 + 0.04 * sin(3 * a)).toFloat() / zoom
            InkPoint(200f + 72f * r * cos(a).toFloat(),
                200f + 46f * r * sin(a).toFloat(), i.toLong())
        })

    @Test fun overlappingOvalFitsInDrawAndPenAcrossZoomLevels() {
        for (zoom in listOf(0.5f, 1f, 2f, 3f)) {
            val pen = unevenOval(112, zoom)
            val draw = pen.copy(isDrawing = true)
            for (fit in listOf(PenShape.recognize(pen, 2f, zoom),
                FreehandShape.tidy(draw, zoom = zoom))) {
                assertTrue("Expected oval at zoom $zoom", fit.isShape)
                assertTrue(fit.points.size > 2)
                assertEquals(pen.colorArgb, fit.colorArgb)
                assertEquals(pen.strokeWidth, fit.strokeWidth, 0f)
            }
        }
    }

    @Test fun openArcAndRetracedLoopRemainFreehand() {
        val loop = unevenOval(100)
        val retrace = loop.copy(points = loop.points + loop.points.reversed())
        for (pen in listOf(unevenOval(80), retrace)) {
            val draw = pen.copy(isDrawing = true)
            assertSame(pen, PenShape.recognize(pen, 2f))
            assertSame(draw, FreehandShape.tidy(draw, zoom = 1f))
        }
    }
}

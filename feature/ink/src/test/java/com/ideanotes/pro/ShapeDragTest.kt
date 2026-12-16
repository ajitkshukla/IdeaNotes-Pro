package com.ideanotes.pro

import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.ShapeDrag
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapeDragTest {
    private fun drag(kind: ShapeKind = ShapeKind.LINE, snap: Boolean = true) =
        ShapeDrag(7L, kind, 120f, 120f, 0xFF112233L, 3f, snap)

    @Test
    fun snapsOnBothSidesOfEveryAngleIncludingWraparound() {
        for (angle in 0 until 360 step 15) {
            for (deviation in listOf(-7, 7)) {
                val raw = Math.toRadians((angle + deviation).toDouble())
                val result = requireNotNull(drag().resolve(
                    7L, 120f + 80f * cos(raw).toFloat(), 120f - 80f * sin(raw).toFloat(), 42L
                ))
                assertEquals(angle, result.angleDegrees)
                val tip = result.stroke.points.last()
                val expected = Math.toRadians(angle.toDouble())
                assertEquals(120.0 + 80.0 * cos(expected), tip.x.toDouble(), 0.001)
                assertEquals(120.0 - 80.0 * sin(expected), tip.y.toDouble(), 0.001)
            }
        }
    }

    @Test
    fun previewAndCommitAgreeAndArrowUndoesAsOneStroke() {
        val drag = drag(ShapeKind.ARROW)
        val preview = requireNotNull(drag.resolve(7L, 121f, 40f, 0L))
        val saved = requireNotNull(drag.resolve(7L, 121f, 40f, 100L)).stroke
        assertEquals(preview.stroke.points.map { it.x to it.y }, saved.points.map { it.x to it.y })
        assertEquals(120f, saved.points[1].x, 0f)
        assertEquals(100L, saved.points.first().timestamp)
        val engine = InkEngine()
        assertTrue(engine.addStroke(saved))
        assertTrue(engine.ocrStrokes().isEmpty())
        assertTrue(engine.undo())
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.undo())
        assertTrue(engine.redo())
        assertEquals(listOf(saved), engine.strokes)
    }

    @Test
    fun rejectsTapInvalidInputAndNoteSwitch() {
        assertNull(drag().resolve(7L, 123f, 120f, 1L))
        assertNull(drag().resolve(7L, Float.NaN, 40f, 1L))
        assertNull(drag().resolve(7L, 50f, Float.POSITIVE_INFINITY, 1L))
        assertNull(drag().resolve(8L, 200f, 170f, 1L))
    }

    @Test
    fun defaultAndUnsupportedShapesKeepOriginalGeometry() {
        for (kind in ShapeKind.entries) {
            val snap = kind != ShapeKind.LINE && kind != ShapeKind.ARROW
            val result = requireNotNull(drag(kind, snap).resolve(7L, 65f, 41f, 15L))
            assertNull(result.angleDegrees)
            assertEquals(
                ShapeStrokeGenerator.generate(kind, 120f, 120f, 65f, 41f, 0xFF112233L, 3f, 15L),
                result.stroke
            )
        }
    }

    @Test fun constrainedShapesRejectUndersizedShortSide() {
        for (kind in listOf(ShapeKind.SQUARE, ShapeKind.ROUND)) {
            val tool = drag(kind)
            assertNull(tool.resolve(7L, 220f, 120f, 1L))
            assertNull(tool.resolve(7L, 220f, 119f, 1L))
            assertNull(tool.resolve(7L, 121f, 20f, 1L))
            assertTrue(tool.resolve(7L, 220f, 132f, 1L) != null)
        }
    }

    @Test fun shortestArrowKeepsBothWingsInsideShaft() {
        val points = requireNotNull(drag(ShapeKind.ARROW).resolve(7L, 132f, 120f, 1L)).stroke.points
        assertTrue(points.all { it.x in 120f..132f })
        assertTrue(points.any { it.y < 120f && it.x < 132f })
        assertTrue(points.any { it.y > 120f && it.x < 132f })
    }

    @Test fun onlyLinesAndArrowsAllowAxisAlignedDrags() {
        for (kind in ShapeKind.entries) {
            val allowed = kind == ShapeKind.LINE || kind == ShapeKind.ARROW
            val tool = drag(kind)
            assertEquals(kind.name, allowed, tool.resolve(7L, 120f, 20f, 1L) != null)
            assertEquals(kind.name, allowed, tool.resolve(7L, 220f, 120f, 1L) != null)
        }
    }

    @Test fun rulerAndProtractorMeasureWithoutChangingInk() {
        val guide = ShapeDrag(7L, ShapeKind.LINE, 0f, 0f, 1L, 3f, false, true, true, false, 2f)
        val preview = requireNotNull(guide.resolve(7L, 60f, 80f, 0L))
        assertEquals(50f, requireNotNull(preview.lengthDp), .001f)
        assertEquals(307, preview.angleDegrees)
        assertTrue(preview.showProtractor)
        assertEquals(60f, preview.stroke.points.last().x, 0f)
        assertEquals(80f, preview.stroke.points.last().y, 0f)
    }

    @Test fun combinedLengthAndAngleSnapApplyToArrowTip() {
        val guide = ShapeDrag(7L, ShapeKind.ARROW, 0f, 0f, 1L, 3f, true, true, true, true, 2f)
        val result = requireNotNull(guide.resolve(7L, 5f, -113f, 10L))
        assertEquals(60f, requireNotNull(result.lengthDp), .001f)
        assertEquals(90, result.angleDegrees)
        assertEquals(0f, result.stroke.points[1].x, .001f)
        assertEquals(-120f, result.stroke.points[1].y, .001f)
        assertEquals(result, guide.resolve(7L, 5f, -113f, 10L))
        assertNull(guide.resolve(8L, 5f, -113f, 10L))
    }

    @Test fun lengthOnlyPreservesDirectionAndUnsupportedShapesIgnoreGuides() {
        val guide = ShapeDrag(7L, ShapeKind.LINE, 0f, 0f, 1L, 3f, false, true, false, true, 2f)
        val result = requireNotNull(guide.resolve(7L, 33f, -44f, 1L))
        assertEquals(36f, result.stroke.points[1].x, .001f)
        assertEquals(-48f, result.stroke.points[1].y, .001f)
        val rect = ShapeDrag(7L, ShapeKind.RECTANGLE, 0f, 0f, 1L, 3f, true, true, true, true)
        val box = requireNotNull(rect.resolve(7L, 33f, 44f, 1L))
        assertNull(box.angleDegrees)
        assertNull(box.lengthDp)
        assertFalse(box.showProtractor)
    }
}

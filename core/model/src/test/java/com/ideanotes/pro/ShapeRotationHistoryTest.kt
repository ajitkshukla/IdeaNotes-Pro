package com.ideanotes.pro

import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import org.junit.Assert.*
import org.junit.Test

class ShapeRotationHistoryTest {
    @Test fun rectangleRotatesAroundItsCenterAndUndoRedoPreservesOtherInk() {
        val shape = InkStroke(0xFF000000L, 3f, points = listOf(
            InkPoint(0f, 0f, 0L), InkPoint(40f, 0f, 1L), InkPoint(40f, 20f, 2L),
            InkPoint(0f, 20f, 3L), InkPoint(0f, 0f, 4L)), isShape = true)
        val ink = shape.copy(isShape = false)
        val engine = InkEngine()
        engine.load(listOf(shape, ink))
        assertFalse(engine.rotateShapes(setOf(0, 1), 90f))
        assertFalse(engine.canUndo)
        assertTrue(engine.rotateShapes(setOf(0), 90f))
        val rotated = engine.strokes.first()
        assertTrue(rotated.isShape)
        assertEquals(30f, rotated.points.first().x, 0.01f)
        assertEquals(-10f, rotated.points.first().y, 0.01f)
        assertEquals(ink, engine.strokes[1])
        assertTrue(engine.undo())
        assertEquals(listOf(shape, ink), engine.strokes)
        assertTrue(engine.redo())
        assertEquals(listOf(rotated, ink), engine.strokes)
    }
}

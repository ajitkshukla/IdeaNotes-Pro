package com.ideanotes.pro

import com.ideanotes.pro.ink.*
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class PenInkGestureTest {
    private fun stroke(points: List<InkPoint>) = InkStroke(1L, 4f, points = points)
    private fun mark(x: Float) = stroke(listOf(InkPoint(x, 120f, 1L), InkPoint(x, 123f, 2L)))
    private val ink = listOf(mark(130f), mark(180f), mark(400f))
    private val oval = stroke((0..60).map {
        val t = PI * it / 30
        InkPoint(160f + 80f * cos(t).toFloat(), 120f + 50f * sin(t).toFloat(), it.toLong())
    })
    private val scratch = stroke((0..12).map {
        InkPoint(100f + 60f * abs(2 - (it + 2) % 4), 108f + 2f * it, 20L * it)
    })

    @Test fun defaultScratchOnlyDeletesTouchedHandwritingInOneUndo() {
        val bounds = requireNotNull(PenGestureDetector.detectScribble(scratch))
        val targets = ink + listOf(
            mark(bounds.maxX + 1f),
            mark(140f).copy(isShape = true),
            mark(150f).copy(isHighlighter = true),
            mark(160f).copy(isDrawing = true),
            stroke(listOf(InkPoint(170f, 80f, 1), InkPoint(170f, 170f, 2)))
        )
        val engine = InkEngine()
        targets.forEach { engine.addStroke(it) }
        assertTrue(PenInkGesture.directScratchTargets(bounds, engine.strokes, review = true).isEmpty())
        val indices = PenInkGesture.directScratchTargets(bounds, engine.strokes, review = false)
        assertEquals(setOf(0, 1, 7), indices)
        assertEquals(3, engine.deleteStrokes(indices))
        assertEquals(targets.subList(2, 7), engine.strokes)
        assertTrue(engine.undo())
        assertEquals(targets, engine.strokes)
        assertTrue(engine.redo())
        assertEquals(targets.subList(2, 7), engine.strokes)
    }

    @Test fun circleSelectsWithoutChangingInk() {
        val result = requireNotNull(PenInkGesture.propose(oval, ink))
        assertFalse(result.erase)
        assertEquals(setOf(0, 1), result.indices)
        assertTrue(result.stillMatches(ink))
        assertNull(PenInkGesture.propose(oval, ink.takeLast(1)))
        assertNull(PenInkGesture.propose(oval.copy(points = oval.points.take(39)), ink))
        assertNull(PenInkGesture.propose(oval.copy(isDrawing = true), ink))
    }

    @Test fun staleSelectionFailsEvenForVisuallyIdenticalInk() {
        val result = requireNotNull(PenInkGesture.propose(scratch, ink))
        assertFalse(result.stillMatches(ink.map { it.copy() }))
        assertFalse(result.stillMatches(ink.reversed()))
        assertFalse(result.stillMatches(ink.drop(1)))
    }

    @Test fun scratchHitsSparseSegmentsButNotAnEmptyCornerOfTheirBounds() {
        fun line(x: Float, y: Float, endX: Float, endY: Float) =
            ShapeStrokeGenerator.generate(ShapeKind.LINE, x, y, endX, endY, 1L, 4f, 1L)
        val targets = listOf(
            line(0f, 120f, 400f, 120f),
            line(155f, 300f, 155f, 0f),
            line(0f, 0f, 400f, 240f),
            line(0f, 95f, 400f, 430f),
            line(0f, 80f, 400f, 80f)
        )
        val result = requireNotNull(PenInkGesture.propose(scratch, targets))
        assertTrue(result.erase)
        assertEquals(setOf(0, 1, 2), result.indices)
    }

    @Test fun scratchUsesOneUndoAndRequiresAnInkTarget() {
        val engine = InkEngine()
        ink.forEach { engine.addStroke(it) }
        val result = requireNotNull(PenInkGesture.propose(scratch, engine.strokes))
        assertTrue(result.erase)
        assertEquals(2, engine.deleteStrokes(result.indices))
        assertEquals(ink.takeLast(1), engine.strokes)
        assertNull(PenInkGesture.propose(scratch, engine.strokes))
        assertTrue(engine.undo())
        assertEquals(ink, engine.strokes)
    }
}

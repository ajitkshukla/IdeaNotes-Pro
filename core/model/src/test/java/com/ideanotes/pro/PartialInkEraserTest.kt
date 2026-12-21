package com.ideanotes.pro

import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import org.junit.Assert.*
import org.junit.Test

class PartialInkEraserTest {
    private fun stroke(highlight: Boolean = false, shape: Boolean = false) =
        InkStroke(0xFFFFD54FL, 4f, highlight,
            listOf(InkPoint(0f, 0f, 0L), InkPoint(100f, 0f, 100L)),
            isShape = shape)

    @Test fun sparseInkAndHighlightSplitWithStyleAndAtomicHistory() {
        for (highlight in listOf(false, true)) {
            val ink = stroke(highlight)
            val engine = InkEngine()
            engine.load(listOf(ink))
            engine.beginEraseTransaction()
            assertEquals(1, engine.eraseNearInTransaction(50f, 0f, 8f, partial = true))
            assertTrue(engine.endEraseTransaction())
            val pieces = engine.strokes
            assertEquals(2, pieces.size)
            assertEquals(40f, pieces.first().points.last().x, 0.01f)
            assertEquals(60f, pieces.last().points.first().x, 0.01f)
            assertTrue(pieces.all { it.isHighlighter == highlight && it.strokeWidth == 4f })
            assertTrue(engine.undo())
            assertEquals(listOf(ink), engine.strokes)
            assertTrue(engine.redo())
            assertEquals(pieces, engine.strokes)
        }
    }

    @Test fun missDoesNotAddHistoryAndWholeStrokeModeRemainsAvailable() {
        val ink = stroke()
        val engine = InkEngine()
        engine.load(listOf(ink))
        engine.beginEraseTransaction()
        assertEquals(0, engine.eraseNearInTransaction(50f, 100f, 8f, partial = true))
        assertFalse(engine.endEraseTransaction())
        assertFalse(engine.canUndo)
        engine.beginEraseTransaction()
        assertEquals(1, engine.eraseNearInTransaction(50f, 0f, 8f))
        assertTrue(engine.endEraseTransaction())
        assertTrue(engine.strokes.isEmpty())
    }

    @Test fun shapeRemainsAnObjectInPartialMode() {
        val shape = stroke(shape = true)
        val engine = InkEngine()
        engine.load(listOf(shape))
        engine.beginEraseTransaction()
        assertEquals(1, engine.eraseNearInTransaction(50f, 0f, 8f, partial = true))
        assertTrue(engine.endEraseTransaction())
        assertTrue(engine.strokes.isEmpty())
        assertTrue(engine.undo())
        assertEquals(listOf(shape), engine.strokes)
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ink.StrokeJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScribbleAndShapeResizeV395Test {

    private fun makeStroke(points: List<InkPoint>): InkStroke =
        InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = points)

    @Test
    fun detectScribble_wide35KTabletScratchOutWithShortReversals_isDetected() {
        // 420px wide tablet scratch-out whose oscillations are 80px wide (< 28% of 420px = 117px)
        val pts = mutableListOf<InkPoint>()
        var t = 1000L
        var x = 100f
        var y = 200f
        val waypoints = listOf(
            100f to 200f,
            260f to 204f,
            180f to 209f,
            360f to 212f,
            270f to 217f,
            450f to 220f,
            370f to 225f,
            520f to 228f
        )
        pts.add(InkPoint(x, y, t))
        for (i in 0 until waypoints.lastIndex) {
            val (x0, y0) = waypoints[i]
            val (x1, y1) = waypoints[i + 1]
            for (s in 1..10) {
                val f = s / 10f
                x = x0 + (x1 - x0) * f
                y = y0 + (y1 - y0) * f
                t += 7L
                pts.add(InkPoint(x, y, t))
            }
        }
        assertNotNull(PenGestureDetector.detectScribble(makeStroke(pts), compactMode = false))
    }

    @Test
    fun detectScribble_firmThreePassHorizontalScratch_isDetected() {
        val pts = mutableListOf<InkPoint>()
        var t = 2000L
        val waypoints = listOf(
            100f to 100f,
            300f to 104f,
            105f to 112f,
            295f to 118f
        )
        for (i in 0 until waypoints.lastIndex) {
            val (x0, y0) = waypoints[i]
            val (x1, y1) = waypoints[i + 1]
            for (s in 0..12) {
                if (i > 0 && s == 0) continue
                val f = s / 12f
                pts.add(InkPoint(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t))
                t += 8L
            }
        }
        assertNotNull(PenGestureDetector.detectScribble(makeStroke(pts), compactMode = false))
    }

    @Test
    fun detectScribble_angledFourPassScratchAndVerticalZigZag_areDetected() {
        // Angled 4-pass horizontal scratch (horiz/vert ratio ~ 1.5)
        val angled = mutableListOf<InkPoint>()
        var t = 3000L
        for (pass in 0 until 4) {
            val dir = if (pass % 2 == 0) 1f else -1f
            val xStart = if (dir > 0f) 100f else 220f
            val yStart = 100f + pass * 20f
            for (s in 0..10) {
                if (pass > 0 && s == 0) continue
                val f = s / 10f
                angled.add(InkPoint(xStart + dir * 120f * f, yStart + 22f * f, t))
                t += 7L
            }
        }
        assertNotNull(PenGestureDetector.detectScribble(makeStroke(angled), compactMode = false))

        // Vertical zig-zag scratching right then back left across a word (never monotonic cursive)
        val zigzag = mutableListOf<InkPoint>()
        t = 4000L
        for (pass in 0 until 6) {
            val y0 = if (pass % 2 == 0) 100f else 155f
            val y1 = if (pass % 2 == 0) 155f else 100f
            val x0 = 100f + pass * 18f
            val x1 = x0 + 18f
            for (s in 0..6) {
                if (pass > 0 && s == 0) continue
                val f = s / 6f
                zigzag.add(InkPoint(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t))
                t += 7L
            }
        }
        for (pass in 0 until 4) {
            val y0 = if (pass % 2 == 0) 100f else 155f
            val y1 = if (pass % 2 == 0) 155f else 100f
            val x0 = 208f - pass * 22f
            val x1 = x0 - 22f
            for (s in 1..6) {
                val f = s / 6f
                zigzag.add(InkPoint(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t))
                t += 7L
            }
        }
        assertNotNull(PenGestureDetector.detectScribble(makeStroke(zigzag), compactMode = false))
    }

    @Test
    fun detectScribble_simpleZAndCursiveWave_stillIgnored() {
        val letterZ = makeStroke(
            listOf(
                InkPoint(10f, 10f, 10L), InkPoint(30f, 10f, 20L), InkPoint(46f, 10f, 30L),
                InkPoint(30f, 26f, 40L), InkPoint(12f, 42f, 50L), InkPoint(28f, 42f, 60L),
                InkPoint(46f, 42f, 70L), InkPoint(48f, 42f, 80L)
            )
        )
        assertNull(PenGestureDetector.detectScribble(letterZ, compactMode = false))
        assertNull(PenGestureDetector.detectScribble(letterZ, compactMode = true))
    }

    @Test
    fun resizeStrokes_scales2dShapeAnd1dLineWithUndoRedoAndJsonRoundTrip() {
        val engine = InkEngine()
        val rect = ShapeStrokeGenerator.generate(ShapeKind.RECTANGLE, 100f, 100f, 200f, 160f, 0xFF1565C0L, 4f, 10L)
        val hLine = ShapeStrokeGenerator.generate(ShapeKind.LINE, 100f, 300f, 200f, 300f, 0xFFC62828L, 4f, 20L)
        engine.addStroke(rect)
        engine.addStroke(hLine)

        assertTrue(engine.resizeStrokes(setOf(0), InkBounds(80f, 90f, 380f, 290f)))
        val resizedRect = engine.strokes[0]
        val rb = requireNotNull(resizedRect.boundingBox())
        assertEquals(80f, rb.minX, 0.01f)
        assertEquals(90f, rb.minY, 0.01f)
        assertEquals(380f, rb.maxX, 0.01f)
        assertEquals(290f, rb.maxY, 0.01f)
        assertTrue(resizedRect.isShape)

        // Pure horizontal line stays horizontal and lengthens
        assertTrue(engine.resizeStrokes(setOf(1), InkBounds(50f, 300f, 350f, 300f)))
        val lb = requireNotNull(engine.strokes[1].boundingBox())
        assertEquals(50f, lb.minX, 0.01f)
        assertEquals(350f, lb.maxX, 0.01f)
        assertEquals(300f, lb.minY, 0.01f)
        assertEquals(300f, lb.maxY, 0.01f)

        // JSON codec round-trip preserves resized shape
        val decoded = StrokeJsonCodec.decode(StrokeJsonCodec.encode(engine.strokes))
        assertEquals(engine.strokes.size, decoded.size)
        assertEquals(380f, requireNotNull(decoded[0].boundingBox()).maxX, 0.05f)

        // Invalid / tiny target rejected
        assertFalse(engine.resizeStrokes(setOf(0), InkBounds(100f, 100f, 102f, 102f)))
        assertFalse(engine.resizeStrokes(setOf(0), InkBounds(Float.NaN, 100f, 200f, 200f)))

        // Undo & redo restore exact bounds
        assertTrue(engine.undo())
        assertEquals(200f, requireNotNull(engine.strokes[1].boundingBox()).maxX, 0.01f)
        assertTrue(engine.undo())
        assertEquals(200f, requireNotNull(engine.strokes[0].boundingBox()).maxX, 0.01f)
        assertTrue(engine.redo())
        assertEquals(380f, requireNotNull(engine.strokes[0].boundingBox()).maxX, 0.01f)
    }
}

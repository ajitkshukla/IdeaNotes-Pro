package com.ideanotes.pro.audit.unit

import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.HandwritingRecognizer
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import com.ideanotes.pro.ink.PenGesture
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class InkModulesAdversarialUnitTest {

    // =========================================================================
    // Helper Builders
    // =========================================================================

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        steps: Int = 6,
        startTimeMs: Long = 1_000L,
        stepMs: Long = 10L,
        colorArgb: Long = 0xFF1A1C1EL,
        strokeWidth: Float = 4f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke {
        val pts = (0..steps).map { i ->
            val t = i.toFloat() / steps.coerceAtLeast(1)
            InkPoint(
                x = x1 + (x2 - x1) * t,
                y = y1 + (y2 - y1) * t,
                timestamp = startTimeMs + i * stepMs,
                pressure = 0.5f
            )
        }
        return InkStroke(
            colorArgb = colorArgb,
            strokeWidth = strokeWidth,
            isHighlighter = isHighlighter,
            points = pts,
            isShape = isShape,
            isDrawing = isDrawing
        )
    }

    private fun dotStroke(x: Float, y: Float, timeMs: Long = 1_000L): InkStroke {
        return InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(x, y, timeMs),
                InkPoint(x + 1f, y + 1f, timeMs + 20L)
            )
        )
    }

    // =========================================================================
    // 1. InkModels: StrokeJsonCodec, InkStroke, InkBounds, InkEngine
    // =========================================================================

    @Test
    fun codec_roundTrip_sanitizesNonFinitePointsNegativeWidthAndPreservesModes() {
        val emptyStroke = InkStroke(0xFF000000L, 4f, points = emptyList())
        val singlePointPen = InkStroke(
            colorArgb = 0xFF112233L,
            strokeWidth = -12f,
            isHighlighter = false,
            points = listOf(InkPoint(10f, 20f, 100L, pressure = -2f)),
            isShape = false,
            isDrawing = false
        )
        val mixedNonFiniteHighlighter = InkStroke(
            colorArgb = 0x80FFFF00L,
            strokeWidth = 500f,
            isHighlighter = true,
            points = listOf(
                InkPoint(Float.NaN, 15f, 200L, 0.5f),
                InkPoint(30f, Float.POSITIVE_INFINITY, 205L, 0.5f),
                InkPoint(40f, 50f, 210L, Float.NaN),
                InkPoint(60f, 70f, 220L, 9.5f)
            ),
            isShape = false,
            isDrawing = false
        )
        val shapeAndDrawing = InkStroke(
            colorArgb = 0xFF00FF00L,
            strokeWidth = Float.NaN,
            isHighlighter = false,
            points = listOf(InkPoint(0f, 0f, 300L), InkPoint(100f, 100f, 310L)),
            isShape = true,
            isDrawing = true
        )

        val encoded = StrokeJsonCodec.encode(
            listOf(emptyStroke, singlePointPen, mixedNonFiniteHighlighter, shapeAndDrawing)
        )
        val decoded = StrokeJsonCodec.decode(encoded)

        assertEquals(3, decoded.size)

        // Single-point stroke: negative width clamped to 1f, negative pressure clamped to 0.05f
        assertEquals(1, decoded[0].points.size)
        assertEquals(1f, decoded[0].strokeWidth, 0.001f)
        assertEquals(0.05f, decoded[0].points[0].pressure, 0.001f)
        assertFalse(decoded[0].isHighlighter)

        // Highlighter: non-finite points stripped, huge width clamped to 120f, NaN pressure -> 0.5f, huge pressure -> 2.0f
        assertTrue(decoded[1].isHighlighter)
        assertEquals(120f, decoded[1].strokeWidth, 0.001f)
        assertEquals(2, decoded[1].points.size)
        assertEquals(0.5f, decoded[1].points[0].pressure, 0.001f)
        assertEquals(2.0f, decoded[1].points[1].pressure, 0.001f)

        // Shape + drawing flags preserved, NaN width -> 5f
        assertTrue(decoded[2].isShape)
        assertTrue(decoded[2].isDrawing)
        assertEquals(5f, decoded[2].strokeWidth, 0.001f)

        // Malformed / empty JSON degrades safely
        assertTrue(StrokeJsonCodec.decode("").isEmpty())
        assertTrue(StrokeJsonCodec.decode("   ").isEmpty())
        assertTrue(StrokeJsonCodec.decode("{not-json").isEmpty())
        assertTrue(StrokeJsonCodec.decode("12345").isEmpty())
    }

    @Test
    fun inkStroke_boundingBox_allNonFinitePointsReturnsNull() {
        val nanStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(Float.NaN, Float.NaN, 10L),
                InkPoint(Float.NaN, Float.NaN, 20L)
            )
        )
        // Expected: null (not InkBounds(Infinity, Infinity, -Infinity, -Infinity))
        assertNull(nanStroke.boundingBox())
    }

    @Test
    fun inkEngine_undoRedo_overflowAndUnderflowRespectsMaxHistory() {
        val engine = InkEngine(maxHistorySize = 3)
        assertFalse(engine.canUndo)
        assertFalse(engine.canRedo)
        assertFalse(engine.undo())
        assertFalse(engine.redo())

        // Empty stroke rejected without polluting undo stack
        assertFalse(engine.addStroke(InkStroke(0xFF000000L, 4f, points = emptyList())))
        assertFalse(engine.canUndo)

        // Push 6 strokes into a 3-slot history
        for (i in 0 until 6) {
            assertTrue(engine.addStroke(lineStroke(i * 10f, 0f, i * 10f + 5f, 10f)))
        }
        assertEquals(6, engine.strokes.size)

        // Only 3 undos allowed due to maxHistorySize = 3
        assertTrue(engine.undo())
        assertTrue(engine.undo())
        assertTrue(engine.undo())
        assertEquals(3, engine.strokes.size)
        assertFalse(engine.canUndo)
        assertFalse(engine.undo())

        // Redo 2 times, then add a new stroke which must clear redoStack
        assertTrue(engine.redo())
        assertTrue(engine.redo())
        assertEquals(5, engine.strokes.size)
        assertTrue(engine.canRedo)

        assertTrue(engine.addStroke(lineStroke(500f, 500f, 520f, 520f)))
        assertFalse(engine.canRedo)
        assertFalse(engine.redo())

        // load() resets both undo and redo stacks and strips empty strokes
        engine.load(
            listOf(
                InkStroke(0xFF000000L, 4f, points = emptyList()),
                lineStroke(0f, 0f, 20f, 20f)
            )
        )
        assertEquals(1, engine.strokes.size)
        assertFalse(engine.canUndo)
        assertFalse(engine.canRedo)
    }

    @Test
    fun inkEngine_eraseNearAndEraseInBounds_handlesInvalidInputsAndMidpointHits() {
        val engine = InkEngine()
        engine.addStroke(lineStroke(0f, 0f, 200f, 0f, steps = 1, strokeWidth = 10f))
        engine.addStroke(lineStroke(0f, 200f, 200f, 200f, steps = 1, strokeWidth = 4f))

        // Invalid eraseNear arguments must be no-ops
        assertEquals(0, engine.eraseNear(Float.NaN, 0f, 20f))
        assertEquals(0, engine.eraseNear(100f, Float.POSITIVE_INFINITY, 20f))
        assertEquals(0, engine.eraseNear(100f, 0f, 0f))
        assertEquals(0, engine.eraseNear(100f, 0f, -15f))
        assertEquals(0, engine.eraseNear(100f, 0f, Float.NaN))
        assertEquals(2, engine.strokes.size)

        // Hit the midpoint of the 2-point horizontal segment (x=100, y=14) with radius=10 + halfWidth=5 = 15
        assertEquals(1, engine.eraseNear(100f, 14f, radius = 10f))
        assertEquals(1, engine.strokes.size)

        // Undo restores erased stroke
        assertTrue(engine.undo())
        assertEquals(2, engine.strokes.size)

        // eraseInBounds removes only the bottom stroke
        val removed = engine.eraseInBounds(InkBounds(50f, 195f, 150f, 205f), padding = 2f)
        assertEquals(1, removed)
        assertEquals(1, engine.strokes.size)
    }

    @Test
    fun inkEngine_findOcrStrokeClusterAt_isolatesPendingOcrAndRespectsModes() {
        val engine = InkEngine()
        // 0: pending OCR word part 1
        engine.addStroke(lineStroke(10f, 10f, 40f, 30f))
        // 1: pending OCR word part 2 (nearby within clusterGap = 96f)
        engine.addStroke(lineStroke(60f, 10f, 90f, 30f))
        // 2: overlapping highlighter (must be ignored by OCR cluster)
        engine.addStroke(lineStroke(10f, 15f, 90f, 25f, isHighlighter = true))
        // 3: overlapping shape (must be ignored by OCR cluster)
        engine.addStroke(lineStroke(10f, 10f, 90f, 30f, isShape = true))
        // 4: overlapping locked drawing (must be ignored by OCR cluster)
        engine.addStroke(lineStroke(10f, 10f, 90f, 30f, isDrawing = true))
        // 5: distant pending OCR word (far outside clusterGap)
        engine.addStroke(lineStroke(500f, 500f, 540f, 530f))

        val cluster = engine.findOcrStrokeClusterAt(20f, 20f, hitRadius = 30f, clusterGap = 96f)
        assertEquals(setOf(0, 1), cluster)

        // Invalid parameters return emptySet
        assertTrue(engine.findOcrStrokeClusterAt(Float.NaN, 20f).isEmpty())
        assertTrue(engine.findOcrStrokeClusterAt(20f, 20f, hitRadius = -5f).isEmpty())

        // clearOcrStrokes removes indices 0, 1, 5 while keeping highlighter, shape, and drawing
        assertTrue(engine.clearOcrStrokes())
        assertEquals(3, engine.strokes.size)
        assertTrue(engine.strokes.all { it.isHighlighter || it.isShape || it.isDrawing })

        // Undo and lockPendingOcrStrokesAsInk converts 3 pending OCR strokes to isDrawing = true
        assertTrue(engine.undo())
        assertEquals(3, engine.lockPendingOcrStrokesAsInk())
        assertEquals(0, engine.ocrStrokes().size)
    }

    @Test
    fun inkEngine_deleteRecolorDuplicate_handlesOutOfBoundsAndInvalidDeltas() {
        val engine = InkEngine()
        engine.addStroke(lineStroke(0f, 0f, 50f, 0f, colorArgb = 0xFF000000L))
        engine.addStroke(lineStroke(0f, 50f, 50f, 50f, colorArgb = 0xFF000000L))

        // Out-of-bounds indices safely ignored
        assertEquals(0, engine.deleteStrokes(setOf(-5, 99)))
        assertEquals(1, engine.deleteStrokes(setOf(-1, 1, 42)))
        assertEquals(1, engine.strokes.size)

        // Recoloring to same color is a no-op
        assertFalse(engine.recolorStrokes(setOf(0), 0xFF000000L))
        assertTrue(engine.recolorStrokes(setOf(0, 99), 0xFFFF0000L))
        assertEquals(0xFFFF0000L, engine.strokes[0].colorArgb)

        // Duplicate rejects non-finite delta and out-of-bounds indices
        assertTrue(engine.duplicateStrokes(setOf(0), dx = Float.NaN, dy = 10f).isEmpty())
        assertTrue(engine.duplicateStrokes(setOf(-2, 5)).isEmpty())
        val dupIndices = engine.duplicateStrokes(setOf(0, 99), dx = 30f, dy = 40f)
        assertEquals(setOf(1), dupIndices)
        assertEquals(30f, engine.strokes[1].points.first().x, 0.001f)
        assertEquals(40f, engine.strokes[1].points.first().y, 0.001f)
    }

    @Test
    fun inkEngine_translateStrokes_rejectsNonFiniteSubPixelAndOverflowingDeltas() {
        val engine = InkEngine()
        engine.addStroke(lineStroke(100f, 100f, 200f, 200f))

        // Non-finite and sub-pixel (< 0.5f) deltas must return false
        assertFalse(engine.translateStrokes(setOf(0), Float.NaN, 10f))
        assertFalse(engine.translateStrokes(setOf(0), 10f, Float.POSITIVE_INFINITY))
        assertFalse(engine.translateStrokes(setOf(0), 0.2f, 0.2f))

        // Valid negative delta succeeds
        assertTrue(engine.translateStrokes(setOf(0), -250f, -150f))
        assertEquals(-150f, engine.strokes[0].points.first().x, 0.001f)
        assertEquals(-50f, engine.strokes[0].points.first().y, 0.001f)

        // Huge finite delta that would overflow coordinates to Infinity must not corrupt points
        engine.translateStrokes(setOf(0), Float.MAX_VALUE, Float.MAX_VALUE)
        assertTrue(
            "Translated stroke points must remain finite",
            engine.strokes[0].points.all { it.x.isFinite() && it.y.isFinite() }
        )
    }

    @Test
    fun inkEngine_replaceStrokesAndLock_rejectsEmptyReplacementStrokes() {
        val engine = InkEngine()
        engine.addStroke(lineStroke(0f, 0f, 100f, 0f))

        val emptyReplacement = InkStroke(0xFF000000L, 4f, points = emptyList())
        engine.replaceStrokesAndLock(
            indicesToDelete = emptySet(),
            indicesToLockAsDrawing = emptySet(),
            replacementStrokes = listOf(emptyReplacement)
        )

        // Engine invariant: strokes with empty points must never be stored
        assertTrue(
            "InkEngine must not store empty-point strokes",
            engine.strokes.all { it.points.isNotEmpty() }
        )
    }

    // =========================================================================
    // 2. InkGesturesAndShapes: PenGestureDetector & ShapeStrokeGenerator
    // =========================================================================

    @Test
    fun penGesture_scribble_doesNotFalsePositiveOnCursiveShortWords() {
        // Simulate monotonic left-to-right cursive-like words: "www", "mmm", "this", "He", "it"
        fun cursiveZigZag(peaks: Int, startX: Float, stepX: Float, baseY: Float, ampY: Float): List<InkPoint> {
            val pts = mutableListOf<InkPoint>()
            var x = startX
            var t = 1_000L
            for (i in 0 until peaks * 4) {
                val y = if (i % 2 == 0) baseY - ampY else baseY + ampY
                pts.add(InkPoint(x, y, t))
                x += stepX
                t += 15L
            }
            return pts
        }

        val wwwPoints = cursiveZigZag(peaks = 6, startX = 10f, stepX = 6f, baseY = 50f, ampY = 14f)
        val mmmPoints = cursiveZigZag(peaks = 6, startX = 10f, stepX = 7f, baseY = 50f, ampY = 15f)
        val thisPoints = cursiveZigZag(peaks = 5, startX = 10f, stepX = 8f, baseY = 50f, ampY = 18f)
        val hePoints = listOf(
            InkPoint(10f, 10f, 1000L), InkPoint(10f, 50f, 1020L),
            InkPoint(10f, 30f, 1040L), InkPoint(30f, 30f, 1060L),
            InkPoint(30f, 10f, 1080L), InkPoint(30f, 50f, 1100L),
            InkPoint(42f, 40f, 1120L), InkPoint(54f, 36f, 1140L),
            InkPoint(46f, 32f, 1160L), InkPoint(44f, 48f, 1180L),
            InkPoint(58f, 48f, 1200L)
        )
        val itPoints = listOf(
            InkPoint(10f, 25f, 1000L), InkPoint(10f, 50f, 1020L),
            InkPoint(18f, 48f, 1040L), InkPoint(26f, 15f, 1060L),
            InkPoint(26f, 50f, 1080L), InkPoint(34f, 48f, 1100L),
            InkPoint(20f, 28f, 1120L), InkPoint(34f, 28f, 1140L)
        )

        assertNull("Cursive 'www' must not trigger scribble", PenGestureDetector.detectScribble(wwwPoints))
        assertNull("Cursive 'mmm' must not trigger scribble", PenGestureDetector.detectScribble(mmmPoints))
        assertNull("Cursive 'this' must not trigger scribble", PenGestureDetector.detectScribble(thisPoints))
        assertNull("Word 'He' must not trigger scribble", PenGestureDetector.detectScribble(hePoints))
        assertNull("Word 'it' must not trigger scribble", PenGestureDetector.detectScribble(itPoints))
    }

    @Test
    fun penGesture_scribble_detectsDenseBackAndForthAt144HzSubPixelSpacing() {
        // 144Hz (~7ms/sample) with 0.8px per sample (< 1.5px deltaThreshold), 5 passes (4 reversals)
        val pts = mutableListOf<InkPoint>()
        var x = 100f
        var y = 60f
        var t = 1_000L
        val passes = 5
        val samplesPerPass = 50 // 50 * 0.8px = 40px width; 250 * 7ms = 1750ms <= 2600ms
        for (p in 0 until passes) {
            val dir = if (p % 2 == 0) 1f else -1f
            for (s in 0 until samplesPerPass) {
                pts.add(InkPoint(x, y, t))
                x += dir * 0.8f
                y += 0.04f
                t += 7L
            }
        }
        pts.add(InkPoint(x, y, t))

        val bounds = PenGestureDetector.detectScribble(pts, compactMode = false)
        assertNotNull("144Hz sub-pixel scribble must be detected", bounds)
        assertEquals(100f, bounds!!.minX, 1f)
        assertEquals(140f, bounds.maxX, 1f)
    }

    @Test
    fun penGesture_scribble_rejects3PassInBothModesAndAccepts4PassCompactCellScratchOut() {
        // 1. 3-pass S-like stroke (2 reversals) across 25px width must be REJECTED in both modes
        val threePassPts = mutableListOf<InkPoint>()
        var t3 = 1_000L
        val xs3 = listOf(20f, 45f, 20f, 45f)
        val totalSteps3 = (xs3.size - 1) * 8
        var stepIdx3 = 0
        for (seg in 0 until xs3.size - 1) {
            val xStart = xs3[seg]
            val xEnd = xs3[seg + 1]
            for (k in 0 until 8) {
                val frac = k / 8f
                val y = 30f + 10f * (stepIdx3.toFloat() / totalSteps3)
                threePassPts.add(InkPoint(xStart + (xEnd - xStart) * frac, y, t3))
                t3 += 10L
                stepIdx3++
            }
        }
        threePassPts.add(InkPoint(45f, 40f, t3))
        val threePassStroke = InkStroke(0xFF000000L, 4f, points = threePassPts)

        assertNull(
            "3-pass S-like stroke must be rejected in compact mode",
            PenGestureDetector.detectScribble(threePassStroke, compactMode = true)
        )
        assertNull(
            "3-pass S-like stroke must be rejected in normal mode",
            PenGestureDetector.detectScribble(threePassStroke, compactMode = false)
        )

        // 2. Genuine 4-pass compact table-cell scratch-out (width = 25px, height = 10px, 3 reversals)
        // must be ACCEPTED in compactMode = true (>= 24px) and REJECTED in compactMode = false (< 28px)
        val fourPassPts = mutableListOf<InkPoint>()
        var t4 = 2_000L
        val xs4 = listOf(20f, 45f, 20f, 45f, 20f)
        val totalSteps4 = (xs4.size - 1) * 8
        var stepIdx4 = 0
        for (seg in 0 until xs4.size - 1) {
            val xStart = xs4[seg]
            val xEnd = xs4[seg + 1]
            for (k in 0 until 8) {
                val frac = k / 8f
                val y = 30f + 10f * (stepIdx4.toFloat() / totalSteps4)
                fourPassPts.add(InkPoint(xStart + (xEnd - xStart) * frac, y, t4))
                t4 += 10L
                stepIdx4++
            }
        }
        fourPassPts.add(InkPoint(20f, 40f, t4))
        val fourPassStroke = InkStroke(0xFF000000L, 4f, points = fourPassPts)

        val compactBounds = PenGestureDetector.detectScribble(fourPassStroke, compactMode = true)
        assertNotNull(
            "Compact mode must accept 4-pass compact table-cell scratch-out (width = 25px, height = 10px)",
            compactBounds
        )
        assertEquals(25f, compactBounds!!.width, 0.01f)
        assertEquals(10f, compactBounds.height, 0.01f)
        assertNull(
            "Normal mode must reject 25px-wide scratch-out (< 28px minimum span)",
            PenGestureDetector.detectScribble(fourPassStroke, compactMode = false)
        )

        // Duration > 2600ms must be rejected even in compact mode
        val slowPts = fourPassPts.mapIndexed { idx, pt -> pt.copy(timestamp = 2_000L + idx * 150L) }
        assertNull(PenGestureDetector.detectScribble(slowPts, compactMode = true))

        // Fewer than 8 points must be rejected
        assertNull(PenGestureDetector.detectScribble(fourPassPts.take(7), compactMode = true))
    }

    @Test
    fun penGesture_shortcuts_detectsNewLineCaretAndSpaceAndRejectsEdgeGeometries() {
        // 1. Valid InsertNewLine (↵): down 60px then left 70px
        val newLinePts = listOf(
            InkPoint(200f, 100f, 1000L),
            InkPoint(200f, 130f, 1010L),
            InkPoint(200f, 160f, 1020L),
            InkPoint(165f, 160f, 1030L),
            InkPoint(130f, 160f, 1040L)
        )
        val nl = PenGestureDetector.detectPenShortcutOverText(newLinePts)
        assertTrue("Expected InsertNewLine, got $nl", nl is PenGesture.InsertNewLine)

        // 2. Valid InsertCaret (^): rise to peak then drop
        val caretPts = listOf(
            InkPoint(100f, 160f, 1000L),
            InkPoint(115f, 140f, 1010L),
            InkPoint(130f, 120f, 1020L),
            InkPoint(145f, 140f, 1030L),
            InkPoint(160f, 160f, 1040L)
        )
        val caret = PenGestureDetector.detectPenShortcutOverText(caretPts)
        assertTrue("Expected InsertCaret, got $caret", caret is PenGesture.InsertCaret)

        // 3. Valid InsertSpace (|): downward vertical stroke (dy = 80px)
        val spacePts = listOf(
            InkPoint(100f, 100f, 1000L),
            InkPoint(101f, 140f, 1010L),
            InkPoint(100f, 180f, 1020L)
        )
        val space = PenGestureDetector.detectPenShortcutOverText(spacePts)
        assertTrue("Expected InsertSpace, got $space", space is PenGesture.InsertSpace)

        // 4. Adversarial edge geometries that must NOT trigger shortcuts
        val horizontalStrikethrough = listOf(
            InkPoint(50f, 100f, 1000L),
            InkPoint(150f, 100f, 1010L),
            InkPoint(250f, 100f, 1020L)
        )
        val upsideDownV = listOf(
            InkPoint(100f, 100f, 1000L),
            InkPoint(130f, 150f, 1010L),
            InkPoint(160f, 100f, 1020L)
        )
        val rightTurnL = listOf(
            InkPoint(100f, 100f, 1000L),
            InkPoint(100f, 160f, 1010L),
            InkPoint(170f, 160f, 1020L)
        )
        val closedCircle = (0..36).map { i ->
            val a = 2.0 * PI * i / 36.0
            InkPoint(150f + (40f * cos(a)).toFloat(), 150f + (40f * sin(a)).toFloat(), 1000L + i * 5L)
        }
        val tooShortVertical = listOf(
            InkPoint(100f, 100f, 1000L),
            InkPoint(100f, 110f, 1010L),
            InkPoint(100f, 120f, 1020L)
        )
        val twoPointsOnly = listOf(InkPoint(100f, 100f, 1000L), InkPoint(100f, 180f, 1010L))

        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(horizontalStrikethrough))
        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(upsideDownV))
        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(rightTurnL))
        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(closedCircle))
        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(tooShortVertical))
        assertEquals(PenGesture.None, PenGestureDetector.detectPenShortcutOverText(twoPointsOnly))
    }

    @Test
    fun shapeGenerator_allKinds_produceExpectedGeometryAndShapeFlag() {
        val line = ShapeStrokeGenerator.generate(ShapeKind.LINE, 0f, 0f, 100f, 50f, 0xFF000000L, 4f, 100L)
        assertTrue(line.isShape)
        assertFalse(line.isHighlighter)
        assertEquals(2, line.points.size)

        val rect = ShapeStrokeGenerator.generate(ShapeKind.RECTANGLE, 10f, 20f, 110f, 80f, 0xFF000000L, 4f, 100L)
        assertEquals(5, rect.points.size)
        assertEquals(rect.points.first().x, rect.points.last().x, 0.001f)
        assertEquals(rect.points.first().y, rect.points.last().y, 0.001f)

        val tri = ShapeStrokeGenerator.generate(ShapeKind.TRIANGLE, 10f, 20f, 110f, 80f, 0xFF000000L, 4f, 100L)
        assertEquals(4, tri.points.size)
        assertEquals(60f, tri.points.first().x, 0.001f)
        assertEquals(tri.points.first().x, tri.points.last().x, 0.001f)

        val circle = ShapeStrokeGenerator.generate(ShapeKind.CIRCLE, 0f, 0f, 100f, 60f, 0xFF000000L, 4f, 100L)
        assertEquals(37, circle.points.size)
        val cBox = circle.boundingBox()!!
        assertEquals(0f, cBox.minX, 0.5f)
        assertEquals(100f, cBox.maxX, 0.5f)
        assertEquals(0f, cBox.minY, 0.5f)
        assertEquals(60f, cBox.maxY, 0.5f)

        val arrow = ShapeStrokeGenerator.generate(ShapeKind.ARROW, 0f, 0f, 100f, 0f, 0xFF000000L, 4f, 100L)
        assertEquals(5, arrow.points.size)
        assertEquals(100f, arrow.points[1].x, 0.001f)
    }

    @Test
    fun shapeGenerator_degenerateZeroLengthArrow_shouldNotSpawnPhantomArrowhead() {
        val zeroArrow = ShapeStrokeGenerator.generate(
            kind = ShapeKind.ARROW,
            startX = 100f,
            startY = 100f,
            endX = 100f,
            endY = 100f,
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            timestamp = 100L
        )
        val box = zeroArrow.boundingBox()!!
        assertEquals(
            "Zero-length arrow should have zero bounding width",
            0f,
            box.width,
            0.001f
        )
        assertEquals(
            "Zero-length arrow should have zero bounding height",
            0f,
            box.height,
            0.001f
        )
    }

    @Test
    fun shapeGenerator_generateTable_clampsDimensionsAndProducesExactGridLines() {
        val bounds = InkBounds(10f, 20f, 310f, 220f)
        val table2x3 = ShapeStrokeGenerator.generateTable(bounds, rows = 2, cols = 3, colorArgb = 0xFF000000L, strokeWidth = 3f)
        assertEquals((2 + 1) + (3 + 1), table2x3.size)
        assertTrue(table2x3.all { it.isShape && it.points.size == 2 })

        // Extreme dimensions clamped to [1, 12]
        val clamped = ShapeStrokeGenerator.generateTable(bounds, rows = 0, cols = 99, colorArgb = 0xFF000000L, strokeWidth = 3f)
        assertEquals((1 + 1) + (12 + 1), clamped.size)
    }

    // =========================================================================
    // 3. LassoSelectionHelper
    // =========================================================================

    @Test
    fun lasso_isPointInPolygon_concaveLShapeAndSelfIntersectingBowtie() {
        // Concave L-shape: (0,0)-(100,0)-(100,40)-(40,40)-(40,100)-(0,100)
        val lPoly = listOf(
            InkPoint(0f, 0f, 1L),
            InkPoint(100f, 0f, 2L),
            InkPoint(100f, 40f, 3L),
            InkPoint(40f, 40f, 4L),
            InkPoint(40f, 100f, 5L),
            InkPoint(0f, 100f, 6L)
        )
        assertTrue(LassoSelectionHelper.isPointInPolygon(20f, 20f, lPoly))
        assertTrue(LassoSelectionHelper.isPointInPolygon(80f, 20f, lPoly))
        assertTrue(LassoSelectionHelper.isPointInPolygon(20f, 80f, lPoly))
        assertFalse("Concave notch must be outside", LassoSelectionHelper.isPointInPolygon(70f, 70f, lPoly))
        assertFalse(LassoSelectionHelper.isPointInPolygon(-5f, 50f, lPoly))

        // Self-intersecting bowtie: (0,0)-(100,100)-(100,0)-(0,100)
        val bowtie = listOf(
            InkPoint(0f, 0f, 1L),
            InkPoint(100f, 100f, 2L),
            InkPoint(100f, 0f, 3L),
            InkPoint(0f, 100f, 4L)
        )
        assertTrue(LassoSelectionHelper.isPointInPolygon(15f, 50f, bowtie))
        assertTrue(LassoSelectionHelper.isPointInPolygon(85f, 50f, bowtie))
        assertFalse(LassoSelectionHelper.isPointInPolygon(50f, 10f, bowtie))
        assertFalse(LassoSelectionHelper.isPointInPolygon(50f, 90f, bowtie))

        // Degenerate polygons and non-finite coordinates
        assertFalse(LassoSelectionHelper.isPointInPolygon(10f, 10f, emptyList()))
        assertFalse(LassoSelectionHelper.isPointInPolygon(10f, 10f, lPoly.take(2)))
        assertFalse(LassoSelectionHelper.isPointInPolygon(Float.NaN, 20f, lPoly))
        assertFalse(LassoSelectionHelper.isPointInPolygon(20f, Float.POSITIVE_INFINITY, lPoly))
    }

    @Test
    fun lasso_computeLassoBounds_allNonFiniteVerticesReturnsNull() {
        val nanPoly = listOf(
            InkPoint(Float.NaN, Float.NaN, 1L),
            InkPoint(Float.NaN, Float.NaN, 2L),
            InkPoint(Float.NaN, Float.NaN, 3L),
            InkPoint(Float.NaN, Float.NaN, 4L)
        )
        assertNull(LassoSelectionHelper.computeLassoBounds(nanPoly))
    }

    @Test
    fun lasso_findCharRangeInLasso_ignoresWhitespaceNullCentersAndLengthMismatch() {
        val boxLasso = listOf(
            InkPoint(45f, 0f, 1L),
            InkPoint(115f, 0f, 2L),
            InkPoint(115f, 40f, 3L),
            InkPoint(45f, 40f, 4L)
        )
        val text = "Hi \nWorld"
        val centers: List<Pair<Float, Float>?> = listOf(
            10f to 20f, // H (outside)
            25f to 20f, // i (outside)
            50f to 20f, // ' ' (inside, whitespace -> ignored)
            null,       // '\n' (null center -> ignored)
            60f to 20f, // W (inside)
            80f to 20f, // o (inside)
            100f to 20f,// r (inside)
            140f to 20f,// l (outside)
            160f to 20f // d (outside)
        )

        val range = LassoSelectionHelper.findCharRangeInLasso(text, centers, boxLasso)
        assertEquals(4 to 7, range)
        assertEquals("Wor", text.substring(range!!.first, range.second))

        // Length mismatch returns null
        assertNull(LassoSelectionHelper.findCharRangeInLasso(text, centers.dropLast(1), boxLasso))
        // Whitespace-only inside lasso returns null
        val spaceOnlyLasso = listOf(
            InkPoint(45f, 0f, 1L),
            InkPoint(55f, 0f, 2L),
            InkPoint(55f, 40f, 3L),
            InkPoint(45f, 40f, 4L)
        )
        assertNull(LassoSelectionHelper.findCharRangeInLasso(text, centers, spaceOnlyLasso))
    }

    @Test
    fun lasso_findStrokesInLasso_centerAndFortyPercentThresholdAndSelectionBounds() {
        val lasso = listOf(
            InkPoint(0f, 0f, 1L),
            InkPoint(100f, 0f, 2L),
            InkPoint(100f, 100f, 3L),
            InkPoint(0f, 100f, 4L)
        )
        // Stroke 0: fully inside
        val insideStroke = lineStroke(20f, 20f, 80f, 80f, steps = 4)
        // Stroke 1: center at (150, 50) outside, 2 of 5 points inside (exact 40% threshold -> selected)
        val fortyPctStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(50f, 50f, 1L),
                InkPoint(80f, 50f, 2L),
                InkPoint(150f, 50f, 3L),
                InkPoint(200f, 50f, 4L),
                InkPoint(250f, 50f, 5L)
            )
        )
        // Stroke 2: center outside, only 1 of 5 points inside (20% < 40% -> NOT selected)
        val twentyPctStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(50f, 50f, 1L),
                InkPoint(120f, 50f, 2L),
                InkPoint(150f, 50f, 3L),
                InkPoint(200f, 50f, 4L),
                InkPoint(250f, 50f, 5L)
            )
        )

        val strokes = listOf(insideStroke, fortyPctStroke, twentyPctStroke)
        val selected = LassoSelectionHelper.findStrokesInLasso(strokes, lasso)
        assertEquals(setOf(0, 1), selected)

        val union = LassoSelectionHelper.computeSelectionBounds(strokes, setOf(0, 1, 99, -1))
        assertNotNull(union)
        assertEquals(20f, union!!.minX, 0.001f)
        assertEquals(250f, union.maxX, 0.001f)
        assertEquals(20f, union.minY, 0.001f)
        assertEquals(80f, union.maxY, 0.001f)
    }

    @Test
    fun lasso_computePageCount_handlesInvalidAndExtremeInputs() {
        assertEquals(1, LassoSelectionHelper.computePageCount(0f, 1000f))
        assertEquals(2, LassoSelectionHelper.computePageCount(950f, 1000f)) // (950 + 120) / 1000 = 1.07 -> 2
        assertEquals(3, LassoSelectionHelper.computePageCount(100f, 0f, minPages = 3))
        assertEquals(2, LassoSelectionHelper.computePageCount(100f, Float.NaN, minPages = 2))
        assertEquals(1, LassoSelectionHelper.computePageCount(-500f, 1000f, minPages = 0))
        assertEquals(30, LassoSelectionHelper.computePageCount(Float.MAX_VALUE, 1000f))
        assertEquals(30, LassoSelectionHelper.computePageCount(100f, 1000f, minPages = 100))
    }

    // =========================================================================
    // 4. HandDrawnTableDetector
    // =========================================================================

    @Test
    fun tableDetector_rejects1x1BoxTinyNoiseAndTooFewStrokes() {
        // 1x1 framed box (only 4 perimeter lines, 0 interior dividers) -> must NOT detect
        val box1x1 = listOf(
            lineStroke(0f, 0f, 300f, 0f),
            lineStroke(0f, 200f, 300f, 200f),
            lineStroke(0f, 0f, 0f, 200f),
            lineStroke(300f, 0f, 300f, 200f)
        )
        assertNull("1x1 box must not be detected as a table", HandDrawnTableDetector.detectTable(box1x1))

        // Tiny 50x40 2x2 grid (below 80x60 minimum) -> must NOT detect
        val tiny2x2 = listOf(
            lineStroke(0f, 0f, 50f, 0f),
            lineStroke(0f, 20f, 50f, 20f),
            lineStroke(0f, 40f, 50f, 40f),
            lineStroke(0f, 0f, 0f, 40f),
            lineStroke(25f, 0f, 25f, 40f),
            lineStroke(50f, 0f, 50f, 40f)
        )
        assertNull("Tiny noise box must not be detected", HandDrawnTableDetector.detectTable(tiny2x2))

        // Fewer than 3 strokes -> must NOT detect
        assertNull(HandDrawnTableDetector.detectTable(box1x1.take(2)))
    }

    @Test
    fun tableDetector_detects2x2And3x4WithUnevenColumnsAndSloppyLines() {
        // Clean 2x2 framed table
        val grid2x2 = listOf(
            lineStroke(0f, 0f, 300f, 0f),
            lineStroke(0f, 100f, 300f, 100f),
            lineStroke(0f, 200f, 300f, 200f),
            lineStroke(0f, 0f, 0f, 200f),
            lineStroke(150f, 0f, 150f, 200f),
            lineStroke(300f, 0f, 300f, 200f)
        )
        val detected2x2 = HandDrawnTableDetector.detect(grid2x2)
        assertNotNull(detected2x2)
        assertEquals(2, detected2x2!!.rows)
        assertEquals(2, detected2x2.cols)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), detected2x2.gridStrokeIndices)

        // 3x4 table with uneven columns (x = 0, 60, 200, 280, 400) and slightly tilted lines
        val grid3x4 = listOf(
            // 4 horizontal lines (slightly tilted by ~10px over 400px)
            lineStroke(0f, 0f, 400f, 8f),
            lineStroke(0f, 102f, 400f, 96f),
            lineStroke(0f, 198f, 400f, 206f),
            lineStroke(0f, 300f, 400f, 294f),
            // 5 vertical lines with uneven spacing
            lineStroke(0f, 0f, 4f, 300f),
            lineStroke(60f, 0f, 64f, 300f),
            lineStroke(200f, 0f, 196f, 300f),
            lineStroke(280f, 0f, 284f, 300f),
            lineStroke(400f, 0f, 396f, 300f)
        )
        val detected3x4 = HandDrawnTableDetector.detectTable(grid3x4)
        assertNotNull("Uneven 3x4 sloppy table should be detected", detected3x4)
        assertEquals(3, detected3x4!!.rows)
        assertEquals(4, detected3x4.cols)
        assertEquals(4, detected3x4.rowBounds.size)
        assertEquals(5, detected3x4.colBounds.size)
        // Verify uneven column dividers are preserved (not forced equal)
        assertTrue(detected3x4.colBounds[1] < 80f)
        assertTrue(detected3x4.colBounds[2] in 180f..220f)
    }

    @Test
    fun tableDetector_detectsContinuousMultiSegmentBorderStrokes() {
        // Single continuous closed rectangle border + 1 interior H + 1 interior V (3 strokes total)
        val closedBorder = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(0f, 0f, 100L),
                InkPoint(300f, 0f, 120L),
                InkPoint(300f, 200f, 140L),
                InkPoint(0f, 200f, 160L),
                InkPoint(0f, 0f, 180L)
            )
        )
        val interiorH = lineStroke(0f, 100f, 300f, 100f)
        val interiorV = lineStroke(150f, 0f, 150f, 200f)

        val detected = HandDrawnTableDetector.detectTable(listOf(closedBorder, interiorH, interiorV))
        assertNotNull("Continuous closed border + interior dividers must detect 2x2", detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
        assertEquals(setOf(0, 1, 2), detected.gridStrokeIndices)
    }

    @Test
    fun tableDetector_separatesInCellHandwritingAndMapsToExactCells() {
        val strokes = mutableListOf(
            // 0..5: 2x2 grid (0..300 x 0..200)
            lineStroke(0f, 0f, 300f, 0f),
            lineStroke(0f, 100f, 300f, 100f),
            lineStroke(0f, 200f, 300f, 200f),
            lineStroke(0f, 0f, 0f, 200f),
            lineStroke(150f, 0f, 150f, 200f),
            lineStroke(300f, 0f, 300f, 200f),
            // 6: handwriting in cell (0, 0)
            lineStroke(30f, 40f, 70f, 60f),
            // 7: handwriting in cell (0, 1)
            lineStroke(180f, 40f, 220f, 60f),
            // 8: handwriting in cell (1, 0)
            lineStroke(30f, 140f, 70f, 160f),
            // 9: handwriting in cell (1, 1)
            lineStroke(180f, 140f, 220f, 160f)
        )

        val detected = HandDrawnTableDetector.detectTable(strokes)
        assertNotNull(detected)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), detected!!.gridStrokeIndices)
        assertEquals(listOf(6), detected.cellStrokeIndices[0 to 0])
        assertEquals(listOf(7), detected.cellStrokeIndices[0 to 1])
        assertEquals(listOf(8), detected.cellStrokeIndices[1 to 0])
        assertEquals(listOf(9), detected.cellStrokeIndices[1 to 1])
        assertEquals(10, detected.strokeCount)
    }

    @Test
    fun tableDetector_buildMarkdownTable_sanitizesPipesNewlinesAndHandlesDefaultHeaders() {
        val emptyMd = HandDrawnTableDetector.buildMarkdownTable(rows = 2, cols = 2)
        assertTrue(emptyMd.startsWith("| Col 1 | Col 2 |\n| --- | --- |"))

        val populatedMd = HandDrawnTableDetector.toMarkdownTable(
            rows = 2,
            cols = 2,
            cellTexts = mapOf(
                (0 to 0) to "Item | Name",
                (0 to 1) to "Qty\n(pcs)",
                (1 to 0) to "Apple",
                (1 to 1) to "5\r\nboxes"
            )
        )
        val lines = populatedMd.lines()
        assertEquals(3, lines.size)
        assertEquals("| Item \\| Name | Qty (pcs) |", lines[0])
        assertEquals("| --- | --- |", lines[1])
        assertEquals("| Apple | 5  boxes |", lines[2])
    }

    // =========================================================================
    // 5. StylusDoubleTapDetector
    // =========================================================================

    @Test
    fun doubleTap_doesNotFalseTriggerOnCompactCellWordsWithDotsAndPunctuation() {
        val detector = StylusDoubleTapDetector()

        // Writing "this": 't' stem (stroke), 'h' (stroke), 'i' stem (stroke), 'i' dot (FIRST_TAP), 's' (stroke)
        val letterT = lineStroke(10f, 10f, 10f, 35f)
        val letterH = lineStroke(20f, 10f, 32f, 35f)
        val letterIStem = lineStroke(40f, 20f, 40f, 35f)
        val letterIDot = dotStroke(40f, 12f, timeMs = 1300L)
        val letterS = lineStroke(50f, 20f, 62f, 35f)

        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(letterT, 10f, 10f, 1000L, 1080L, 25f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(letterH, 20f, 10f, 1100L, 1180L, 28f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(letterIStem, 40f, 20f, 1200L, 1250L, 15f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(letterIDot, 40f, 12f, 1300L, 1330L, 1.5f, hasPendingHandwriting = true)
        )
        // Next letter 's' immediately disarms the pending dot tap
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(letterS, 50f, 20f, 1400L, 1480L, 19f, hasPendingHandwriting = true)
        )

        // Punctuation: comma (span 8px >= 6px) -> STROKE; period (single dot) -> FIRST_TAP only
        val comma = lineStroke(70f, 32f, 68f, 40f)
        val period = dotStroke(80f, 35f, timeMs = 1600L)
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(comma, 70f, 32f, 1520L, 1560L, 8.2f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(period, 80f, 35f, 1600L, 1625L, 1f, hasPendingHandwriting = true)
        )
    }

    @Test
    fun doubleTap_rejectsSlowDriftingAndNoHandwritingAndHandlesRapidTripleTap() {
        val detector = StylusDoubleTapDetector()
        val tap = dotStroke(100f, 100f)

        // No pending handwriting -> always STROKE
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(tap, 100f, 100f, 1000L, 1030L, 1f, hasPendingHandwriting = false)
        )
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(tap, 100f, 100f, 1100L, 1130L, 1f, hasPendingHandwriting = false)
        )

        // Slow tap (> 180ms) -> STROKE
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(tap, 100f, 100f, 2000L, 2220L, 1f, hasPendingHandwriting = true)
        )

        // First tap arms, second tap outside 340ms window re-arms as FIRST_TAP
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(tap, 100f, 100f, 3000L, 3040L, 1f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(tap, 100f, 100f, 3500L, 3540L, 1f, hasPendingHandwriting = true)
        )

        // Drifting second tap (> 28px slop) re-arms as FIRST_TAP
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(dotStroke(140f, 100f), 140f, 100f, 3600L, 3630L, 1f, hasPendingHandwriting = true)
        )

        // Explicit reset disarms pending FIRST_TAP
        detector.reset()

        // Rapid triple-tap: 1 -> FIRST_TAP, 2 -> DOUBLE_TAP (resets), 3 -> FIRST_TAP
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(tap, 100f, 100f, 4000L, 4025L, 1f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.DOUBLE_TAP,
            detector.evaluateStroke(tap, 105f, 102f, 4120L, 4145L, 1f, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(tap, 104f, 101f, 4220L, 4245L, 1f, hasPendingHandwriting = true)
        )
    }

    @Test
    fun doubleTap_rejectsInvertedTimestampsAndNonFiniteCoordinates() {
        val detector = StylusDoubleTapDetector()
        val tap = dotStroke(50f, 50f)

        // Inverted timestamp (upTimeMs < downTimeMs) -> STROKE
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(tap, 50f, 50f, 2000L, 1950L, 1f, hasPendingHandwriting = true)
        )

        // Non-finite downX/downY must be rejected as STROKE and must not arm a poisoned FIRST_TAP
        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(tap, Float.NaN, 50f, 3000L, 3020L, 1f, hasPendingHandwriting = true)
        )
    }

    // =========================================================================
    // 6. HandwritingRecognitionService / HandwritingRecognizer
    // =========================================================================

    @Test
    fun handwritingService_recognizeTableCells_sortsRowMajorSkipsOutOfBoundsAndHandlesErrors() = runTest {
        val fakeService = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                val x = strokes.first().points.first().x
                return when {
                    x < 50f -> Result.success("  Alpha  ")
                    x < 150f -> Result.success("Beta")
                    x < 250f -> Result.failure(IllegalStateException("OCR failure"))
                    else -> Result.success("   ")
                }
            }
        }

        val allStrokes = listOf(
            lineStroke(10f, 10f, 30f, 20f),   // 0 -> "Alpha"
            lineStroke(100f, 10f, 120f, 20f), // 1 -> "Beta"
            lineStroke(200f, 10f, 220f, 20f), // 2 -> failure
            lineStroke(300f, 10f, 320f, 20f)  // 3 -> blank
        )

        val table = DetectedTable(
            rows = 2,
            cols = 2,
            bounds = InkBounds(0f, 0f, 400f, 200f),
            cellStrokeIndices = mapOf(
                (1 to 1) to listOf(3),
                (1 to 0) to listOf(2),
                (0 to 1) to listOf(1, 999), // includes out-of-bounds index 999
                (0 to 0) to listOf(0)
            )
        )

        val cellMap = fakeService.recognizeTableCells(table, allStrokes)
        assertEquals(listOf(0 to 0, 0 to 1), cellMap.keys.toList())
        assertEquals("Alpha", cellMap[0 to 0])
        assertEquals("Beta", cellMap[0 to 1])

        // Empty table or empty strokes returns emptyMap
        assertTrue(fakeService.recognizeTableCells(table, emptyList()).isEmpty())
        assertTrue(
            fakeService.recognizeTableCells(
                table.copy(cellStrokeIndices = emptyMap()),
                allStrokes
            ).isEmpty()
        )
    }

    @Test
    fun handwritingRecognizer_recognize_returnsEmptySuccessWithoutMlKitForNonOcrOrEmptyStrokes() = runTest {
        val recognizer = HandwritingRecognizer("en-US")

        val emptyResult = recognizer.recognize(emptyList())
        assertTrue(emptyResult.isSuccess)
        assertEquals("", emptyResult.getOrNull())

        val nonOcrStrokes = listOf(
            lineStroke(0f, 0f, 50f, 50f, isShape = true),
            lineStroke(0f, 0f, 50f, 50f, isHighlighter = true),
            lineStroke(0f, 0f, 50f, 50f, isDrawing = true)
        )
        val nonOcrResult = recognizer.recognize(nonOcrStrokes)
        assertTrue(nonOcrResult.isSuccess)
        assertEquals("", nonOcrResult.getOrNull())
    }
}

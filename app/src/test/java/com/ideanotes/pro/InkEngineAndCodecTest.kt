package com.ideanotes.pro

import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkEngineAndCodecTest {

    private fun sampleStroke(
        colorArgb: Long = 0xFF1A1C1EL,
        width: Float = 6f,
        isHighlighter: Boolean = false,
        points: List<InkPoint> = listOf(
            InkPoint(x = 10f, y = 20f, timestamp = 1000L, pressure = 0.6f),
            InkPoint(x = 50f, y = 20f, timestamp = 1016L, pressure = 0.8f)
        )
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = width,
        isHighlighter = isHighlighter,
        points = points
    )

    // --- StrokeJsonCodec tests ---

    @Test
    fun codec_v1RoundTrip_preservesStrokesAndSchemaVersion() {
        val penStroke = sampleStroke(
            colorArgb = 0xFF1E88E5L,
            width = 8.5f,
            isHighlighter = false,
            points = listOf(
                InkPoint(12.5f, 34.25f, 1700000000001L, 0.45f),
                InkPoint(48.0f, 64.75f, 1700000000025L, 0.95f)
            )
        )
        val highlighterStroke = sampleStroke(
            colorArgb = 0x66FFEE58L,
            width = 24f,
            isHighlighter = true,
            points = listOf(
                InkPoint(100f, 120f, 1700000000100L, 1.0f),
                InkPoint(200f, 120f, 1700000000140L, 1.0f)
            )
        )

        val encoded = StrokeJsonCodec.encode(listOf(penStroke, highlighterStroke))
        val root = JSONObject(encoded)
        assertEquals(1, root.getInt("v"))
        assertEquals(2, root.getJSONArray("strokes").length())

        val decoded = StrokeJsonCodec.decode(encoded)
        assertEquals(2, decoded.size)

        assertEquals(penStroke.colorArgb, decoded[0].colorArgb)
        assertEquals(penStroke.strokeWidth, decoded[0].strokeWidth, 0.001f)
        assertFalse(decoded[0].isHighlighter)
        assertEquals(2, decoded[0].points.size)
        assertEquals(12.5f, decoded[0].points[0].x, 0.001f)
        assertEquals(34.25f, decoded[0].points[0].y, 0.001f)
        assertEquals(1700000000001L, decoded[0].points[0].timestamp)
        assertEquals(0.45f, decoded[0].points[0].pressure, 0.001f)

        assertEquals(highlighterStroke.colorArgb, decoded[1].colorArgb)
        assertEquals(24f, decoded[1].strokeWidth, 0.001f)
        assertTrue(decoded[1].isHighlighter)
    }

    @Test
    fun codec_decodesLegacyTopLevelJsonArray() {
        val legacyJson = """
            [
              {
                "c": 4279901214,
                "w": 4.5,
                "h": false,
                "pts": [
                  {"x": 5.0, "y": 15.0, "t": 100, "p": 0.7},
                  {"x": 25.0, "y": 35.0, "t": 120, "p": 0.9}
                ]
              }
            ]
        """.trimIndent()

        val decoded = StrokeJsonCodec.decode(legacyJson)
        assertEquals(1, decoded.size)
        val stroke = decoded.first()
        assertEquals(4279901214L, stroke.colorArgb)
        assertEquals(4.5f, stroke.strokeWidth, 0.001f)
        assertFalse(stroke.isHighlighter)
        assertEquals(2, stroke.points.size)
        assertEquals(25.0f, stroke.points[1].x, 0.001f)
        assertEquals(120L, stroke.points[1].timestamp)
    }

    @Test
    fun codec_sanitizesNonFiniteCoordinatesWidthAndPressure() {
        val dirtyStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = Float.NaN,
            isHighlighter = false,
            points = listOf(
                InkPoint(Float.NaN, 10f, 100L, 0.5f),
                InkPoint(10f, Float.POSITIVE_INFINITY, 101L, 0.5f),
                InkPoint(Float.NEGATIVE_INFINITY, 20f, 102L, 0.5f),
                InkPoint(30f, 40f, 103L, Float.NaN),
                InkPoint(50f, 60f, 104L, Float.POSITIVE_INFINITY),
                InkPoint(70f, 80f, 105L, 9.0f),
                InkPoint(90f, 100f, 106L, -2.0f)
            )
        )
        val allInvalidStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 5f,
            points = listOf(InkPoint(Float.NaN, Float.NaN, 200L))
        )
        val extremeWidthStroke = sampleStroke(width = 999f)

        val encoded = StrokeJsonCodec.encode(listOf(dirtyStroke, allInvalidStroke, extremeWidthStroke))
        val decoded = StrokeJsonCodec.decode(encoded)

        assertEquals(2, decoded.size)
        val sanitized = decoded[0]
        assertEquals(5f, sanitized.strokeWidth, 0.001f)
        assertEquals(4, sanitized.points.size)
        assertEquals(0.5f, sanitized.points[0].pressure, 0.001f)
        assertEquals(0.5f, sanitized.points[1].pressure, 0.001f)
        assertEquals(2.0f, sanitized.points[2].pressure, 0.001f)
        assertEquals(0.05f, sanitized.points[3].pressure, 0.001f)

        assertEquals(120f, decoded[1].strokeWidth, 0.001f)
    }

    @Test
    fun codec_malformedOrBlankJson_returnsEmptyList() {
        assertTrue(StrokeJsonCodec.decode("").isEmpty())
        assertTrue(StrokeJsonCodec.decode("   ").isEmpty())
        assertTrue(StrokeJsonCodec.decode("{not valid json").isEmpty())
        assertTrue(StrokeJsonCodec.decode("42").isEmpty())
        assertTrue(StrokeJsonCodec.decode("""{"v": 1}""").isEmpty())
        assertTrue(StrokeJsonCodec.decode("""{"v": 1, "strokes": [{"pts": [{"x": "bad"}]}]}""").isEmpty())
    }

    // --- InkEngine tests ---

    @Test
    fun engine_addStroke_addsValidAndRejectsEmptyStroke() {
        val engine = InkEngine()
        val emptyStroke = InkStroke(0xFF000000L, 4f, false, emptyList())

        assertFalse(engine.addStroke(emptyStroke))
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.canUndo)

        val valid = sampleStroke()
        assertTrue(engine.addStroke(valid))
        assertEquals(1, engine.strokes.size)
        assertTrue(engine.canUndo)
        assertFalse(engine.canRedo)
    }

    @Test
    fun engine_undoRedoStacks_trackHistoryAndClearRedoOnNewEdit() {
        val engine = InkEngine()
        val s1 = sampleStroke(colorArgb = 0xFF111111L)
        val s2 = sampleStroke(colorArgb = 0xFF222222L)
        val s3 = sampleStroke(colorArgb = 0xFF333333L)

        assertFalse(engine.undo())
        assertFalse(engine.redo())

        engine.addStroke(s1)
        engine.addStroke(s2)
        assertEquals(listOf(s1, s2), engine.strokes)

        assertTrue(engine.undo())
        assertEquals(listOf(s1), engine.strokes)
        assertTrue(engine.canUndo)
        assertTrue(engine.canRedo)

        assertTrue(engine.undo())
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.canUndo)
        assertTrue(engine.canRedo)

        assertTrue(engine.redo())
        assertEquals(listOf(s1), engine.strokes)

        // Adding a new stroke while redo stack is populated must clear redo history
        engine.addStroke(s3)
        assertEquals(listOf(s1, s3), engine.strokes)
        assertFalse(engine.canRedo)
        assertFalse(engine.redo())
    }

    @Test
    fun engine_clear_removesAllStrokesAndSupportsUndo() {
        val engine = InkEngine()
        assertFalse(engine.clear())

        val s1 = sampleStroke(colorArgb = 0xFF111111L)
        val s2 = sampleStroke(colorArgb = 0xFF222222L)
        engine.addStroke(s1)
        engine.addStroke(s2)

        assertTrue(engine.clear())
        assertTrue(engine.strokes.isEmpty())
        assertTrue(engine.canUndo)

        assertTrue(engine.undo())
        assertEquals(listOf(s1, s2), engine.strokes)
    }

    @Test
    fun engine_eraseNear_hitsSegmentMidpointMissesOutsideRadiusAndSupportsUndo() {
        val engine = InkEngine()
        // Horizontal segment from (0, 100) to (200, 100), strokeWidth = 4f
        val horizontalStroke = sampleStroke(
            colorArgb = 0xFF111111L,
            width = 4f,
            points = listOf(
                InkPoint(0f, 100f, 1000L),
                InkPoint(200f, 100f, 1010L)
            )
        )
        // Far away stroke around y = 400
        val farStroke = sampleStroke(
            colorArgb = 0xFF222222L,
            width = 4f,
            points = listOf(
                InkPoint(0f, 400f, 2000L),
                InkPoint(200f, 400f, 2010L)
            )
        )
        engine.load(listOf(horizontalStroke, farStroke))

        // Miss: 30px away from segment when effective radius is 10 + 2 = 12px
        assertEquals(0, engine.eraseNear(x = 100f, y = 130f, radius = 10f))
        assertEquals(2, engine.strokes.size)
        assertFalse(engine.canUndo)

        // Invalid radius/coordinates are ignored
        assertEquals(0, engine.eraseNear(x = Float.NaN, y = 100f, radius = 20f))
        assertEquals(0, engine.eraseNear(x = 100f, y = 100f, radius = 0f))

        // Hit near midpoint (100, 108) with radius 10 (effectiveRadius = 12 >= 8)
        assertEquals(1, engine.eraseNear(x = 100f, y = 108f, radius = 10f))
        assertEquals(listOf(farStroke), engine.strokes)
        assertTrue(engine.canUndo)

        // Undo restores the erased stroke
        assertTrue(engine.undo())
        assertEquals(listOf(horizontalStroke, farStroke), engine.strokes)
    }

    @Test
    fun engine_filterForOcr_excludesHighlightersSanitizesPointsAndSortsByTimestamp() {
        val latePen = sampleStroke(
            colorArgb = 0xFF111111L,
            isHighlighter = false,
            points = listOf(
                InkPoint(10f, 10f, 3000L),
                InkPoint(Float.NaN, 15f, 3005L),
                InkPoint(20f, 20f, 3010L)
            )
        )
        val highlighter = sampleStroke(
            colorArgb = 0x66FFEE58L,
            isHighlighter = true,
            points = listOf(InkPoint(0f, 0f, 500L))
        )
        val earlyPen = sampleStroke(
            colorArgb = 0xFF222222L,
            isHighlighter = false,
            points = listOf(
                InkPoint(5f, 5f, 1000L),
                InkPoint(15f, 5f, 1020L)
            )
        )
        val invalidPen = sampleStroke(
            colorArgb = 0xFF333333L,
            isHighlighter = false,
            points = listOf(InkPoint(Float.POSITIVE_INFINITY, 5f, 1500L))
        )

        val filtered = InkEngine.filterForOcr(listOf(latePen, highlighter, earlyPen, invalidPen))
        assertEquals(2, filtered.size)
        assertEquals(1000L, filtered[0].points.first().timestamp)
        assertEquals(3000L, filtered[1].points.first().timestamp)
        assertEquals(2, filtered[1].points.size)
        assertTrue(filtered.none { it.isHighlighter })

        val engine = InkEngine()
        engine.load(listOf(latePen, highlighter, earlyPen))
        assertEquals(filtered, engine.ocrStrokes())
    }

    @Test
    fun engine_filterForOcr_excludesOrphanMicroDotsButPreservesNearbyDotAndSingleStroke() {
        val stemOfI = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(
                InkPoint(200f, 220f, 1000L),
                InkPoint(200f, 270f, 1030L)
            )
        )
        val dotOfI = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(
                InkPoint(200f, 200f, 1060L)
            )
        )
        val orphanSinglePointDot = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(
                InkPoint(20f, 20f, 500L)
            )
        )
        val orphanTinyMicroDot = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(
                InkPoint(500f, 500f, 2000L),
                InkPoint(502f, 502f, 2005L)
            )
        )

        val filtered = InkEngine.filterForOcr(
            listOf(orphanSinglePointDot, stemOfI, dotOfI, orphanTinyMicroDot)
        )
        assertEquals(2, filtered.size)
        assertEquals(1000L, filtered[0].points.first().timestamp)
        assertEquals(1060L, filtered[1].points.first().timestamp)

        // Single-stroke micro-dot with no larger strokes must remain intact
        val singleDotResult = InkEngine.filterForOcr(listOf(orphanSinglePointDot))
        assertEquals(1, singleDotResult.size)
        assertEquals(500L, singleDotResult[0].points.first().timestamp)
    }

    @Test
    fun engine_filterForOcr_preservesMultiStrokeWordAndSortsPointTimestamps() {
        val letterAStroke1 = sampleStroke(
            points = listOf(
                InkPoint(100f, 200f, 1000L),
                InkPoint(120f, 120f, 1020L),
                InkPoint(140f, 200f, 1040L)
            )
        )
        val letterACrossbar = sampleStroke(
            points = listOf(
                InkPoint(108f, 170f, 1100L),
                InkPoint(132f, 170f, 1115L)
            )
        )
        val letterP1 = sampleStroke(
            points = listOf(
                InkPoint(160f, 150f, 1200L),
                InkPoint(160f, 225f, 1220L),
                InkPoint(185f, 165f, 1240L),
                InkPoint(160f, 185f, 1260L)
            )
        )
        val letterP2 = sampleStroke(
            points = listOf(
                InkPoint(205f, 150f, 1300L),
                InkPoint(205f, 225f, 1320L),
                InkPoint(230f, 165f, 1340L),
                InkPoint(205f, 185f, 1360L)
            )
        )
        val letterL = sampleStroke(
            points = listOf(
                InkPoint(250f, 120f, 1400L),
                InkPoint(250f, 200f, 1425L)
            )
        )
        // Out-of-order point timestamps on the final 'e' stroke
        val letterE = sampleStroke(
            points = listOf(
                InkPoint(295f, 185f, 1530L),
                InkPoint(275f, 175f, 1500L),
                InkPoint(295f, 165f, 1510L),
                InkPoint(272f, 195f, 1520L)
            )
        )

        val filtered = InkEngine.filterForOcr(
            listOf(letterE, letterP2, letterAStroke1, letterL, letterACrossbar, letterP1)
        )

        assertEquals(6, filtered.size)
        assertEquals(listOf(3, 2, 4, 4, 2, 4), filtered.map { it.points.size })
        assertEquals(
            listOf(1000L, 1100L, 1200L, 1300L, 1400L, 1500L),
            filtered.map { it.points.first().timestamp }
        )
        assertEquals(
            listOf(1500L, 1510L, 1520L, 1530L),
            filtered.last().points.map { it.timestamp }
        )
    }

    @Test
    fun lockPendingOcrStrokesAsInk_marksOcrStrokesAsDrawingAndSupportsUndo() {
        val engine = InkEngine()
        val ocr1 = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(InkPoint(10f, 20f, 1000L), InkPoint(60f, 20f, 1010L))
        )
        val ocr2 = sampleStroke(
            colorArgb = 0xFF111111L,
            points = listOf(InkPoint(70f, 20f, 1020L), InkPoint(110f, 20f, 1030L))
        )
        val highlighter = sampleStroke(
            colorArgb = 0x66FFEE58L,
            isHighlighter = true,
            points = listOf(InkPoint(10f, 80f, 1040L), InkPoint(120f, 80f, 1050L))
        )
        val shape = InkStroke(
            colorArgb = 0xFF1565C0L,
            strokeWidth = 5f,
            isShape = true,
            points = listOf(InkPoint(200f, 200f, 1060L), InkPoint(280f, 280f, 1070L))
        )
        val existingDrawing = InkStroke(
            colorArgb = 0xFF2E7D32L,
            strokeWidth = 5f,
            isDrawing = true,
            points = listOf(InkPoint(300f, 300f, 1080L), InkPoint(350f, 320f, 1090L))
        )

        engine.load(listOf(ocr1, ocr2, highlighter, shape, existingDrawing))
        assertEquals(2, engine.ocrStrokes().size)

        val lockedCount = engine.lockPendingOcrStrokesAsInk()
        assertEquals(2, lockedCount)
        assertTrue(engine.ocrStrokes().isEmpty())
        assertTrue(engine.strokes[0].isDrawing)
        assertTrue(engine.strokes[1].isDrawing)
        assertFalse(engine.strokes[2].isDrawing)
        assertTrue(engine.strokes[2].isHighlighter)
        assertFalse(engine.strokes[3].isDrawing)
        assertTrue(engine.strokes[3].isShape)
        assertTrue(engine.strokes[4].isDrawing)
        assertTrue(engine.canUndo)

        // Calling again with no pending OCR strokes is a no-op
        assertEquals(0, engine.lockPendingOcrStrokesAsInk())

        // Undo restores the locked strokes back to pending OCR handwriting
        assertTrue(engine.undo())
        assertEquals(2, engine.ocrStrokes().size)
        assertFalse(engine.strokes[0].isDrawing)
        assertFalse(engine.strokes[1].isDrawing)

        // Redo re-locks them as ink
        assertTrue(engine.redo())
        assertTrue(engine.ocrStrokes().isEmpty())
        assertTrue(engine.strokes[0].isDrawing)
        assertTrue(engine.strokes[1].isDrawing)
    }

    @Test
    fun findOcrStrokeClusterAt_isolatesTappedPhraseFromDistantHandwriting() {
        val engine = InkEngine()
        // Phrase A around x = 100..220, y = 100
        val phraseA1 = sampleStroke(
            points = listOf(InkPoint(100f, 100f, 1000L), InkPoint(150f, 100f, 1010L))
        )
        val phraseA2 = sampleStroke(
            points = listOf(InkPoint(175f, 105f, 1020L), InkPoint(220f, 105f, 1030L))
        )
        // Phrase B far away around x = 600..720, y = 420
        val phraseB1 = sampleStroke(
            points = listOf(InkPoint(600f, 420f, 2000L), InkPoint(650f, 420f, 2010L))
        )
        val phraseB2 = sampleStroke(
            points = listOf(InkPoint(680f, 425f, 2020L), InkPoint(720f, 425f, 2030L))
        )
        engine.load(listOf(phraseA1, phraseA2, phraseB1, phraseB2))

        assertEquals(setOf(2, 3), engine.findOcrStrokeClusterAt(620f, 420f))
        assertEquals(setOf(0, 1), engine.findOcrStrokeClusterAt(130f, 100f))
        assertTrue(engine.findOcrStrokeClusterAt(380f, 260f).isEmpty())
    }

    @Test
    fun findOcrStrokeClusterAt_ignoresLockedDrawingStrokesAndHighlighters() {
        val engine = InkEngine()
        val lockedInk = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 6f,
            isDrawing = true,
            points = listOf(InkPoint(100f, 100f, 1000L), InkPoint(160f, 100f, 1010L))
        )
        val highlighter = sampleStroke(
            colorArgb = 0x66FFEE58L,
            isHighlighter = true,
            points = listOf(InkPoint(100f, 115f, 1020L), InkPoint(200f, 115f, 1030L))
        )
        val shape = InkStroke(
            colorArgb = 0xFF1565C0L,
            strokeWidth = 5f,
            isShape = true,
            points = listOf(InkPoint(180f, 95f, 1040L), InkPoint(240f, 135f, 1050L))
        )
        val pendingOcr = sampleStroke(
            points = listOf(InkPoint(210f, 110f, 1060L), InkPoint(260f, 110f, 1070L))
        )
        val farLockedInk = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 6f,
            isDrawing = true,
            points = listOf(InkPoint(600f, 500f, 1080L), InkPoint(660f, 500f, 1090L))
        )
        engine.load(listOf(lockedInk, highlighter, shape, pendingOcr, farLockedInk))

        // Tapping directly on a locked drawing stroke away from OCR returns empty
        assertTrue(engine.findOcrStrokeClusterAt(620f, 500f).isEmpty())

        // Tapping directly on the nearby OCR stroke selects ONLY the pending OCR stroke (index 3)
        assertEquals(setOf(3), engine.findOcrStrokeClusterAt(230f, 110f))
    }
}

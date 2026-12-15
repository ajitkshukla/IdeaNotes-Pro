package com.ideanotes.pro

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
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
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import com.ideanotes.pro.ui.StylusInterceptFrameLayout
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureInkModuleFeatureTest {

    @Test
    fun inkEngine_addUndoRedoLockAndOcrFiltering_worksAcrossModuleBoundary() {
        val engine = InkEngine()
        val handwritingStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            points = listOf(
                InkPoint(10f, 20f, 100L),
                InkPoint(60f, 22f, 120L)
            )
        )
        val highlighterStroke = InkStroke(
            colorArgb = 0x80FFEB3BL,
            strokeWidth = 18f,
            isHighlighter = true,
            points = listOf(
                InkPoint(10f, 40f, 200L),
                InkPoint(80f, 40f, 220L)
            )
        )
        val shapeStroke = ShapeStrokeGenerator.generate(
            kind = ShapeKind.LINE,
            startX = 0f,
            startY = 100f,
            endX = 120f,
            endY = 100f,
            colorArgb = 0xFF000000L,
            strokeWidth = 3f,
            timestamp = 300L
        )

        assertTrue(engine.addStroke(handwritingStroke))
        assertTrue(engine.addStroke(highlighterStroke))
        assertTrue(engine.addStroke(shapeStroke))

        assertEquals(3, engine.strokes.size)
        assertEquals(1, engine.ocrStrokes().size)
        assertTrue(engine.canUndo)

        val lockedCount = engine.lockPendingOcrStrokesAsInk()
        assertEquals(1, lockedCount)
        assertTrue(engine.ocrStrokes().isEmpty())

        assertTrue(engine.undo())
        assertEquals(1, engine.ocrStrokes().size)
        assertTrue(engine.canRedo)

        assertTrue(engine.clearOcrStrokes())
        assertEquals(2, engine.strokes.size)
        assertTrue(engine.ocrStrokes().isEmpty())
    }

    @Test
    fun handDrawnTableDetector_detectsGeneratedGridAndFormatsMarkdown() {
        val tableStrokes = ShapeStrokeGenerator.generateTable(
            bounds = InkBounds(0f, 0f, 300f, 200f),
            rows = 2,
            cols = 2,
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 4f,
            timestamp = 1_000L
        )

        val detected = HandDrawnTableDetector.detect(tableStrokes)
        assertNotNull(detected)
        assertEquals(2, detected!!.rows)
        assertEquals(2, detected.cols)
        assertEquals(3, detected.rowBounds.size)
        assertEquals(3, detected.colBounds.size)

        val markdown = HandDrawnTableDetector.buildMarkdownTable(
            rows = detected.rows,
            cols = detected.cols,
            cellTexts = mapOf(
                (0 to 0) to "Topic",
                (0 to 1) to "Status",
                (1 to 0) to "Ink",
                (1 to 1) to "Ready"
            )
        )
        assertTrue(markdown.contains("| Topic | Status |"))
        assertTrue(markdown.contains("| --- | --- |"))
        assertTrue(markdown.contains("| Ink | Ready |"))
    }

    @Test
    fun inkGesturesAndShapes_generatesAllShapesAndDetectsShortcutsAndScribble() {
        for (kind in ShapeKind.values()) {
            val generated = ShapeStrokeGenerator.generate(
                kind = kind,
                startX = 10f,
                startY = 20f,
                endX = 110f,
                endY = 90f,
                colorArgb = 0xFF222222L,
                strokeWidth = 4f,
                timestamp = 500L
            )
            assertTrue("Shape $kind should mark isShape=true", generated.isShape)
            assertTrue("Shape $kind should produce points", generated.points.size >= 2)
            assertNotNull("Shape $kind should have valid bounds", generated.boundingBox())
        }

        val spaceGesture = PenGestureDetector.detectPenShortcutOverText(
            listOf(
                InkPoint(100f, 100f, 10L),
                InkPoint(100f, 140f, 30L),
                InkPoint(100f, 180f, 50L)
            )
        )
        assertTrue(spaceGesture is PenGesture.InsertSpace)

        val newLineGesture = PenGestureDetector.detectPenShortcutOverText(
            listOf(
                InkPoint(150f, 100f, 10L),
                InkPoint(150f, 150f, 30L),
                InkPoint(90f, 150f, 50L)
            )
        )
        assertTrue(newLineGesture is PenGesture.InsertNewLine)

        val caretGesture = PenGestureDetector.detectPenShortcutOverText(
            listOf(
                InkPoint(100f, 140f, 10L),
                InkPoint(125f, 100f, 30L),
                InkPoint(150f, 140f, 50L)
            )
        )
        assertTrue(caretGesture is PenGesture.InsertCaret)

        val scribblePoints = listOf(
            InkPoint(100f, 100f, 0L),
            InkPoint(150f, 102f, 40L),
            InkPoint(200f, 104f, 80L),
            InkPoint(150f, 106f, 120L),
            InkPoint(100f, 108f, 160L),
            InkPoint(150f, 110f, 200L),
            InkPoint(200f, 112f, 240L),
            InkPoint(150f, 114f, 280L),
            InkPoint(100f, 116f, 320L),
            InkPoint(150f, 118f, 360L),
            InkPoint(200f, 120f, 400L)
        )
        val scribbleBounds = PenGestureDetector.detectScribble(scribblePoints)
        assertNotNull(scribbleBounds)
        assertEquals(100f, scribbleBounds!!.minX, 0.01f)
        assertEquals(200f, scribbleBounds.maxX, 0.01f)
    }

    @Test
    fun lassoSelectionHelper_selectsEnclosedStrokesAndCalculatesBoundsAndPages() {
        val polygon = listOf(
            InkPoint(0f, 0f, 0L),
            InkPoint(100f, 0f, 10L),
            InkPoint(100f, 100f, 20L),
            InkPoint(0f, 100f, 30L)
        )
        assertTrue(LassoSelectionHelper.isPointInPolygon(50f, 50f, polygon))
        assertFalse(LassoSelectionHelper.isPointInPolygon(150f, 50f, polygon))

        val insideStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 3f,
            points = listOf(InkPoint(20f, 20f, 1L), InkPoint(80f, 80f, 2L))
        )
        val outsideStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 3f,
            points = listOf(InkPoint(200f, 200f, 3L), InkPoint(250f, 250f, 4L))
        )
        val strokes = listOf(insideStroke, outsideStroke)

        val selected = LassoSelectionHelper.findStrokesInLasso(strokes, polygon)
        assertEquals(setOf(0), selected)

        val selectionBounds = LassoSelectionHelper.computeSelectionBounds(strokes, selected)
        assertEquals(InkBounds(20f, 20f, 80f, 80f), selectionBounds)
        assertEquals(3, LassoSelectionHelper.computePageCount(2500f, 1000f, minPages = 1))
    }

    @Test
    fun stylusDoubleTapDetector_evaluatesStrokeFirstTapAndDoubleTap() {
        val detector = StylusDoubleTapDetector()
        val tapStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 3f,
            points = listOf(InkPoint(100f, 100f, 1000L), InkPoint(101f, 101f, 1040L))
        )

        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(
                stroke = tapStroke,
                downX = 100f,
                downY = 100f,
                downTimeMs = 1000L,
                upTimeMs = 1040L,
                maxTravelPx = 1.5f,
                hasPendingHandwriting = false
            )
        )

        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            detector.evaluateStroke(
                stroke = tapStroke,
                downX = 100f,
                downY = 100f,
                downTimeMs = 1000L,
                upTimeMs = 1040L,
                maxTravelPx = 1.5f,
                hasPendingHandwriting = true
            )
        )

        assertEquals(
            TapEvaluationOutcome.DOUBLE_TAP,
            detector.evaluateStroke(
                stroke = tapStroke,
                downX = 104f,
                downY = 102f,
                downTimeMs = 1200L,
                upTimeMs = 1240L,
                maxTravelPx = 2f,
                hasPendingHandwriting = true
            )
        )

        assertEquals(
            TapEvaluationOutcome.STROKE,
            detector.evaluateStroke(
                stroke = tapStroke,
                downX = 100f,
                downY = 100f,
                downTimeMs = 1300L,
                upTimeMs = 1350L,
                maxTravelPx = 40f,
                hasPendingHandwriting = true
            )
        )
    }

    @Test
    fun handwritingRecognizer_classContractAndTableCellRecognition() = runTest {
        val defaultRecognizer = HandwritingRecognizer()
        assertEquals("en-US", defaultRecognizer.languageTag)
        assertTrue(defaultRecognizer is HandwritingRecognitionService)

        val customRecognizer = HandwritingRecognizer("de-DE")
        assertEquals("de-DE", customRecognizer.languageTag)

        // Empty or non-OCR strokes short-circuit cleanly without invoking ML Kit runtime.
        assertEquals(Result.success(""), defaultRecognizer.recognize(emptyList()))
        val highlighterOnly = listOf(
            InkStroke(
                colorArgb = 0x80FFEB3BL,
                strokeWidth = 16f,
                isHighlighter = true,
                points = listOf(InkPoint(0f, 0f, 1L), InkPoint(50f, 0f, 2L))
            )
        )
        assertEquals(Result.success(""), defaultRecognizer.recognize(highlighterOnly))

        // Verify default HandwritingRecognitionService.recognizeTableCells contract.
        val fakeService = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                return if (strokes.first().colorArgb == 1L) {
                    Result.success("  Header  ")
                } else {
                    Result.success("   ")
                }
            }
        }
        val strokes = listOf(
            InkStroke(1L, 3f, points = listOf(InkPoint(10f, 10f, 1L))),
            InkStroke(2L, 3f, points = listOf(InkPoint(20f, 20f, 2L)))
        )
        val table = DetectedTable(
            rows = 2,
            cols = 2,
            bounds = InkBounds(0f, 0f, 200f, 200f),
            cellStrokeIndices = mapOf(
                (1 to 0) to listOf(1),
                (0 to 0) to listOf(0, 99) // 99 is out of range and must be ignored
            )
        )
        val recognizedCells = fakeService.recognizeTableCells(table, strokes)
        assertEquals(mapOf((0 to 0) to "Header"), recognizedCells)
    }

    @Test
    fun stylusInterceptFrameLayout_exposesExpectedViewGroupAndCallbackContract() {
        val clazz = StylusInterceptFrameLayout::class.java
        assertTrue(FrameLayout::class.java.isAssignableFrom(clazz))
        assertNotNull(clazz.getDeclaredConstructor(Context::class.java))

        val methodNames = clazz.methods.map { it.name }.toSet()
        assertTrue("getShouldInterceptMotionEvent" in methodNames)
        assertTrue("setShouldInterceptMotionEvent" in methodNames)
        assertTrue("getOnInterceptedMotionEvent" in methodNames)
        assertTrue("setOnInterceptedMotionEvent" in methodNames)
        assertTrue("getOnPinchZoom" in methodNames)
        assertTrue("getOnCancelActiveStroke" in methodNames)
        assertTrue("getOnPinchStateChanged" in methodNames)
        assertNotNull(clazz.getMethod("onInterceptTouchEvent", MotionEvent::class.java))
        assertNotNull(clazz.getMethod("onTouchEvent", MotionEvent::class.java))
    }
}

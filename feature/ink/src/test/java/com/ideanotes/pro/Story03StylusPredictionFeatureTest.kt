package com.ideanotes.pro

import android.content.Context
import android.widget.FrameLayout
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ink.StylusMotionPredictor
import com.ideanotes.pro.ink.VariablePressureNib
import com.ideanotes.pro.ui.StylusInterceptFrameLayout
import kotlin.jvm.functions.Function1
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Story03StylusPredictionFeatureTest {

    @Test
    fun stylusInterceptFrameLayout_exposesPredictedPointCallbackAndMotionPredictorField() {
        val clazz = StylusInterceptFrameLayout::class.java
        assertTrue(FrameLayout::class.java.isAssignableFrom(clazz))
        assertNotNull(clazz.getDeclaredConstructor(Context::class.java))

        val getter = clazz.getMethod("getOnPredictedStylusPoint")
        val setter = clazz.getMethod("setOnPredictedStylusPoint", Function1::class.java)
        assertEquals(Function1::class.java, getter.returnType)
        assertEquals(Void.TYPE, setter.returnType)

        val predictorField = clazz.declaredFields.firstOrNull {
            it.type == StylusMotionPredictor::class.java
        }
        assertNotNull(
            "StylusInterceptFrameLayout must hold a StylusMotionPredictor instance",
            predictorField
        )
    }

    @Test
    fun stylus144HzStroke_predictsSmoothlyWithinCapAndModulatesNibSegmentWidths() {
        val lookAheadMs = 12L
        val maxExtrapolationPx = 48f
        val predictor = StylusMotionPredictor(
            lookAheadMs = lookAheadMs,
            maxExtrapolationPx = maxExtrapolationPx
        )

        val sampleCount = 20
        val sampleIntervalMs = 7L // ~144Hz Lenovo Tab Pen Plus sampling
        val points = ArrayList<InkPoint>(sampleCount)

        for (i in 0 until sampleCount) {
            val progress = i.toFloat() / (sampleCount - 1).toFloat()
            val x = 100f + i * 12f
            val y = 200f + i * 4f
            val timestamp = 1_000L + i * sampleIntervalMs
            // Smooth rising-then-falling pressure curve (0.25 -> ~1.10 -> 0.25)
            val pressure = 0.25f + 0.85f * sin(PI * progress).toFloat()

            val point = InkPoint(x = x, y = y, timestamp = timestamp, pressure = pressure)
            points.add(point)
            predictor.recordSample(point.x, point.y, point.timestamp, point.pressure)

            val predicted = predictor.predictNextPoint()
            if (i == 0) {
                assertNull("First sample alone should not emit a prediction", predicted)
            } else {
                assertNotNull("Sample $i should produce a predicted point", predicted)
                val p = predicted!!
                assertTrue("Predicted x must be finite", p.x.isFinite())
                assertTrue("Predicted y must be finite", p.y.isFinite())
                assertTrue("Predicted x should advance ahead of sample $i", p.x > point.x)
                assertTrue("Predicted y should advance ahead of sample $i", p.y > point.y)
                assertEquals(point.timestamp + lookAheadMs, p.timestamp)
                assertEquals(point.pressure, p.pressure, 1e-4f)

                val extrapolationDist = hypot(p.x - point.x, p.y - point.y)
                assertTrue(
                    "Extrapolation distance $extrapolationDist must be within (0, $maxExtrapolationPx]",
                    extrapolationDist > 0f && extrapolationDist <= maxExtrapolationPx + 1e-3f
                )
            }
        }

        val stroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 6f,
            points = points
        )
        val segments = VariablePressureNib.buildVariablePressureSegments(stroke)
        assertEquals(sampleCount - 1, segments.size)

        for (i in segments.indices) {
            val seg = segments[i]
            assertTrue(seg.x0.isFinite() && seg.y0.isFinite())
            assertTrue(seg.x1.isFinite() && seg.y1.isFinite())
            assertTrue(seg.width.isFinite() && seg.width > 0f)
            if (i > 0) {
                assertEquals(segments[i - 1].x1, seg.x0, 1e-4f)
                assertEquals(segments[i - 1].y1, seg.y0, 1e-4f)
            }
        }

        val startWidth = segments.first().width
        val peakWidth = segments[segments.size / 2].width
        val endWidth = segments.last().width
        assertTrue(
            "Mid-stroke high-pressure width ($peakWidth) must exceed start width ($startWidth)",
            peakWidth > startWidth
        )
        assertTrue(
            "Mid-stroke high-pressure width ($peakWidth) must exceed end width ($endWidth)",
            peakWidth > endWidth
        )
    }

    @Test
    fun sharp90DegreeCornerTurn_keepsPredictedPointBoundedAndFiniteWithoutWildOvershoot() {
        val maxExtrapolationPx = 48f
        val predictor = StylusMotionPredictor(
            lookAheadMs = 12L,
            maxExtrapolationPx = maxExtrapolationPx
        )

        val cornerStroke = listOf(
            InkPoint(0f, 100f, 0L, 0.7f),
            InkPoint(40f, 100f, 7L, 0.7f),
            InkPoint(80f, 100f, 14L, 0.7f),
            InkPoint(120f, 100f, 21L, 0.7f), // Corner vertex
            InkPoint(120f, 140f, 28L, 0.7f), // Immediate 90-degree turn downward
            InkPoint(120f, 180f, 35L, 0.7f),
            InkPoint(120f, 220f, 42L, 0.7f)
        )

        var cornerTurnPrediction: InkPoint? = null
        var postTurnStabilizedPrediction: InkPoint? = null

        for ((index, pt) in cornerStroke.withIndex()) {
            predictor.recordSample(pt.x, pt.y, pt.timestamp, pt.pressure)
            val predicted = predictor.predictNextPoint()
            if (index == 0) {
                assertNull(predicted)
                continue
            }

            assertNotNull("Prediction at index $index should not be null", predicted)
            val p = predicted!!
            assertTrue("Predicted x must be finite at index $index", p.x.isFinite())
            assertTrue("Predicted y must be finite at index $index", p.y.isFinite())

            val distance = hypot(p.x - pt.x, p.y - pt.y)
            assertTrue(
                "Prediction distance $distance at index $index must not exceed $maxExtrapolationPx",
                distance <= maxExtrapolationPx + 1e-3f
            )

            if (index == 4) {
                cornerTurnPrediction = p
            } else if (index == 5) {
                postTurnStabilizedPrediction = p
            }
        }

        // Right after turning downward, prediction moves downward and stays tightly bounded
        assertNotNull(cornerTurnPrediction)
        assertTrue(
            "Prediction after 90-degree downward turn should advance along +Y",
            cornerTurnPrediction!!.y > 140f
        )

        // One sample later along the vertical leg, lateral velocity/acceleration settles to zero
        assertNotNull(postTurnStabilizedPrediction)
        assertEquals(120f, postTurnStabilizedPrediction!!.x, 1e-3f)
        assertTrue(postTurnStabilizedPrediction.y > 180f)
    }

    @Test
    fun paperViewportCuller_cullsOver90PercentOfOffScreenRowsOn3_5KDotGridPage() {
        val dotStep = 48f
        val docHeight = 20_000f
        val viewportHeight = 1_600f
        val totalRows = floor(docHeight / dotStep).toInt()
        assertEquals(416, totalRows)

        val viewportStarts = listOf(0f, 8_000f, 18_400f)
        for (scrollTop in viewportStarts) {
            val range = PaperViewportCuller.computeLineRange(
                stepPx = dotStep,
                totalSpanPx = docHeight,
                visibleStartPx = scrollTop,
                visibleEndPx = scrollTop + viewportHeight
            )
            assertFalse("Visible range should not be empty at scrollTop=$scrollTop", range.isEmpty)

            val renderedRows = range.endIndex - range.startIndex + 1
            val culledRows = totalRows - renderedRows
            val culledRatio = culledRows.toFloat() / totalRows.toFloat()

            assertTrue(
                "Expected >90% culled at scrollTop=$scrollTop, got ${culledRatio * 100f}% ($renderedRows/$totalRows rendered)",
                culledRatio > 0.90f
            )
            assertTrue(range.startIndex >= 1)
            assertTrue(range.endIndex <= totalRows)
        }
    }

    @Test
    fun variablePressureNib_preservesConstantWidthForHighlighterAndShapesButVariesForPenAndDraw() {
        val varyingPoints = listOf(
            InkPoint(10f, 20f, 100L, pressure = 0.15f),
            InkPoint(40f, 20f, 107L, pressure = 0.45f),
            InkPoint(70f, 20f, 114L, pressure = 0.95f),
            InkPoint(100f, 20f, 121L, pressure = 1.40f)
        )

        // HIGHLIGHTER stroke: constant width regardless of pressure
        val highlighterStroke = InkStroke(
            colorArgb = 0x80FFEB3BL,
            strokeWidth = 20f,
            isHighlighter = true,
            points = varyingPoints
        )
        val highlighterSegments = VariablePressureNib.buildVariablePressureSegments(highlighterStroke)
        assertEquals(varyingPoints.size - 1, highlighterSegments.size)
        assertTrue(
            "All highlighter segments must preserve constant base width",
            highlighterSegments.all { abs(it.width - 20f) < 1e-4f }
        )

        // ShapeStrokeGenerator stroke: constant width even when point pressures vary
        val generatedShape = ShapeStrokeGenerator.generate(
            kind = ShapeKind.RECTANGLE,
            startX = 10f,
            startY = 10f,
            endX = 210f,
            endY = 110f,
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            timestamp = 500L
        )
        assertTrue(generatedShape.isShape)
        val shapeWithVariedPressure = generatedShape.copy(
            points = generatedShape.points.mapIndexed { idx, pt ->
                pt.copy(pressure = 0.2f + idx * 0.3f)
            }
        )
        val shapeSegments = VariablePressureNib.buildVariablePressureSegments(shapeWithVariedPressure)
        assertTrue(shapeSegments.isNotEmpty())
        assertTrue(
            "All shape segments must preserve constant base width",
            shapeSegments.all { abs(it.width - 5f) < 1e-4f }
        )

        // PEN stroke (isDrawing = false): width varies with pressure
        val penStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 6f,
            isHighlighter = false,
            isShape = false,
            isDrawing = false,
            points = varyingPoints
        )
        val penSegments = VariablePressureNib.buildVariablePressureSegments(penStroke)
        assertEquals(varyingPoints.size - 1, penSegments.size)
        assertTrue(
            "PEN segment widths must increase as pressure increases",
            penSegments.first().width < penSegments[1].width &&
                penSegments[1].width < penSegments.last().width
        )

        // DRAW stroke (isDrawing = true): width also varies with pressure identically to PEN
        val drawStroke = penStroke.copy(isDrawing = true)
        val drawSegments = VariablePressureNib.buildVariablePressureSegments(drawStroke)
        assertEquals(penSegments.size, drawSegments.size)
        for (i in penSegments.indices) {
            assertEquals(penSegments[i].width, drawSegments[i].width, 1e-4f)
        }
    }

    @Test
    fun stylusMotionPredictorReset_preventsPreviousStrokeVelocityFromLeakingIntoNextStroke() {
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)

        // Stroke 1: fast rightward stroke
        predictor.recordSample(0f, 100f, 1_000L, 0.8f)
        predictor.recordSample(40f, 100f, 1_007L, 0.8f)
        predictor.recordSample(80f, 100f, 1_014L, 0.8f)
        val stroke1Prediction = predictor.predictNextPoint()
        assertNotNull(stroke1Prediction)
        assertTrue("Stroke 1 should extrapolate rightward", stroke1Prediction!!.x > 80f)

        // Complete stroke 1 and reset predictor
        predictor.reset()
        assertNull("Predictor must emit null immediately after reset", predictor.predictNextPoint())

        // Stroke 2, first sample at a brand-new location
        predictor.recordSample(500f, 500f, 1_050L, 0.5f)
        assertNull(
            "First sample of next stroke after reset must not produce a prediction from prior velocity",
            predictor.predictNextPoint()
        )

        // Stroke 2, second sample moving leftward — must extrapolate leftward, not rightward
        predictor.recordSample(485f, 500f, 1_057L, 0.5f)
        val stroke2Prediction = predictor.predictNextPoint()
        assertNotNull(stroke2Prediction)
        assertTrue(
            "Stroke 2 should extrapolate leftward based only on Stroke 2 velocity",
            stroke2Prediction!!.x < 485f
        )
        assertEquals(500f, stroke2Prediction.y, 1e-4f)
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.StylusMotionPredictor
import com.ideanotes.pro.ink.VariablePressureNib
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Pure-JVM JUnit 4 unit tests for STORY-03 InkRenderingEngine primitives:
 * [VariablePressureNib], [PaperViewportCuller], and [StylusMotionPredictor].
 */
class Story03InkRenderingEngineUnitTest {

    // --- VariablePressureNib ---

    @Test
    fun variablePressureNib_computeSegmentWidth_scalesMonotonicallyForPenAndStaysConstantForHighlighterAndShape() {
        val baseWidth = 10f

        val lightWidth = VariablePressureNib.computeSegmentWidth(baseWidth = baseWidth, pressure = 0.1f)
        val mediumWidth = VariablePressureNib.computeSegmentWidth(baseWidth = baseWidth, pressure = 0.5f)
        val heavyWidth = VariablePressureNib.computeSegmentWidth(baseWidth = baseWidth, pressure = 1.5f)

        assertTrue("Expected width at 0.1f < 0.5f", lightWidth < mediumWidth)
        assertTrue("Expected width at 0.5f < 1.5f", mediumWidth < heavyWidth)
        assertEquals(5.45f, lightWidth, 1e-4f)
        assertEquals(9.25f, mediumWidth, 1e-4f)
        assertEquals(18.75f, heavyWidth, 1e-4f)

        // Pressure outside [0.1f, 1.5f] clamps to bounds
        assertEquals(lightWidth, VariablePressureNib.computeSegmentWidth(baseWidth, pressure = 0.01f), 1e-4f)
        assertEquals(heavyWidth, VariablePressureNib.computeSegmentWidth(baseWidth, pressure = 3.0f), 1e-4f)

        // Highlighters and geometric shapes ignore pressure and remain constant at baseWidth
        for (p in listOf(0.1f, 0.5f, 1.5f)) {
            assertEquals(
                baseWidth,
                VariablePressureNib.computeSegmentWidth(baseWidth, pressure = p, isHighlighter = true),
                1e-4f
            )
            assertEquals(
                baseWidth,
                VariablePressureNib.computeSegmentWidth(baseWidth, pressure = p, isShape = true),
                1e-4f
            )
        }
    }

    @Test
    fun variablePressureNib_computeSegmentWidth_sanitizesNonFiniteAndNonPositiveInputs() {
        val expectedDefaultBaseAtMidPressure = VariablePressureNib.computeSegmentWidth(baseWidth = 1f, pressure = 0.5f)
        val expectedBase10AtDefaultPressure = VariablePressureNib.computeSegmentWidth(baseWidth = 10f, pressure = 0.5f)

        val invalidValues = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            -1f,
            0f
        )

        for (badBase in invalidValues) {
            val width = VariablePressureNib.computeSegmentWidth(baseWidth = badBase, pressure = 0.5f)
            assertTrue("Width must be finite for bad baseWidth=$badBase", width.isFinite())
            assertEquals(expectedDefaultBaseAtMidPressure, width, 1e-4f)

            val highlighterWidth = VariablePressureNib.computeSegmentWidth(
                baseWidth = badBase,
                pressure = 1.2f,
                isHighlighter = true
            )
            assertEquals(1f, highlighterWidth, 1e-4f)
        }

        for (badPressure in invalidValues) {
            val width = VariablePressureNib.computeSegmentWidth(baseWidth = 10f, pressure = badPressure)
            assertTrue("Width must be finite for bad pressure=$badPressure", width.isFinite())
            assertEquals(expectedBase10AtDefaultPressure, width, 1e-4f)
        }

        // Overflow guard falls back to safeBaseWidth
        val overflowWidth = VariablePressureNib.computeSegmentWidth(baseWidth = Float.MAX_VALUE, pressure = 1.5f)
        assertEquals(Float.MAX_VALUE, overflowWidth, 0f)
    }

    @Test
    fun variablePressureNib_buildVariablePressureSegments_returnsEmptyForZeroOrOnePoint() {
        val zeroPointStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 6f,
            points = emptyList()
        )
        val singlePointStroke = InkStroke(
            colorArgb = 0xFF000000L,
            strokeWidth = 6f,
            points = listOf(InkPoint(x = 12f, y = 24f, timestamp = 100L, pressure = 0.6f))
        )

        assertTrue(VariablePressureNib.buildVariablePressureSegments(zeroPointStroke).isEmpty())
        assertTrue(VariablePressureNib.buildVariablePressureSegments(singlePointStroke).isEmpty())
    }

    @Test
    fun variablePressureNib_buildVariablePressureSegments_buildsMidpointSmoothedVaryingWidthSegments() {
        val stroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 10f,
            points = listOf(
                InkPoint(x = 0f, y = 0f, timestamp = 100L, pressure = 0.1f),
                InkPoint(x = 10f, y = 0f, timestamp = 110L, pressure = 0.5f),
                InkPoint(x = 20f, y = 10f, timestamp = 120L, pressure = 1.0f),
                InkPoint(x = 30f, y = 30f, timestamp = 130L, pressure = 1.5f)
            )
        )

        val segments = VariablePressureNib.buildVariablePressureSegments(stroke)
        assertEquals(3, segments.size)

        // Verify finite coordinates, midpoint smoothing, and chain continuity
        for (seg in segments) {
            assertTrue(seg.x0.isFinite() && seg.y0.isFinite())
            assertTrue(seg.x1.isFinite() && seg.y1.isFinite())
            assertTrue(seg.width.isFinite() && seg.width > 0f)
        }

        // Segment 0: p0 -> mid(p0, p1)
        assertEquals(0f, segments[0].x0, 1e-4f)
        assertEquals(0f, segments[0].y0, 1e-4f)
        assertEquals(5f, segments[0].x1, 1e-4f)
        assertEquals(0f, segments[0].y1, 1e-4f)

        // Segment 1: mid(p0, p1) -> mid(p1, p2)
        assertEquals(5f, segments[1].x0, 1e-4f)
        assertEquals(0f, segments[1].y0, 1e-4f)
        assertEquals(15f, segments[1].x1, 1e-4f)
        assertEquals(5f, segments[1].y1, 1e-4f)

        // Segment 2 (final): mid(p1, p2) -> p3
        assertEquals(15f, segments[2].x0, 1e-4f)
        assertEquals(5f, segments[2].y0, 1e-4f)
        assertEquals(30f, segments[2].x1, 1e-4f)
        assertEquals(30f, segments[2].y1, 1e-4f)

        // Widths increase monotonically across the pressure ramp
        assertTrue(segments[0].width < segments[1].width)
        assertTrue(segments[1].width < segments[2].width)
    }

    @Test
    fun variablePressureNib_buildVariablePressureSegments_filtersNonFiniteCoordinatesCleanly() {
        val mixedStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 8f,
            points = listOf(
                InkPoint(x = Float.NaN, y = 0f, timestamp = 100L, pressure = 0.5f),
                InkPoint(x = 0f, y = 0f, timestamp = 110L, pressure = 0.2f),
                InkPoint(x = Float.POSITIVE_INFINITY, y = 5f, timestamp = 120L, pressure = 0.6f),
                InkPoint(x = 20f, y = 10f, timestamp = 130L, pressure = 0.8f),
                InkPoint(x = 40f, y = Float.NEGATIVE_INFINITY, timestamp = 140L, pressure = 1.0f),
                InkPoint(x = 40f, y = 30f, timestamp = 150L, pressure = 1.2f)
            )
        )

        val segments = VariablePressureNib.buildVariablePressureSegments(mixedStroke)
        assertEquals(2, segments.size)
        for (seg in segments) {
            assertTrue(seg.x0.isFinite() && seg.y0.isFinite())
            assertTrue(seg.x1.isFinite() && seg.y1.isFinite())
            assertTrue(seg.width.isFinite() && seg.width > 0f)
        }
        assertEquals(0f, segments.first().x0, 1e-4f)
        assertEquals(0f, segments.first().y0, 1e-4f)
        assertEquals(40f, segments.last().x1, 1e-4f)
        assertEquals(30f, segments.last().y1, 1e-4f)

        val insufficientFiniteStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 8f,
            points = listOf(
                InkPoint(x = Float.NaN, y = 0f, timestamp = 100L, pressure = 0.5f),
                InkPoint(x = 10f, y = 10f, timestamp = 110L, pressure = 0.5f),
                InkPoint(x = 20f, y = Float.POSITIVE_INFINITY, timestamp = 120L, pressure = 0.5f)
            )
        )
        assertTrue(VariablePressureNib.buildVariablePressureSegments(insufficientFiniteStroke).isEmpty())
    }

    // --- PaperViewportCuller ---

    @Test
    fun paperViewportCuller_computeLineRange_cullsTallDocumentToVisibleWindowPlusOverscan() {
        val totalSpanPx = 10_000f
        val stepPx = 24f
        val fullRange = PaperViewportCuller.computeLineRange(
            stepPx = stepPx,
            totalSpanPx = totalSpanPx
        )
        assertEquals(1, fullRange.startIndex)
        assertEquals(416, fullRange.endIndex)
        assertFalse(fullRange.isEmpty)

        val culled = PaperViewportCuller.computeLineRange(
            stepPx = stepPx,
            totalSpanPx = totalSpanPx,
            visibleStartPx = 2_400f,
            visibleEndPx = 3_600f,
            overscanSteps = 2
        )
        assertFalse(culled.isEmpty)
        assertEquals(98, culled.startIndex)
        assertEquals(152, culled.endIndex)

        val drawnCount = culled.endIndex - culled.startIndex + 1
        val fullCount = fullRange.endIndex - fullRange.startIndex + 1
        assertEquals(55, drawnCount)
        assertTrue("Expected culled indices ($drawnCount) << full ($fullCount)", drawnCount * 5 < fullCount)
    }

    @Test
    fun paperViewportCuller_computeLineRange_handlesTopAndBottomDocumentBoundaries() {
        val top = PaperViewportCuller.computeLineRange(
            stepPx = 24f,
            totalSpanPx = 10_000f,
            visibleStartPx = 0f,
            visibleEndPx = 240f,
            overscanSteps = 2
        )
        assertFalse(top.isEmpty)
        assertEquals(1, top.startIndex)
        assertEquals(12, top.endIndex)

        val bottom = PaperViewportCuller.computeLineRange(
            stepPx = 24f,
            totalSpanPx = 10_000f,
            visibleStartPx = 9_760f,
            visibleEndPx = 10_000f,
            overscanSteps = 2
        )
        assertFalse(bottom.isEmpty)
        assertEquals(404, bottom.startIndex)
        assertEquals(416, bottom.endIndex)

        // Negative overscan is clamped to 0
        val negativeOverscan = PaperViewportCuller.computeLineRange(
            stepPx = 24f,
            totalSpanPx = 10_000f,
            visibleStartPx = 240f,
            visibleEndPx = 480f,
            overscanSteps = -5
        )
        assertEquals(10, negativeOverscan.startIndex)
        assertEquals(20, negativeOverscan.endIndex)
    }

    @Test
    fun paperViewportCuller_computeLineRange_handlesInvalidStepsAndInfiniteVisibleBounds() {
        val invalidStepCases = listOf(0f, -24f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (badStep in invalidStepCases) {
            val range = PaperViewportCuller.computeLineRange(stepPx = badStep, totalSpanPx = 10_000f)
            assertTrue("Expected empty range for stepPx=$badStep", range.isEmpty)
        }

        // Span smaller than step or non-finite span returns empty
        assertTrue(PaperViewportCuller.computeLineRange(stepPx = 24f, totalSpanPx = 10f).isEmpty)
        assertTrue(PaperViewportCuller.computeLineRange(stepPx = 24f, totalSpanPx = Float.NaN).isEmpty)
        assertTrue(PaperViewportCuller.computeLineRange(stepPx = 24f, totalSpanPx = Float.POSITIVE_INFINITY).isEmpty)

        // Infinite visibleEndPx falls back cleanly to totalSpanPx
        val infiniteEnd = PaperViewportCuller.computeLineRange(
            stepPx = 24f,
            totalSpanPx = 10_000f,
            visibleStartPx = 9_600f,
            visibleEndPx = Float.POSITIVE_INFINITY,
            overscanSteps = 2
        )
        assertFalse(infiniteEnd.isEmpty)
        assertEquals(398, infiniteEnd.startIndex)
        assertEquals(416, infiniteEnd.endIndex)

        // NaN visibleStartPx with infinite visibleEndPx covers the full document cleanly
        val nanStartInfiniteEnd = PaperViewportCuller.computeLineRange(
            stepPx = 24f,
            totalSpanPx = 10_000f,
            visibleStartPx = Float.NaN,
            visibleEndPx = Float.POSITIVE_INFINITY,
            overscanSteps = 2
        )
        assertFalse(nanStartInfiniteEnd.isEmpty)
        assertEquals(1, nanStartInfiniteEnd.startIndex)
        assertEquals(416, nanStartInfiniteEnd.endIndex)
    }

    // --- StylusMotionPredictor ---

    @Test
    fun stylusMotionPredictor_predictNextPoint_returnsNullForFewerThanTwoSamplesAndExtrapolatesLinearly() {
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)

        // 0 samples
        assertNull(predictor.predictNextPoint())

        // 1 sample
        predictor.recordSample(x = 10f, y = 20f, timestampMs = 100L, pressure = 0.4f)
        assertNull(predictor.predictNextPoint())

        // 2 samples: vx = 2 px/ms, vy = 1 px/ms -> dx = 24, dy = 12
        predictor.recordSample(x = 30f, y = 30f, timestampMs = 110L, pressure = 0.75f)
        val predicted = predictor.predictNextPoint()
        assertNotNull(predicted)
        assertEquals(54f, predicted!!.x, 1e-4f)
        assertEquals(42f, predicted.y, 1e-4f)
        assertEquals(122L, predicted.timestamp)
        assertEquals(0.75f, predicted.pressure, 1e-4f)
    }

    @Test
    fun stylusMotionPredictor_predictNextPoint_blendsDampedAccelerationOnCurvedThreeSamplePath() {
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)

        // Curved path: moves +X first (vx=1, vy=0), then turns diagonally (vx=1, vy=1)
        predictor.recordSample(x = 0f, y = 0f, timestampMs = 100L, pressure = 0.5f)
        predictor.recordSample(x = 10f, y = 0f, timestampMs = 110L, pressure = 0.6f)
        predictor.recordSample(x = 20f, y = 10f, timestampMs = 120L, pressure = 0.8f)

        val predicted = predictor.predictNextPoint()
        assertNotNull(predicted)
        // ax = 0, ay = 0.1 px/ms^2; accelFactor = 0.25 * 0.5 * 12^2 = 18
        // dx = 12, dy = 12 + 0.1 * 18 = 13.8
        assertEquals(32f, predicted!!.x, 1e-4f)
        assertEquals(23.8f, predicted.y, 1e-4f)
        assertEquals(132L, predicted.timestamp)
        assertEquals(0.8f, predicted.pressure, 1e-4f)

        // Confirm damped acceleration sits strictly between linear (22.0f) and undamped (29.2f)
        val linearY = 10f + 1.0f * 12f
        val undampedY = linearY + 0.5f * 0.1f * 12f * 12f
        assertTrue(predicted.y > linearY)
        assertTrue(predicted.y < undampedY)
    }

    @Test
    fun stylusMotionPredictor_predictNextPoint_clampsExtremeVelocityToMaxExtrapolationPx() {
        val maxExtrapolation = 48f
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = maxExtrapolation)

        // Extreme jump: 500px in 10ms -> raw 12ms extrapolation would be 600px along (3, 4) direction
        predictor.recordSample(x = 0f, y = 0f, timestampMs = 100L, pressure = 0.6f)
        predictor.recordSample(x = 300f, y = 400f, timestampMs = 110L, pressure = 0.6f)

        val predicted = predictor.predictNextPoint()
        assertNotNull(predicted)

        val dx = predicted!!.x - 300f
        val dy = predicted.y - 400f
        val distance = hypot(dx, dy)
        assertEquals(maxExtrapolation, distance, 1e-3f)
        // Direction (3:4 ratio) is preserved when clamped
        assertEquals(328.8f, predicted.x, 1e-3f)
        assertEquals(438.4f, predicted.y, 1e-3f)
    }

    @Test
    fun stylusMotionPredictor_rejectsOutOfOrderStaleAndNonFiniteSamplesAndResetClearsHistory() {
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)

        // Non-finite coordinates are ignored
        predictor.recordSample(x = Float.NaN, y = 0f, timestampMs = 90L, pressure = 0.5f)
        predictor.recordSample(x = 0f, y = Float.POSITIVE_INFINITY, timestampMs = 95L, pressure = 0.5f)
        assertNull(predictor.predictNextPoint())

        // Out-of-order / duplicate timestamps are rejected
        predictor.recordSample(x = 0f, y = 0f, timestampMs = 100L, pressure = 0.5f)
        predictor.recordSample(x = 50f, y = 50f, timestampMs = 100L, pressure = 0.5f)
        predictor.recordSample(x = 60f, y = 60f, timestampMs = 95L, pressure = 0.5f)
        assertNull(predictor.predictNextPoint())

        // Stale gap (> 50ms) yields null prediction
        predictor.recordSample(x = 20f, y = 0f, timestampMs = 151L, pressure = 0.5f)
        assertNull(predictor.predictNextPoint())

        // Valid 50ms boundary gap produces a prediction; invalid pressure falls back to 0.5f
        predictor.recordSample(x = 70f, y = 0f, timestampMs = 201L, pressure = Float.NaN)
        val validPrediction = predictor.predictNextPoint()
        assertNotNull(validPrediction)
        assertEquals(82f, validPrediction!!.x, 1e-4f)
        assertEquals(0f, validPrediction.y, 1e-4f)
        assertEquals(213L, validPrediction.timestamp)
        assertEquals(0.5f, validPrediction.pressure, 1e-4f)

        // Out-of-order sample after valid history does not corrupt state
        predictor.recordSample(x = 999f, y = 999f, timestampMs = 190L, pressure = 0.9f)
        val unchanged = predictor.predictNextPoint()
        assertEquals(validPrediction, unchanged)

        // reset() clears history and allows fresh timestamps
        predictor.reset()
        assertNull(predictor.predictNextPoint())

        predictor.recordSample(x = 5f, y = 5f, timestampMs = 10L, pressure = 0.6f)
        assertNull(predictor.predictNextPoint())

        predictor.recordSample(x = 15f, y = 5f, timestampMs = 20L, pressure = 0.6f)
        val afterReset = predictor.predictNextPoint()
        assertNotNull(afterReset)
        assertEquals(27f, afterReset!!.x, 1e-4f)
        assertEquals(5f, afterReset.y, 1e-4f)
        assertEquals(32L, afterReset.timestamp)
    }
}

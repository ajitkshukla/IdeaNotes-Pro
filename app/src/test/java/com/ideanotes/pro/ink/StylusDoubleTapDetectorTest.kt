package com.ideanotes.pro.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.hypot

class StylusDoubleTapDetectorTest {

    private fun buildStroke(points: List<InkPoint>): InkStroke = InkStroke(
        colorArgb = 0xFF1A1C1EL,
        strokeWidth = 3.5f,
        points = points
    )

    /**
     * Helper that synthesizes a straight or multi-point stroke and computes its exact
     * max travel distance from the initial down point, matching on-canvas touch tracking.
     */
    private fun evaluatePolyline(
        detector: StylusDoubleTapDetector,
        coords: List<Pair<Float, Float>>,
        downTimeMs: Long,
        durationMs: Long,
        hasPendingHandwriting: Boolean
    ): TapEvaluationOutcome {
        require(coords.isNotEmpty())
        val downX = coords.first().first
        val downY = coords.first().second
        val upTimeMs = downTimeMs + durationMs
        val stepCount = (coords.size - 1).coerceAtLeast(1)
        val points = coords.mapIndexed { idx, (x, y) ->
            val t = downTimeMs + (durationMs * idx) / stepCount
            InkPoint(x = x, y = y, timestamp = t)
        }
        val maxTravel = coords.maxOf { (x, y) -> hypot(x - downX, y - downY) }
        return detector.evaluateStroke(
            stroke = buildStroke(points),
            downX = downX,
            downY = downY,
            downTimeMs = downTimeMs,
            upTimeMs = upTimeMs,
            maxTravelPx = maxTravel,
            hasPendingHandwriting = hasPendingHandwriting
        )
    }

    private fun evaluateTap(
        detector: StylusDoubleTapDetector,
        x: Float,
        y: Float,
        travelPx: Float,
        downTimeMs: Long,
        durationMs: Long,
        hasPendingHandwriting: Boolean
    ): TapEvaluationOutcome {
        val points = listOf(
            InkPoint(x, y, downTimeMs),
            InkPoint(x + travelPx, y, downTimeMs + durationMs)
        )
        return detector.evaluateStroke(
            stroke = buildStroke(points),
            downX = x,
            downY = y,
            downTimeMs = downTimeMs,
            upTimeMs = downTimeMs + durationMs,
            maxTravelPx = travelPx,
            hasPendingHandwriting = hasPendingHandwriting
        )
    }

    @Test
    fun writingSmallWordThisInTableCell_neverTriggersDoubleTap() {
        val detector = StylusDoubleTapDetector()
        val outcomes = mutableListOf<TapEvaluationOutcome>()

        // Simulate writing "this" inside a compact 100x40px table cell (x in 10..90, y in 8..32).
        // 1) 't' vertical stem: 14px tall, 90ms
        var t = 1_000L
        val tStem = evaluatePolyline(
            detector = detector,
            coords = listOf(14f to 10f, 14f to 17f, 14f to 24f),
            downTimeMs = t,
            durationMs = 90L,
            hasPendingHandwriting = true
        )
        outcomes += tStem
        assertEquals(TapEvaluationOutcome.STROKE, tStem)
        t += 90L

        // 2) 't' horizontal crossbar: 8px wide, 60ms, 100ms later
        t += 100L
        val tBar = evaluatePolyline(
            detector = detector,
            coords = listOf(10f to 15f, 14f to 15f, 18f to 15f),
            downTimeMs = t,
            durationMs = 60L,
            hasPendingHandwriting = true
        )
        outcomes += tBar
        assertEquals(TapEvaluationOutcome.STROKE, tBar)
        t += 60L

        // 3) 'h': 16px tall, 140ms
        t += 95L
        val hStroke = evaluatePolyline(
            detector = detector,
            coords = listOf(26f to 10f, 26f to 26f, 26f to 18f, 33f to 18f, 34f to 26f),
            downTimeMs = t,
            durationMs = 140L,
            hasPendingHandwriting = true
        )
        outcomes += hStroke
        assertEquals(TapEvaluationOutcome.STROKE, hStroke)
        t += 140L

        // 4) 'i' short stem: 10px tall, 70ms
        t += 90L
        val iStem = evaluatePolyline(
            detector = detector,
            coords = listOf(44f to 16f, 44f to 21f, 44f to 26f),
            downTimeMs = t,
            durationMs = 70L,
            hasPendingHandwriting = true
        )
        outcomes += iStem
        assertEquals(TapEvaluationOutcome.STROKE, iStem)
        t += 70L

        // 5) 'i' dot: 2px travel, 40ms, 90ms later -> FIRST_TAP (NOT DOUBLE_TAP)
        t += 90L
        val iDot = evaluateTap(
            detector = detector,
            x = 44f,
            y = 11f,
            travelPx = 2f,
            downTimeMs = t,
            durationMs = 40L,
            hasPendingHandwriting = true
        )
        outcomes += iDot
        assertEquals(TapEvaluationOutcome.FIRST_TAP, iDot)
        t += 40L

        // 6) 's': 12px tall, 110ms, 100ms later -> STROKE (resets pending first tap)
        t += 100L
        val sStroke = evaluatePolyline(
            detector = detector,
            coords = listOf(58f to 15f, 52f to 16f, 54f to 21f, 59f to 24f, 52f to 27f),
            downTimeMs = t,
            durationMs = 110L,
            hasPendingHandwriting = true
        )
        outcomes += sStroke
        assertEquals(TapEvaluationOutcome.STROKE, sStroke)

        assertFalse(
            "Writing 'this' in a small table cell must never trigger DOUBLE_TAP",
            outcomes.contains(TapEvaluationOutcome.DOUBLE_TAP)
        )
    }

    @Test
    fun writingSmallWordsIsItIslandHi_neverTriggersDoubleTap() {
        val detector = StylusDoubleTapDetector()
        val outcomes = mutableListOf<TapEvaluationOutcome>()
        var t = 5_000L

        fun recordPolyline(coords: List<Pair<Float, Float>>, durationMs: Long, gapMs: Long) {
            t += gapMs
            outcomes += evaluatePolyline(detector, coords, t, durationMs, hasPendingHandwriting = true)
            t += durationMs
        }

        fun recordDot(x: Float, y: Float, travelPx: Float, durationMs: Long, gapMs: Long) {
            t += gapMs
            outcomes += evaluateTap(detector, x, y, travelPx, t, durationMs, hasPendingHandwriting = true)
            t += durationMs
        }

        // Word 1: "is" (compact 10px 'i' stem, dot, 10px 's')
        recordPolyline(listOf(12f to 16f, 12f to 26f), durationMs = 75L, gapMs = 0L)
        recordDot(12f, 11f, travelPx = 2f, durationMs = 40L, gapMs = 85L)
        recordPolyline(listOf(24f to 16f, 19f to 18f, 24f to 23f, 19f to 26f), durationMs = 100L, gapMs = 95L)

        // Word 2: "it" (compact 9px 'i' stem, dot, 12px 't' stem, 8px crossbar)
        recordPolyline(listOf(42f to 17f, 42f to 26f), durationMs = 70L, gapMs = 140L)
        recordDot(42f, 12f, travelPx = 1.5f, durationMs = 35L, gapMs = 80L)
        recordPolyline(listOf(52f to 14f, 52f to 26f), durationMs = 80L, gapMs = 90L)
        recordPolyline(listOf(48f to 18f, 56f to 18f), durationMs = 55L, gapMs = 85L)

        // Word 3: "island" (compact 8-12px stems, fast 80-130ms cadence)
        recordPolyline(listOf(10f to 56f, 10f to 65f), durationMs = 65L, gapMs = 150L) // i stem (9px)
        recordDot(10f, 51f, travelPx = 2f, durationMs = 35L, gapMs = 80L)             // i dot
        recordPolyline(listOf(21f to 56f, 16f to 58f, 21f to 62f, 16f to 65f), durationMs = 95L, gapMs = 90L) // s (9px)
        recordPolyline(listOf(28f to 53f, 28f to 65f), durationMs = 75L, gapMs = 85L) // l (12px)
        recordPolyline(listOf(39f to 57f, 34f to 61f, 39f to 65f, 40f to 57f), durationMs = 110L, gapMs = 95L) // a (8px)
        recordPolyline(listOf(46f to 57f, 46f to 65f, 52f to 57f, 52f to 65f), durationMs = 105L, gapMs = 90L) // n (8px)
        recordPolyline(listOf(62f to 53f, 62f to 65f, 57f to 61f, 62f to 58f), durationMs = 115L, gapMs = 100L) // d (12px)

        // Word 4: "hi" (12px 'h', 9px 'i' stem, 'i' dot)
        recordPolyline(listOf(76f to 53f, 76f to 65f, 76f to 59f, 82f to 59f, 82f to 65f), durationMs = 120L, gapMs = 140L)
        recordPolyline(listOf(90f to 56f, 90f to 65f), durationMs = 70L, gapMs = 85L)
        recordDot(90f, 51f, travelPx = 2f, durationMs = 40L, gapMs = 80L)

        assertFalse(
            "Writing compact words 'is', 'it', 'island', 'hi' must produce ZERO DOUBLE_TAP outcomes",
            outcomes.contains(TapEvaluationOutcome.DOUBLE_TAP)
        )
    }

    @Test
    fun twoQuickDotsFarApart_likeDottingTwoIs_neverTriggersDoubleTap() {
        val detector = StylusDoubleTapDetector()

        val firstDot = evaluateTap(
            detector = detector,
            x = 20f,
            y = 15f,
            travelPx = 2f,
            downTimeMs = 2_000L,
            durationMs = 40L,
            hasPendingHandwriting = true
        )
        // 45px away (> 28px slop), 200ms later (within 340ms window)
        val secondDot = evaluateTap(
            detector = detector,
            x = 65f,
            y = 15f,
            travelPx = 2f,
            downTimeMs = 2_240L,
            durationMs = 40L,
            hasPendingHandwriting = true
        )

        assertEquals(TapEvaluationOutcome.FIRST_TAP, firstDot)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, secondDot)
    }

    @Test
    fun twoStationaryTapsTooSlow_neverTriggersDoubleTap() {
        val detector = StylusDoubleTapDetector()

        val firstTap = evaluateTap(
            detector = detector,
            x = 50f,
            y = 50f,
            travelPx = 2f,
            downTimeMs = 3_000L,
            durationMs = 50L,
            hasPendingHandwriting = true
        )
        // Same spot, 400ms after first tap upTime (> 340ms window)
        val secondTap = evaluateTap(
            detector = detector,
            x = 50f,
            y = 50f,
            travelPx = 2f,
            downTimeMs = 3_450L,
            durationMs = 50L,
            hasPendingHandwriting = true
        )

        assertEquals(TapEvaluationOutcome.FIRST_TAP, firstTap)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, secondTap)
    }

    @Test
    fun intentionalStationaryDoubleTap_triggersDoubleTapAndResets() {
        val detector = StylusDoubleTapDetector()

        // Tap 1: 2px travel, 60ms duration
        val tap1 = evaluateTap(
            detector = detector,
            x = 120f,
            y = 80f,
            travelPx = 2f,
            downTimeMs = 4_000L,
            durationMs = 60L,
            hasPendingHandwriting = true
        )
        // Tap 2: 3px travel, 50ms duration, 140ms later, 10px away
        val tap2 = evaluateTap(
            detector = detector,
            x = 126f,
            y = 88f, // hypot(6, 8) = 10px
            travelPx = 3f,
            downTimeMs = 4_200L, // 4060 + 140
            durationMs = 50L,
            hasPendingHandwriting = true
        )
        // Tap 3: 100ms later at the same spot -> must be FIRST_TAP proving state reset
        val tap3 = evaluateTap(
            detector = detector,
            x = 126f,
            y = 88f,
            travelPx = 2f,
            downTimeMs = 4_350L, // 4250 + 100
            durationMs = 45L,
            hasPendingHandwriting = true
        )

        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap1)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tap2)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap3)
    }

    @Test
    fun stationaryTapWithNoPendingHandwriting_returnsStrokeAndDoesNotArm() {
        val detector = StylusDoubleTapDetector()

        val tap1 = evaluateTap(
            detector = detector,
            x = 100f,
            y = 100f,
            travelPx = 2f,
            downTimeMs = 6_000L,
            durationMs = 50L,
            hasPendingHandwriting = false
        )
        val tap2 = evaluateTap(
            detector = detector,
            x = 100f,
            y = 100f,
            travelPx = 2f,
            downTimeMs = 6_150L, // 100ms after tap1 upTime
            durationMs = 50L,
            hasPendingHandwriting = true
        )

        assertEquals(TapEvaluationOutcome.STROKE, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap2)
    }

    @Test
    fun boundaryThresholds_travelSpanDurationWindowAndSlop_enforcedStrictly() {
        val detector = StylusDoubleTapDetector()

        // Exact travel limit (6f) is NOT < 6f -> STROKE
        assertEquals(
            TapEvaluationOutcome.STROKE,
            evaluateTap(detector, 10f, 10f, travelPx = 6f, downTimeMs = 1_000L, durationMs = 40L, hasPendingHandwriting = true)
        )

        // Exact duration limit (180ms) is inclusive -> FIRST_TAP; 181ms -> STROKE
        assertEquals(
            TapEvaluationOutcome.STROKE,
            evaluateTap(detector, 10f, 10f, travelPx = 2f, downTimeMs = 1_200L, durationMs = 181L, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 10f, 10f, travelPx = 2f, downTimeMs = 1_500L, durationMs = 180L, hasPendingHandwriting = true)
        )

        // Exact window limit (340ms) and exact slop limit (28px) are inclusive -> DOUBLE_TAP
        assertEquals(
            TapEvaluationOutcome.DOUBLE_TAP,
            evaluateTap(
                detector,
                x = 38f, // 28px away
                y = 10f,
                travelPx = 2f,
                downTimeMs = 2_020L, // 1680 + 340
                durationMs = 40L,
                hasPendingHandwriting = true
            )
        )

        // Interleaved tap -> stroke -> tap within window/slop must NOT trigger DOUBLE_TAP
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 50f, 50f, travelPx = 1f, downTimeMs = 3_000L, durationMs = 30L, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.STROKE,
            evaluatePolyline(detector, listOf(50f to 50f, 58f to 50f), downTimeMs = 3_080L, durationMs = 40L, hasPendingHandwriting = true)
        )
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 50f, 50f, travelPx = 1f, downTimeMs = 3_180L, durationMs = 30L, hasPendingHandwriting = true)
        )
    }

    @Test
    fun malformedInputs_negativeDurationOrNanTravel_safelyReturnStroke() {
        val detector = StylusDoubleTapDetector()

        // Arm with a valid first tap
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 40f, 40f, travelPx = 1f, downTimeMs = 7_000L, durationMs = 30L, hasPendingHandwriting = true)
        )

        // Negative duration (clock jump) must return STROKE and reset pending state
        val negDurationOutcome = detector.evaluateStroke(
            stroke = buildStroke(listOf(InkPoint(40f, 40f, 7_100L))),
            downX = 40f,
            downY = 40f,
            downTimeMs = 7_100L,
            upTimeMs = 7_050L,
            maxTravelPx = 0f,
            hasPendingHandwriting = true
        )
        assertEquals(TapEvaluationOutcome.STROKE, negDurationOutcome)

        // Subsequent valid tap must be FIRST_TAP, proving state was cleared
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 40f, 40f, travelPx = 1f, downTimeMs = 7_150L, durationMs = 30L, hasPendingHandwriting = true)
        )

        // NaN travel must return STROKE and reset pending state
        val nanTravelOutcome = detector.evaluateStroke(
            stroke = buildStroke(listOf(InkPoint(40f, 40f, 7_220L))),
            downX = 40f,
            downY = 40f,
            downTimeMs = 7_220L,
            upTimeMs = 7_250L,
            maxTravelPx = Float.NaN,
            hasPendingHandwriting = true
        )
        assertEquals(TapEvaluationOutcome.STROKE, nanTravelOutcome)
    }

    @Test
    fun farSecondTapRearmsAtNewLocation_allowingThirdTapToDoubleTap() {
        val detector = StylusDoubleTapDetector()

        // Tap 1 at (20, 20)
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 20f, 20f, travelPx = 1f, downTimeMs = 8_000L, durationMs = 40L, hasPendingHandwriting = true)
        )
        // Tap 2 far away at (100, 20) -> re-arms as FIRST_TAP
        assertEquals(
            TapEvaluationOutcome.FIRST_TAP,
            evaluateTap(detector, 100f, 20f, travelPx = 1f, downTimeMs = 8_150L, durationMs = 40L, hasPendingHandwriting = true)
        )
        // Tap 3 right next to Tap 2 at (105, 22) within window -> DOUBLE_TAP
        assertEquals(
            TapEvaluationOutcome.DOUBLE_TAP,
            evaluateTap(detector, 105f, 22f, travelPx = 1f, downTimeMs = 8_300L, durationMs = 40L, hasPendingHandwriting = true)
        )
    }
}

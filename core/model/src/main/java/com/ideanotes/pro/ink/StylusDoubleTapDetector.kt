package com.ideanotes.pro.ink

import kotlin.math.hypot

enum class TapEvaluationOutcome {
    /** Normal handwriting stroke (not a tap) — commit stroke and reset any pending first tap. */
    STROKE,
    /** Stationary first tap while handwriting is present — arms double-tap window; also indicates whether to commit dot or hold. */
    FIRST_TAP,
    /** Intentional double-tap confirmed — trigger handwriting conversion and reset state. */
    DOUBLE_TAP
}

class StylusDoubleTapDetector(
    private val tapMaxTravelPx: Float = DEFAULT_TAP_MAX_TRAVEL_PX,
    private val tapMaxSpanPx: Float = DEFAULT_TAP_MAX_SPAN_PX,
    private val tapMaxDurationMs: Long = DEFAULT_TAP_MAX_DURATION_MS,
    private val doubleTapWindowMs: Long = DEFAULT_DOUBLE_TAP_WINDOW_MS,
    private val doubleTapSlopPx: Float = DEFAULT_DOUBLE_TAP_SLOP_PX
) {
    companion object {
        const val DEFAULT_TAP_MAX_TRAVEL_PX = 6f
        const val DEFAULT_TAP_MAX_SPAN_PX = 6f
        const val DEFAULT_TAP_MAX_DURATION_MS = 180L
        const val DEFAULT_DOUBLE_TAP_WINDOW_MS = 340L
        const val DEFAULT_DOUBLE_TAP_SLOP_PX = 28f
    }

    private var hasPendingFirstTap: Boolean = false
    private var lastTapX: Float = 0f
    private var lastTapY: Float = 0f
    private var lastTapDownTimeMs: Long = 0L
    private var lastTapUpTimeMs: Long = 0L

    fun evaluateStroke(
        stroke: InkStroke,
        downX: Float,
        downY: Float,
        downTimeMs: Long,
        upTimeMs: Long,
        maxTravelPx: Float,
        hasPendingHandwriting: Boolean
    ): TapEvaluationOutcome {
        if (!downX.isFinite() || !downY.isFinite() || !maxTravelPx.isFinite() ||
            downTimeMs < 0L || upTimeMs < 0L || upTimeMs < downTimeMs
        ) {
            reset()
            return TapEvaluationOutcome.STROKE
        }

        val bounds = stroke.boundingBox()
        val spanW = bounds?.width ?: 0f
        val spanH = bounds?.height ?: 0f
        val durationMs = upTimeMs - downTimeMs

        val isQuickTap = maxTravelPx >= 0f &&
            maxTravelPx < tapMaxTravelPx &&
            spanW < tapMaxSpanPx &&
            spanH < tapMaxSpanPx &&
            durationMs in 0L..tapMaxDurationMs

        if (!isQuickTap || !hasPendingHandwriting) {
            reset()
            return TapEvaluationOutcome.STROKE
        }

        val isWithinWindow = (downTimeMs - lastTapUpTimeMs) in 0L..doubleTapWindowMs
        val isWithinSlop = hypot(downX - lastTapX, downY - lastTapY) <= doubleTapSlopPx

        if (hasPendingFirstTap && isWithinWindow && isWithinSlop) {
            reset()
            return TapEvaluationOutcome.DOUBLE_TAP
        }

        lastTapX = downX
        lastTapY = downY
        lastTapDownTimeMs = downTimeMs
        lastTapUpTimeMs = upTimeMs
        hasPendingFirstTap = true
        return TapEvaluationOutcome.FIRST_TAP
    }

    fun reset() {
        hasPendingFirstTap = false
        lastTapX = 0f
        lastTapY = 0f
        lastTapDownTimeMs = 0L
        lastTapUpTimeMs = 0L
    }
}

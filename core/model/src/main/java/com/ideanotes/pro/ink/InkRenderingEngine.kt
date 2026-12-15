package com.ideanotes.pro.ink

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Pure-JVM variable-pressure nib width and midpoint-smoothed segment builder
 * for expressive stylus strokes (e.g., Lenovo Tab Pen Plus).
 */
object VariablePressureNib {
    private const val DEFAULT_BASE_WIDTH = 1f
    private const val DEFAULT_PRESSURE = 0.5f
    private const val MIN_PRESSURE = 0.1f
    private const val MAX_PRESSURE = 1.5f
    private const val WIDTH_OFFSET = 0.45f
    private const val WIDTH_PRESSURE_SCALE = 0.95f

    data class PressureSegment(
        val x0: Float,
        val y0: Float,
        val x1: Float,
        val y1: Float,
        val width: Float
    )

    fun computeSegmentWidth(
        baseWidth: Float,
        pressure: Float,
        isHighlighter: Boolean = false,
        isShape: Boolean = false
    ): Float {
        val safeBaseWidth = if (baseWidth.isFinite() && baseWidth > 0f) {
            baseWidth
        } else {
            DEFAULT_BASE_WIDTH
        }
        if (isHighlighter || isShape) {
            return safeBaseWidth
        }

        val safePressure = if (pressure.isFinite() && pressure > 0f) {
            pressure
        } else {
            DEFAULT_PRESSURE
        }
        val clampedPressure = safePressure.coerceIn(MIN_PRESSURE, MAX_PRESSURE)
        val computed = safeBaseWidth * (WIDTH_OFFSET + WIDTH_PRESSURE_SCALE * clampedPressure)
        return if (computed.isFinite() && computed > 0f) computed else safeBaseWidth
    }

    fun buildVariablePressureSegments(stroke: InkStroke): List<PressureSegment> {
        if (stroke.points.size < 2) return emptyList()

        val validPoints = stroke.points.filter { it.x.isFinite() && it.y.isFinite() }
        if (validPoints.size < 2) return emptyList()

        val lastSegmentIndex = validPoints.size - 2
        val segments = ArrayList<PressureSegment>(validPoints.size - 1)
        var prevX = validPoints[0].x
        var prevY = validPoints[0].y

        for (i in 0..lastSegmentIndex) {
            val p0 = validPoints[i]
            val p1 = validPoints[i + 1]
            val avgPressure = (p0.pressure + p1.pressure) * 0.5f
            val width = computeSegmentWidth(
                baseWidth = stroke.strokeWidth,
                pressure = avgPressure,
                isHighlighter = stroke.isHighlighter,
                isShape = stroke.isShape
            )

            val endX = if (i == lastSegmentIndex) p1.x else (p0.x * 0.5f + p1.x * 0.5f)
            val endY = if (i == lastSegmentIndex) p1.y else (p0.y * 0.5f + p1.y * 0.5f)

            if (prevX.isFinite() && prevY.isFinite() &&
                endX.isFinite() && endY.isFinite() &&
                width.isFinite()
            ) {
                segments.add(
                    PressureSegment(
                        x0 = prevX,
                        y0 = prevY,
                        x1 = endX,
                        y1 = endY,
                        width = width
                    )
                )
            }

            prevX = endX
            prevY = endY
        }

        return segments
    }
}

/**
 * Pure-JVM viewport culler for paper rule/grid lines so only visible lines
 * (plus a small overscan margin) are emitted during canvas rendering.
 */
object PaperViewportCuller {
    data class VisibleRange(
        val startIndex: Int,
        val endIndex: Int
    ) {
        val isEmpty: Boolean
            get() = startIndex > endIndex || endIndex < 1
    }

    fun computeLineRange(
        stepPx: Float,
        totalSpanPx: Float,
        visibleStartPx: Float = 0f,
        visibleEndPx: Float = totalSpanPx,
        overscanSteps: Int = 2
    ): VisibleRange {
        if (!stepPx.isFinite() || stepPx <= 0f || !totalSpanPx.isFinite() || totalSpanPx < stepPx) {
            return VisibleRange(1, 0)
        }

        val maxRatio = totalSpanPx / stepPx
        if (!maxRatio.isFinite()) {
            return VisibleRange(1, 0)
        }
        val maxIndex = floor(maxRatio).toInt()
        if (maxIndex < 1) {
            return VisibleRange(1, 0)
        }

        val vStart = if (visibleStartPx.isNaN()) 0f else visibleStartPx.coerceIn(0f, totalSpanPx)
        val vEnd = if (visibleEndPx.isFinite()) visibleEndPx.coerceIn(vStart, totalSpanPx) else totalSpanPx
        val safeOverscan = overscanSteps.coerceAtLeast(0)

        val startIndex = (floor(vStart / stepPx).toInt() - safeOverscan).coerceIn(1, maxIndex)
        val endIndex = (ceil(vEnd / stepPx).toInt() + safeOverscan).coerceIn(startIndex, maxIndex)
        return VisibleRange(startIndex, endIndex)
    }
}

/**
 * Zero-allocation 3-sample stylus motion predictor for low-latency stroke tip
 * extrapolation with damped acceleration on curved paths.
 */
class StylusMotionPredictor(
    private val lookAheadMs: Long = 12L,
    private val maxExtrapolationPx: Float = 48f
) {
    private var sampleCount: Int = 0

    // Slot 0 = oldest, Slot 1 = previous, Slot 2 = latest
    private var x0: Float = 0f
    private var y0: Float = 0f
    private var t0: Long = 0L

    private var x1: Float = 0f
    private var y1: Float = 0f
    private var t1: Long = 0L

    private var x2: Float = 0f
    private var y2: Float = 0f
    private var t2: Long = 0L
    private var p2: Float = 0.5f

    fun recordSample(x: Float, y: Float, timestampMs: Long, pressure: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        if (sampleCount > 0 && timestampMs <= t2) return

        val safePressure = if (pressure.isFinite() && pressure > 0f) pressure else 0.5f

        when (sampleCount) {
            0 -> {
                x2 = x
                y2 = y
                t2 = timestampMs
                p2 = safePressure
                sampleCount = 1
            }
            1 -> {
                x1 = x2
                y1 = y2
                t1 = t2
                x2 = x
                y2 = y
                t2 = timestampMs
                p2 = safePressure
                sampleCount = 2
            }
            else -> {
                x0 = x1
                y0 = y1
                t0 = t1
                x1 = x2
                y1 = y2
                t1 = t2
                x2 = x
                y2 = y
                t2 = timestampMs
                p2 = safePressure
                sampleCount = 3
            }
        }
    }

    fun predictNextPoint(): InkPoint? {
        if (sampleCount < 2 || lookAheadMs <= 0L) return null

        val dt = t2 - t1
        if (dt !in MIN_SAMPLE_DT_MS..MAX_SAMPLE_DT_MS) return null

        val dtF = dt.toFloat()
        val vx = (x2 - x1) / dtF
        val vy = (y2 - y1) / dtF
        if (!vx.isFinite() || !vy.isFinite()) return null

        var ax = 0f
        var ay = 0f
        if (sampleCount >= 3) {
            val dtPrev = t1 - t0
            if (dtPrev in MIN_SAMPLE_DT_MS..MAX_SAMPLE_DT_MS) {
                val dtPrevF = dtPrev.toFloat()
                val prevVx = (x1 - x0) / dtPrevF
                val prevVy = (y1 - y0) / dtPrevF
                val avgDt = (dtF + dtPrevF) * 0.5f
                val candidateAx = (vx - prevVx) / avgDt
                val candidateAy = (vy - prevVy) / avgDt
                if (candidateAx.isFinite() && candidateAy.isFinite()) {
                    ax = candidateAx
                    ay = candidateAy
                }
            }
        }

        val lookAheadF = lookAheadMs.toFloat()
        val accelFactor = ACCELERATION_DAMPING * 0.5f * lookAheadF * lookAheadF
        var dx = vx * lookAheadF + ax * accelFactor
        var dy = vy * lookAheadF + ay * accelFactor
        if (!dx.isFinite() || !dy.isFinite()) return null

        val safeMaxPx = if (maxExtrapolationPx.isFinite() && maxExtrapolationPx > 0f) {
            maxExtrapolationPx
        } else {
            0f
        }
        val magnitude = hypot(dx, dy)
        if (!magnitude.isFinite()) return null
        if (magnitude > safeMaxPx && magnitude > 0f) {
            val scale = safeMaxPx / magnitude
            dx *= scale
            dy *= scale
        }

        val predictedX = x2 + dx
        val predictedY = y2 + dy
        if (!predictedX.isFinite() || !predictedY.isFinite()) return null

        return InkPoint(
            x = predictedX,
            y = predictedY,
            timestamp = t2 + lookAheadMs,
            pressure = p2
        )
    }

    fun reset() {
        sampleCount = 0
        x0 = 0f
        y0 = 0f
        t0 = 0L
        x1 = 0f
        y1 = 0f
        t1 = 0L
        x2 = 0f
        y2 = 0f
        t2 = 0L
        p2 = 0.5f
    }

    private companion object {
        const val MIN_SAMPLE_DT_MS = 1L
        const val MAX_SAMPLE_DT_MS = 50L
        const val ACCELERATION_DAMPING = 0.25f
    }
}

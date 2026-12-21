package com.ideanotes.pro.ink

import kotlin.math.sqrt
import kotlin.math.roundToLong

/** Clip a freehand polyline against a circular eraser, preserving stroke styling.
 *  Interpolate intersections so sparse strokes do not disappear as whole segments. */
internal object PartialInkEraser {
    private const val EPS = 1e-7

    fun clip(stroke: InkStroke, x: Float, y: Float, radius: Float): List<InkStroke> {
        val points = stroke.points
        if (points.isEmpty()) return listOf(stroke)
        val r = (radius + stroke.strokeWidth * 0.5f).toDouble()
        val r2 = r * r
        fun distance2(p: InkPoint): Double {
            val dx = p.x.toDouble() - x
            val dy = p.y.toDouble() - y
            return dx * dx + dy * dy
        }
        if (points.size == 1) return if (distance2(points.first()) <= r2) emptyList() else listOf(stroke)

        val fragments = mutableListOf<InkStroke>()
        val run = mutableListOf<InkPoint>()
        var changed = false
        fun add(point: InkPoint) { if (run.lastOrNull() != point) run.add(point) }
        fun flush() {
            if (run.isNotEmpty()) fragments.add(stroke.copy(points = run.toList()))
            run.clear()
        }
        fun interpolate(a: InkPoint, b: InkPoint, t: Double): InkPoint {
            if (t <= EPS) return a
            if (t >= 1.0 - EPS) return b
            return InkPoint(
                (a.x + (b.x.toDouble() - a.x) * t).toFloat(),
                (a.y + (b.y.toDouble() - a.y) * t).toFloat(),
                a.timestamp + ((b.timestamp.toDouble() - a.timestamp) * t).roundToLong(),
                (a.pressure + (b.pressure.toDouble() - a.pressure) * t).toFloat()
            )
        }
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val ax = a.x.toDouble() - x
            val ay = a.y.toDouble() - y
            val dx = b.x.toDouble() - a.x
            val dy = b.y.toDouble() - a.y
            val aa = dx * dx + dy * dy
            val c = ax * ax + ay * ay - r2
            if (aa <= EPS) {
                if (c < 0.0) { changed = true; flush() }
                else { add(a); add(b) }
                continue
            }
            val bb = 2.0 * (ax * dx + ay * dy)
            val disc = bb * bb - 4.0 * aa * c
            if (disc <= 0.0) { add(a); add(b); continue }
            val root = sqrt(disc)
            val enter = ((-bb - root) / (2.0 * aa)).coerceIn(0.0, 1.0)
            val exit = ((-bb + root) / (2.0 * aa)).coerceIn(0.0, 1.0)
            if (exit - enter <= EPS) { add(a); add(b); continue }
            changed = true
            if (enter > EPS) { add(a); add(interpolate(a, b, enter)) }
            flush()
            if (exit < 1.0 - EPS) { add(interpolate(a, b, exit)); add(b) }
        }
        flush()
        return if (changed) fragments else listOf(stroke)
    }
}

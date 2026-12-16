package com.ideanotes.pro.ink

import kotlin.math.abs
import kotlin.math.hypot

/** Conservative one-pass fitting for the optional Draw tool. Uncertain sketches stay intact. */
object FreehandShape {
    fun tidy(stroke: InkStroke): InkStroke {
        val pts = stroke.points
        if (!stroke.isDrawing || stroke.isHighlighter || stroke.isShape ||
            pts.size !in 3..8192 || pts.any { !it.x.isFinite() || !it.y.isFinite() }
        ) return stroke
        val a = pts.first()
        val b = pts.last()
        val dx = b.x - a.x
        val dy = b.y - a.y
        val chord = hypot(dx, dy)
        val bounds = stroke.boundingBox() ?: return stroke
        val size = minOf(bounds.width, bounds.height)
        if (!chord.isFinite() || !bounds.width.isFinite() || !bounds.height.isFinite()) return stroke

        fun generate(kind: ShapeKind, x: Float, y: Float, endX: Float, endY: Float) =
            ShapeStrokeGenerator.generate(kind, x, y, endX, endY, stroke.colorArgb, stroke.strokeWidth, a.timestamp)

        if (chord >= 48f && chord > size * .25f) {
            var distance = 0f
            var prev = a
            for (p in pts) {
                val offset = abs((p.x - a.x) * dy - (p.y - a.y) * dx) / chord
                if (offset > maxOf(2f, chord * .035f)) return stroke
                distance += hypot(p.x - prev.x, p.y - prev.y)
                prev = p
            }
            return if (distance <= chord * 1.1f) generate(ShapeKind.LINE, a.x, a.y, b.x, b.y) else stroke
        }
        if (size < 36f || chord > size * .23f || pts.size < 9) return stroke

        // Normalize to [-1,1] on each axis. Weight errors by segment length so that
        // pauses at corners cannot bias classification. Signed area rejects retracing.
        var area = 0f
        var length = 0f
        var rect = 0f
        var oval = 0f
        var diamond = 0f
        var x = (b.x - bounds.minX) / bounds.width * 2f - 1f
        var y = (b.y - bounds.minY) / bounds.height * 2f - 1f
        for (p in pts) {
            val nx = (p.x - bounds.minX) / bounds.width * 2f - 1f
            val ny = (p.y - bounds.minY) / bounds.height * 2f - 1f
            val step = hypot(nx - x, ny - y)
            val u = abs(nx + x) * .5f
            val v = abs(ny + y) * .5f
            rect += step * abs(maxOf(u, v) - 1f)
            oval += step * abs(hypot(u, v) - 1f)
            diamond += step * abs(u + v - 1f)
            length += step
            area += x * ny - nx * y
            x = nx
            y = ny
        }
        val fraction = abs(area) / 8f
        val kind = when {
            fraction in .87f..1.01f && length in 7f..9f && rect < .085f * length -> ShapeKind.RECTANGLE
            fraction in 0.67f..0.86f && length in 5.5f..7.4f && oval < .085f * length -> ShapeKind.CIRCLE
            fraction in 0.41f..0.59f && length in 5f..6.7f && diamond < .10f * length -> ShapeKind.DIAMOND
            else -> return stroke
        }
        return generate(kind, bounds.minX, bounds.minY, bounds.maxX, bounds.maxY)
    }
}

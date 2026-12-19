package com.ideanotes.pro.ink

import kotlin.math.abs
import kotlin.math.hypot

/** Bounded single-stroke fitting for Pen and Draw. Uncertain sketches stay intact. */
object FreehandShape {
    fun tidy(stroke: InkStroke, zoom: Float = 1f): InkStroke {
        if (!zoom.isFinite() || zoom <= 0f) return stroke
        val strict = fit(stroke, zoom)
        val pts = stroke.points
        if (strict.isShape || !stroke.isDrawing || stroke.isHighlighter ||
            pts.size !in 12..8192 || pts.any { !it.x.isFinite() || !it.y.isFinite() }) return strict

        val box = stroke.boundingBox() ?: return stroke
        val short = minOf(box.width, box.height)
        if (!short.isFinite() || short * zoom < 36f) return stroke
        val path = FloatArray(pts.size)
        for (i in 1..pts.lastIndex) {
            val p = pts[i]
            val q = pts[i - 1]
            path[i] = path[i - 1] + hypot(p.x - q.x, p.y - q.y)
        }
        val total = path.last()
        if (!total.isFinite() || total <= 0f) return stroke

        // One overshooting end may overlap the rim. Retain at least 80% by length.
        for (trimStart in listOf(false, true)) {
            val anchor = if (trimStart) pts.last() else pts.first()
            var best = .19f * short
            var cut = -1
            for (i in pts.indices) {
                val discarded = if (trimStart) path[i] else total - path[i]
                if (discarded > total * .20f) continue
                val gap = hypot(pts[i].x - anchor.x, pts[i].y - anchor.y)
                if (gap < best) {
                    best = gap
                    cut = i
                }
            }
            if (cut < 0) continue
            val start = if (trimStart) cut else 0
            val end = if (trimStart) pts.lastIndex else cut
            if (end - start < 10) continue
            val core = stroke.copy(points = pts.subList(start, end + 1))
            val bounds = core.boundingBox() ?: continue
            if (minOf(bounds.width, bounds.height) * zoom < 36f) continue
            // A tail through the middle or outside the oval is intentional ink.
            if (pts.indices.any { i ->
                    i !in start..end && hypot(
                        2f * (pts[i].x - bounds.minX) / bounds.width - 1f,
                        2f * (pts[i].y - bounds.minY) / bounds.height - 1f
                    ) !in .67f..1.30f
                }) continue
            val fitted = fit(core, zoom, ovalOnly = true)
            if (fitted.isShape) return fitted
        }
        return stroke
    }

    private fun fit(stroke: InkStroke, zoom: Float, ovalOnly: Boolean = false): InkStroke {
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

        if (chord * zoom >= 48f && chord > size * .25f) {
            var distance = 0f
            var prev = a
            for (p in pts) {
                val offset = abs((p.x - a.x) * dy - (p.y - a.y) * dx) / chord
                if (offset > maxOf(2f / zoom, chord * .035f)) return stroke
                distance += hypot(p.x - prev.x, p.y - prev.y)
                prev = p
            }
            return if (distance <= chord * 1.1f) generate(ShapeKind.LINE, a.x, a.y, b.x, b.y) else stroke
        }
        if (size * zoom < 36f || chord > size * .23f) return stroke

        // A tilted rectangle can have the same area and perimeter as an ellipse.
        // Check straight sides before either oval pass, including an overlap-trimmed loop.
        PolygonFit.recognize(stroke)?.let { return it }
        if (pts.size < 9) return stroke

        // Normalize to [-1,1] on each axis. Weight errors by segment length so that
        // pauses at corners cannot bias classification. Signed area rejects retracing.
        var area = 0f
        var unsignedArea = 0f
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
            unsignedArea += abs(x * ny - nx * y)
            x = nx
            y = ny
        }
        val fraction = abs(area) / 8f
        val kind = when {
            ovalOnly && fraction in 0.64f..0.87f && length in 5.45f..7.45f &&
                abs(area) >= .92f * unsignedArea && oval < .14f * length -> ShapeKind.CIRCLE
            ovalOnly -> return stroke
            fraction in .87f..1.01f && length in 7f..9f && rect < .085f * length -> ShapeKind.RECTANGLE
            fraction in 0.67f..0.86f && length in 5.5f..7.4f && oval < .085f * length -> ShapeKind.CIRCLE
            fraction in 0.41f..0.59f && length in 5f..6.7f && diamond < .10f * length -> ShapeKind.DIAMOND
            else -> return stroke
        }
        return generate(kind, bounds.minX, bounds.minY, bounds.maxX, bounds.maxY)
    }
}

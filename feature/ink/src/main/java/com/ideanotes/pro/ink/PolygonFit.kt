package com.ideanotes.pro.ink

import kotlin.math.abs
import kotlin.math.hypot

/** Fit a closed path in a fixed number of linear passes, starting anywhere along a side. */
internal object PolygonFit {
    fun recognize(stroke: InkStroke): InkStroke? {
        val p = stroke.points
        val n = p.size
        if (n < 4) return null
        val box = stroke.boundingBox() ?: return null
        val short = minOf(box.width, box.height)
        if (short <= 0f || !short.isFinite()) return null
        fun distance(a: InkPoint, b: InkPoint) = hypot(a.x - b.x, a.y - b.y)
        fun farthest(i: Int) = p.indices.maxByOrNull { distance(p[i], p[it]) }!!
        val first = farthest(0)
        val second = farthest(first)
        if (first == second) return null
        val corners = mutableListOf(first, second).apply { sort() }

        // Split the most curved side. Stop as soon as all three or four edges fit.
        while (corners.size <= 4) {
            var worst = 0f
            var split = -1
            var straight = true
            for (k in corners.indices) {
                val from = corners[k]
                val to = corners.getOrNull(k + 1) ?: (corners.first() + n)
                val a = p[from]
                val b = p[to % n]
                val chord = distance(a, b)
                if (chord < short * .24f || !chord.isFinite()) return null
                var length = 0f
                var integral = 0f
                var previous = 0f
                var peak = 0f
                for (j in from + 1..to) {
                    val q = p[j % n]
                    val error = abs((q.x - a.x) * (b.y - a.y) -
                        (q.y - a.y) * (b.x - a.x)) / chord
                    val step = distance(q, p[(j - 1) % n])
                    length += step
                    integral += step * (previous + error) * .5f
                    previous = error
                    peak = maxOf(peak, error)
                    if (j < to && error > worst) {
                        worst = error
                        split = j % n
                    }
                }
                // Distance weighting prevents pauses at a corner from hiding a curved edge.
                val scale = minOf(chord, short * 1.4f)
                val meanLimit = if (corners.size == 3) .085f else .080f
                val detourLimit = if (corners.size == 4) 1.25f else 1.17f
                if (length > chord * detourLimit || peak > scale * .125f ||
                    integral > length * scale * meanLimit) straight = false
            }
            if (corners.size >= 3 && straight) break
            if (corners.size == 4 || split < 0 || worst < short * .13f) return null
            corners.add(split)
            corners.sort()
        }

        val vertices = corners.map { p[it] }
        val count = vertices.size
        var winding = 0f
        var diamond = count == 4
        var axisAligned = count == 4
        var rectangular = count == 4
        for (i in vertices.indices) {
            val a = vertices[(i + count - 1) % count]
            val b = vertices[i]
            val c = vertices[(i + 1) % count]
            val turn = ((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)) /
                (distance(a, b) * distance(b, c))
            if (!turn.isFinite() || abs(turn) < .35f || turn * winding < 0f) return null
            winding = turn
            rectangular = rectangular && abs(turn) >= .90f
            val x = abs(2f * (b.x - box.minX) / box.width - 1f)
            val y = abs(2f * (b.y - box.minY) / box.height - 1f)
            diamond = diamond && minOf(x, y) < .18f && maxOf(x, y) > .82f
            axisAligned = axisAligned && minOf(x, y) > .84f
        }

        val time = p.first().timestamp
        if (count == 4 && !diamond && !rectangular) return null
        if (diamond || axisAligned) {
            return ShapeStrokeGenerator.generate(
                if (diamond) ShapeKind.DIAMOND else ShapeKind.RECTANGLE,
                box.minX, box.minY, box.maxX, box.maxY,
                stroke.colorArgb, stroke.strokeWidth, time
            )
        }

        // Preserve the actual apex of a triangle. Square up tilted boxes around their centre.
        val clean = if (count == 3) vertices else {
            val (a, b, c, d) = vertices
            val dx = (b.x - a.x) + (c.x - d.x)
            val dy = (b.y - a.y) + (c.y - d.y)
            val span = hypot(dx, dy)
            if (!span.isFinite() || span <= 0f) return null
            val ux = dx / span
            val uy = dy / span
            val cx = (a.x + b.x + c.x + d.x) * .25f
            val cy = (a.y + b.y + c.y + d.y) * .25f
            val halfHeight = ((d.y - a.y + c.y - b.y) * ux - (d.x - a.x + c.x - b.x) * uy) * .25f
            List(4) { i ->
                val u = if (i == 0 || i == 3) -span * .25f else span * .25f
                val v = if (i < 2) -halfHeight else halfHeight
                InkPoint(cx + u * ux - v * uy, cy + u * uy + v * ux, time)
            }
        }
        return InkStroke(
            colorArgb = stroke.colorArgb,
            strokeWidth = stroke.strokeWidth,
            points = (clean + clean.first()).mapIndexed { i, v ->
                InkPoint(v.x, v.y, time + i * 5L, .8f)
            },
            isHighlighter = false,
            isShape = true
        )
    }
}

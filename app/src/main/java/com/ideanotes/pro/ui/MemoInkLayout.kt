package com.ideanotes.pro.ui

import com.ideanotes.pro.ink.InkStroke

/** Read-only projection of linked ink. Keep audio offsets separate from the tablet's event clock. */
internal class MemoInkTrace(
    val stroke: InkStroke,
    val startMs: Int,
    val x: FloatArray,
    val y: FloatArray,
    val width: Float
) {
    private val first = stroke.points.first().timestamp
    private val timed = first >= 0L && stroke.points.indices.all {
        it == 0 || stroke.points[it].timestamp >= stroke.points[it - 1].timestamp
    }

    // A missing or malformed event clock still allows stroke-by-stroke replay.
    fun visibleCount(positionMs: Int): Int {
        if (positionMs < startMs) return 0
        if (!timed || stroke.isShape) return x.size
        val elapsed = (positionMs - startMs).toLong()
        var lo = 0
        var hi = x.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (stroke.points[mid].timestamp - first <= elapsed) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private val left = x.min()
    private val right = x.max()
    private val top = y.min()
    private val bottom = y.max()

    fun distanceSquared(px: Float, py: Float, radius: Float): Float {
        if (px < left - radius || px > right + radius || py < top - radius || py > bottom + radius)
            return Float.POSITIVE_INFINITY
        var nearest = Float.POSITIVE_INFINITY
        // Project onto each segment, including shapes represented by just two endpoints.
        for (i in x.indices) {
            val j = (i - 1).coerceAtLeast(0)
            val dx = x[i] - x[j]
            val dy = y[i] - y[j]
            val norm = dx * dx + dy * dy
            val fraction = if (norm == 0f) 0f else
                (((px - x[j]) * dx + (py - y[j]) * dy) / norm).coerceIn(0f, 1f)
            val ex = px - (x[j] + dx * fraction)
            val ey = py - (y[j] + dy * fraction)
            nearest = minOf(nearest, ex * ex + ey * ey)
        }
        return nearest
    }
}

internal fun memoInkLayout(
    strokes: List<InkStroke>, width: Int, height: Int, density: Float
): List<MemoInkTrace> {
    if (width <= 0 || height <= 0 || !density.isFinite() || density <= 0f) return emptyList()
    val valid = strokes.filter { stroke ->
        stroke.memoCue?.isValid == true && stroke.points.isNotEmpty() &&
            stroke.points.all { it.x.isFinite() && it.y.isFinite() }
    }
    if (valid.isEmpty()) return emptyList()
    val bounds = valid.map { requireNotNull(it.boundingBox()) }
    val minX = bounds.minOf { it.minX }.toDouble()
    val minY = bounds.minOf { it.minY }.toDouble()
    val dx = bounds.maxOf { it.maxX } - minX
    val dy = bounds.maxOf { it.maxY } - minY
    val padding = minOf(14.0 * density, minOf(width, height) / 4.0)
    val scale = minOf((width - 2 * padding) / dx.coerceAtLeast(1.0),
        (height - 2 * padding) / dy.coerceAtLeast(1.0))
    val left = (width - dx * scale) / 2.0
    val top = (height - dy * scale) / 2.0
    return valid.sortedBy { it.memoCue?.offsetMs }.map { stroke ->
        val pts = stroke.points
        val nib = stroke.strokeWidth.takeIf { it.isFinite() && it > 0f } ?: 2f
        MemoInkTrace(
            stroke, requireNotNull(stroke.memoCue).offsetMs,
            FloatArray(pts.size) { (left + (pts[it].x - minX) * scale).toFloat() },
            FloatArray(pts.size) { (top + (pts[it].y - minY) * scale).toFloat() },
            (nib * scale).toFloat().coerceIn(1.2f * density, (if (stroke.isHighlighter) 12f else 5f) * density)
        )
    }
}

internal fun nearestMemoCue(traces: List<MemoInkTrace>, x: Float, y: Float, radius: Float): Int? {
    if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0f) return null
    var best = radius * radius
    var offset: Int? = null
    for (trace in traces) {
        val distance = trace.distanceSquared(x, y, radius)
        if (distance <= best) {
            best = distance
            offset = trace.startMs
        }
    }
    return offset
}

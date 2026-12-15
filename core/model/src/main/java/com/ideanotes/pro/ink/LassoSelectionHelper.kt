package com.ideanotes.pro.ink

import kotlin.math.ceil

/**
 * Pure-Kotlin geometry and pagination helpers for v2.2.0 Lasso Selection and Paged Notebook mode.
 */
object LassoSelectionHelper {

    /**
     * Computes the axis-aligned bounding box [InkBounds] of [polygon],
     * or `null` if [polygon] has fewer than 3 vertices or no finite vertices.
     */
    fun computeLassoBounds(polygon: List<InkPoint>): InkBounds? {
        if (polygon.size < 3) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (pt in polygon) {
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
        }
        if (!minX.isFinite()) return null
        return InkBounds(minX, minY, maxX, maxY)
    }

    /**
     * Standard even-odd ray-casting point-in-polygon test.
     * Returns `false` if [polygon] has fewer than 3 vertices or coordinates are non-finite.
     */
    fun isPointInPolygon(x: Float, y: Float, polygon: List<InkPoint>): Boolean {
        if (polygon.size < 3 || !x.isFinite() || !y.isFinite()) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersects = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / (yj - yi) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Given a list of character center coordinates in document space (parallel to text indices;
     * null for newlines or unmeasured chars) and a [lassoPolygon], returns the inclusive-exclusive
     * `(start, end)` range covering ONLY the non-whitespace characters whose centers fall inside
     * [lassoPolygon], or `null` if no non-whitespace character is inside the polygon.
     */
    fun findCharRangeInLasso(
        text: String,
        charCentersDoc: List<Pair<Float, Float>?>,
        lassoPolygon: List<InkPoint>
    ): Pair<Int, Int>? {
        if (text.isEmpty() || lassoPolygon.size < 3 || charCentersDoc.size != text.length) return null
        val lassoBounds = computeLassoBounds(lassoPolygon) ?: return null

        var firstHit = -1
        var lastHit = -1
        for (i in text.indices) {
            if (text[i].isWhitespace()) continue
            val center = charCentersDoc[i] ?: continue
            if (center.first < lassoBounds.minX || center.first > lassoBounds.maxX ||
                center.second < lassoBounds.minY || center.second > lassoBounds.maxY
            ) {
                continue
            }
            if (isPointInPolygon(center.first, center.second, lassoPolygon)) {
                if (firstHit == -1) firstHit = i
                lastHit = i
            }
        }
        return if (firstHit == -1) null else firstHit to (lastHit + 1)
    }

    /**
     * Returns the indices of all strokes enclosed by [lassoPolygon].
     * Uses lasso bounding-box rejection first, then selects a stroke if its bounding-box center
     * or at least 40% of its points lie inside [lassoPolygon].
     */
    fun findStrokesInLasso(strokes: List<InkStroke>, lassoPolygon: List<InkPoint>): Set<Int> {
        if (strokes.isEmpty()) return emptySet()
        val lassoBounds = computeLassoBounds(lassoPolygon) ?: return emptySet()

        val selected = linkedSetOf<Int>()
        for (index in strokes.indices) {
            val stroke = strokes[index]
            if (stroke.points.isEmpty()) continue
            val strokeBounds = stroke.boundingBox() ?: continue
            if (!strokeBounds.intersectsBounds(lassoBounds)) continue

            if (isPointInPolygon(strokeBounds.centerX, strokeBounds.centerY, lassoPolygon)) {
                selected.add(index)
                continue
            }

            var insideCount = 0
            for (pt in stroke.points) {
                if (isPointInPolygon(pt.x, pt.y, lassoPolygon)) {
                    insideCount++
                }
            }
            if (insideCount * 5 >= stroke.points.size * 2) {
                selected.add(index)
            }
        }
        return selected
    }

    /**
     * Computes the union [InkBounds] of all strokes at [selectedIndices], or `null` if empty.
     */
    fun computeSelectionBounds(strokes: List<InkStroke>, selectedIndices: Set<Int>): InkBounds? {
        if (selectedIndices.isEmpty() || strokes.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var found = false

        for (index in selectedIndices) {
            if (index !in strokes.indices) continue
            val box = strokes[index].boundingBox() ?: continue
            if (box.minX < minX) minX = box.minX
            if (box.minY < minY) minY = box.minY
            if (box.maxX > maxX) maxX = box.maxX
            if (box.maxY > maxY) maxY = box.maxY
            found = true
        }
        return if (found) InkBounds(minX, minY, maxX, maxY) else null
    }

    /**
     * Pure-Kotlin page count helper for Paged notebook mode.
     */
    fun computePageCount(contentMaxYPx: Float, pageHeightPx: Float, minPages: Int = 1): Int {
        val safeMin = minPages.coerceIn(1, 30)
        if (!pageHeightPx.isFinite() || pageHeightPx <= 0f) return safeMin
        val safeMaxY = if (contentMaxYPx.isFinite()) contentMaxYPx else 0f
        return maxOf(safeMin, ceil((safeMaxY + 120f) / pageHeightPx).toInt().coerceIn(1, 30))
    }
}

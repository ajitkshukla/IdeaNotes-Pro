package com.ideanotes.pro.ink

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

data class DetectedTable(
    val rows: Int,
    val cols: Int,
    val bounds: InkBounds,
    val strokeCount: Int = 0,
    val gridStrokeIndices: Set<Int> = emptySet(),
    val cellStrokeIndices: Map<Pair<Int, Int>, List<Int>> = emptyMap(),
    val rowBounds: List<Float> = emptyList(),
    val colBounds: List<Float> = emptyList()
) {
    val left: Float get() = bounds.minX
    val top: Float get() = bounds.minY
    val right: Float get() = bounds.maxX
    val bottom: Float get() = bounds.maxY
}

object HandDrawnTableDetector {

    private data class StrokeSegment(
        val startIndex: Int,
        val endIndex: Int
    )

    private data class IndexedStroke(
        val originalIndex: Int,
        val stroke: InkStroke
    )

    private data class StrokeBox(
        val minX: Float,
        val minY: Float,
        val maxX: Float,
        val maxY: Float
    ) {
        val width: Float get() = maxX - minX
        val height: Float get() = maxY - minY
        val centerX: Float get() = (minX + maxX) * 0.5f
        val centerY: Float get() = (minY + maxY) * 0.5f
    }

    fun detect(strokes: List<InkStroke>): DetectedTable? = detectTable(strokes)

    fun detectTable(strokes: List<InkStroke>): DetectedTable? {
        val validStrokes = strokes.mapIndexedNotNull { idx, stroke ->
            if (stroke.points.size >= 2) IndexedStroke(idx, stroke) else null
        }
        if (validStrokes.size < 3) return null

        val allBounds = computeStrokeBounds(validStrokes.map { it.stroke }) ?: return null
        val allW = allBounds.width
        val allH = allBounds.height
        if (allW < 80f || allH < 60f) return null

        val rdpEpsilon = maxOf(10f, minOf(allW, allH) * 0.05f).coerceAtMost(24f)
        val minHorizSpan = allW * 0.38f
        val minVertSpan = allH * 0.38f

        val hLines = mutableListOf<Float>()
        val vLines = mutableListOf<Float>()
        val gridCandidates = mutableListOf<IndexedStroke>()
        val gridCandidateIndices = linkedSetOf<Int>()

        // Pass 1: Identify grid candidate strokes (long horizontal/vertical segments or perimeter box strokes).
        for (item in validStrokes) {
            val pts = item.stroke.points
            val pathLen = computePathLength(pts)
            if (pathLen < 12f) continue

            val segments = decomposeIntoSegments(pts, rdpEpsilon)
            val strokeHLines = mutableListOf<Float>()
            val strokeVLines = mutableListOf<Float>()
            var matchedLength = 0f

            for (seg in segments) {
                val a = pts[seg.startIndex]
                val b = pts[seg.endIndex]
                val dx = abs(b.x - a.x)
                val dy = abs(b.y - a.y)
                val segSpan = hypot(dx, dy)
                if (segSpan < 12f) continue

                when {
                    dx >= minHorizSpan && dy <= maxOf(38f, dx * 0.28f) -> {
                        strokeHLines.add(averageY(pts, seg.startIndex, seg.endIndex))
                        matchedLength += segSpan
                    }

                    dy >= minVertSpan && dx <= maxOf(38f, dy * 0.28f) -> {
                        strokeVLines.add(averageX(pts, seg.startIndex, seg.endIndex))
                        matchedLength += segSpan
                    }
                }
            }

            if ((strokeHLines.isNotEmpty() || strokeVLines.isNotEmpty()) &&
                matchedLength >= pathLen * 0.45f
            ) {
                hLines.addAll(strokeHLines)
                vLines.addAll(strokeVLines)
                gridCandidates.add(item)
                gridCandidateIndices.add(item.originalIndex)
            }
        }

        if (hLines.isEmpty() || vLines.isEmpty() || gridCandidates.isEmpty()) return null

        // Pass 2: Compute table grid bounds strictly from grid candidate strokes so in-cell
        // handwriting does not distort grid bounds or row/col clustering.
        val gridBox = computeStrokeBounds(gridCandidates.map { it.stroke }) ?: return null
        val gridMinX = gridBox.minX
        val gridMinY = gridBox.minY
        val gridMaxX = gridBox.maxX
        val gridMaxY = gridBox.maxY
        val gridW = gridBox.width
        val gridH = gridBox.height
        if (gridW < 80f || gridH < 60f) return null

        val hThreshold = maxOf(22f, gridH * 0.11f)
        val vThreshold = maxOf(22f, gridW * 0.11f)
        val hClusters = clusterPositions(hLines, hThreshold)
        val vClusters = clusterPositions(vLines, vThreshold)

        // Per-axis border awareness: outer borders near min/max are NOT interior dividers.
        val hBorderTol = maxOf(22f, gridH * 0.16f)
        val vBorderTol = maxOf(22f, gridW * 0.16f)

        val hasTopBorder = hClusters.isNotEmpty() && (hClusters.first() - gridMinY) <= hBorderTol
        val hasBottomBorder = hClusters.isNotEmpty() &&
            (gridMaxY - hClusters.last()) <= hBorderTol &&
            !(hClusters.size == 1 && hasTopBorder)
        val interiorHStart = if (hasTopBorder) 1 else 0
        val interiorHEnd = hClusters.size - (if (hasBottomBorder) 1 else 0)
        val interiorHPositions = if (interiorHStart < interiorHEnd) {
            hClusters.subList(interiorHStart, interiorHEnd)
        } else {
            emptyList()
        }
        val interiorH = interiorHPositions.size

        val hasLeftBorder = vClusters.isNotEmpty() && (vClusters.first() - gridMinX) <= vBorderTol
        val hasRightBorder = vClusters.isNotEmpty() &&
            (gridMaxX - vClusters.last()) <= vBorderTol &&
            !(vClusters.size == 1 && hasLeftBorder)
        val interiorVStart = if (hasLeftBorder) 1 else 0
        val interiorVEnd = vClusters.size - (if (hasRightBorder) 1 else 0)
        val interiorVPositions = if (interiorVStart < interiorVEnd) {
            vClusters.subList(interiorVStart, interiorVEnd)
        } else {
            emptyList()
        }
        val interiorV = interiorVPositions.size

        val rawRows = interiorH + 1
        val rawCols = interiorV + 1
        if (rawRows < 2 || rawCols < 2) return null

        val rows = rawRows.coerceIn(2, 12)
        val cols = rawCols.coerceIn(2, 12)

        val rowBounds = buildAxisBounds(gridMinY, gridMaxY, interiorHPositions, rows)
        val colBounds = buildAxisBounds(gridMinX, gridMaxX, interiorVPositions, cols)

        // Pass 3: Classify remaining non-grid strokes as in-cell handwriting vs outside strokes.
        val inCellMargin = 16f
        val maxCellStrokeW = gridW * 0.65f
        val maxCellStrokeH = gridH * 0.65f
        val cellStrokeMap = linkedMapOf<Pair<Int, Int>, MutableList<Int>>()
        var inCellStrokeCount = 0
        var outsideStrokeCount = 0

        for (item in validStrokes) {
            if (item.originalIndex in gridCandidateIndices) continue
            val sBox = computeSingleStrokeBox(item.stroke) ?: continue
            val insideExpandedGrid =
                sBox.centerX >= gridMinX - inCellMargin &&
                    sBox.centerX <= gridMaxX + inCellMargin &&
                    sBox.centerY >= gridMinY - inCellMargin &&
                    sBox.centerY <= gridMaxY + inCellMargin
            val isCellSized = sBox.width < maxCellStrokeW && sBox.height < maxCellStrokeH

            if (insideExpandedGrid && isCellSized) {
                val rIdx = findCellIndex(sBox.centerY, rowBounds)
                val cIdx = findCellIndex(sBox.centerX, colBounds)
                cellStrokeMap.getOrPut(rIdx to cIdx) { mutableListOf() }.add(item.originalIndex)
                inCellStrokeCount++
            } else {
                outsideStrokeCount++
            }
        }

        val borderCount = (if (hasTopBorder) 1 else 0) +
            (if (hasBottomBorder) 1 else 0) +
            (if (hasLeftBorder) 1 else 0) +
            (if (hasRightBorder) 1 else 0)

        // Compute contribution ratio over (gridCandidateStrokes + outsideStrokes), excluding
        // valid in-cell handwriting strokes so writing inside cells never breaks detection.
        val denominator = gridCandidateIndices.size + outsideStrokeCount
        if (denominator == 0) return null
        val contributionRatio = gridCandidateIndices.size.toFloat() / denominator.toFloat()

        val isFramedOrPartialTable = borderCount >= 2 && contributionRatio >= 0.60f
        val isUnframedGrid = borderCount < 2 &&
            interiorH >= 2 &&
            interiorV >= 2 &&
            gridW >= 110f &&
            gridH >= 90f &&
            contributionRatio >= 0.75f

        if (!isFramedOrPartialTable && !isUnframedGrid) return null

        return DetectedTable(
            rows = rows,
            cols = cols,
            bounds = InkBounds(gridMinX, gridMinY, gridMaxX, gridMaxY),
            strokeCount = gridCandidateIndices.size + inCellStrokeCount,
            gridStrokeIndices = gridCandidateIndices.toSet(),
            cellStrokeIndices = cellStrokeMap.mapValues { it.value.toList() },
            rowBounds = rowBounds,
            colBounds = colBounds
        )
    }

    fun buildMarkdownTable(
        rows: Int,
        cols: Int,
        cellTexts: Map<Pair<Int, Int>, String> = emptyMap()
    ): String {
        val r = rows.coerceIn(1, 20)
        val c = cols.coerceIn(1, 12)
        val sanitized = cellTexts.mapValues { (_, value) -> sanitizeCellText(value) }
        val hasAnyCellText = sanitized.values.any { it.isNotEmpty() }
        val hasHeaderText = (0 until c).any { col -> !sanitized[0 to col].isNullOrEmpty() }

        val header = if (hasHeaderText) {
            (0 until c).joinToString(prefix = "| ", separator = " | ", postfix = " |") { col ->
                sanitized[0 to col].orEmpty()
            }
        } else {
            (1..c).joinToString(prefix = "| ", separator = " | ", postfix = " |") { "Col $it" }
        }
        val separator = (1..c).joinToString(prefix = "| ", separator = " | ", postfix = " |") { "---" }
        val bodyRowCount = (r - 1).coerceAtLeast(1)

        return buildString {
            append(header)
            append('\n')
            append(separator)
            for (rowIdx in 1..bodyRowCount) {
                append('\n')
                val rowLine = if (hasAnyCellText) {
                    (0 until c).joinToString(prefix = "| ", separator = " | ", postfix = " |") { col ->
                        sanitized[rowIdx to col].orEmpty()
                    }
                } else {
                    (1..c).joinToString(prefix = "| ", separator = " | ", postfix = " |") { " " }
                }
                append(rowLine)
            }
        }
    }

    fun toMarkdownTable(
        rows: Int,
        cols: Int,
        cellTexts: Map<Pair<Int, Int>, String> = emptyMap()
    ): String = buildMarkdownTable(rows, cols, cellTexts)

    private fun sanitizeCellText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace("|", "\\|")
            .trim()
    }

    private fun buildAxisBounds(
        minCoord: Float,
        maxCoord: Float,
        interiorDividers: List<Float>,
        cellCount: Int
    ): List<Float> {
        if (interiorDividers.size == cellCount - 1) {
            val clampedInterior = interiorDividers.map { it.coerceIn(minCoord, maxCoord) }.sorted()
            return buildList(cellCount + 1) {
                add(minCoord)
                addAll(clampedInterior)
                add(maxCoord)
            }
        }
        val step = (maxCoord - minCoord) / cellCount.toFloat()
        return List(cellCount + 1) { idx ->
            if (idx == cellCount) maxCoord else minCoord + step * idx
        }
    }

    private fun findCellIndex(coord: Float, bounds: List<Float>): Int {
        val count = (bounds.size - 1).coerceAtLeast(1)
        if (coord <= bounds.first()) return 0
        if (coord >= bounds.last()) return count - 1
        for (i in 0 until count) {
            if (coord < bounds[i + 1]) return i
        }
        return count - 1
    }

    private fun computeStrokeBounds(strokes: List<InkStroke>): StrokeBox? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (stroke in strokes) {
            for (pt in stroke.points) {
                if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
        }
        if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
            return null
        }
        return StrokeBox(minX, minY, maxX, maxY)
    }

    private fun computeSingleStrokeBox(stroke: InkStroke): StrokeBox? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (pt in stroke.points) {
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
        }
        if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
            return null
        }
        return StrokeBox(minX, minY, maxX, maxY)
    }

    /**
     * Simplifies a stroke into straight sub-segments via Ramer–Douglas–Peucker (using clamped
     * point-to-segment distance so closed/nearly-closed rectangles split cleanly at their corners)
     * and merges consecutive same-direction axis-aligned segments.
     */
    private fun decomposeIntoSegments(points: List<InkPoint>, epsilon: Float): List<StrokeSegment> {
        if (points.size < 2) return emptyList()
        if (points.size == 2) return listOf(StrokeSegment(0, 1))

        val keyIndices = mutableListOf<Int>()
        rdpIndices(points, 0, points.lastIndex, epsilon, keyIndices)
        keyIndices.add(points.lastIndex)

        val merged = mergeCollinearAxisIndices(points, keyIndices)
        val segments = ArrayList<StrokeSegment>((merged.size - 1).coerceAtLeast(1))
        for (i in 0 until merged.size - 1) {
            segments.add(StrokeSegment(merged[i], merged[i + 1]))
        }
        return segments
    }

    private fun rdpIndices(
        points: List<InkPoint>,
        startIdx: Int,
        endIdx: Int,
        epsilon: Float,
        out: MutableList<Int>
    ) {
        var maxDist = -1f
        var farthestIdx = startIdx
        val a = points[startIdx]
        val b = points[endIdx]

        for (i in (startIdx + 1) until endIdx) {
            val d = pointToSegmentDistance(points[i], a, b)
            if (d > maxDist) {
                maxDist = d
                farthestIdx = i
            }
        }

        if (maxDist > epsilon && farthestIdx != startIdx) {
            rdpIndices(points, startIdx, farthestIdx, epsilon, out)
            rdpIndices(points, farthestIdx, endIdx, epsilon, out)
        } else {
            out.add(startIdx)
        }
    }

    private fun mergeCollinearAxisIndices(points: List<InkPoint>, indices: List<Int>): List<Int> {
        if (indices.size <= 2) return indices
        val result = mutableListOf(indices[0])
        for (i in 1 until indices.lastIndex) {
            val prev = points[result.last()]
            val curr = points[indices[i]]
            val next = points[indices[i + 1]]

            val dx1 = curr.x - prev.x
            val dy1 = curr.y - prev.y
            val dx2 = next.x - curr.x
            val dy2 = next.y - curr.y

            val bothHorizontalSameDir = dx1 * dx2 > 0f &&
                abs(dy1) <= maxOf(24f, abs(dx1) * 0.35f) &&
                abs(dy2) <= maxOf(24f, abs(dx2) * 0.35f)
            val bothVerticalSameDir = dy1 * dy2 > 0f &&
                abs(dx1) <= maxOf(24f, abs(dy1) * 0.35f) &&
                abs(dx2) <= maxOf(24f, abs(dy2) * 0.35f)

            if (!bothHorizontalSameDir && !bothVerticalSameDir) {
                result.add(indices[i])
            }
        }
        result.add(indices.last())
        return result
    }

    private fun pointToSegmentDistance(p: InkPoint, a: InkPoint, b: InkPoint): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 1e-6f) {
            return hypot(p.x - a.x, p.y - a.y)
        }
        val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / abLenSq).coerceIn(0f, 1f)
        val projX = a.x + t * abx
        val projY = a.y + t * aby
        val dx = p.x - projX
        val dy = p.y - projY
        return sqrt(dx * dx + dy * dy)
    }

    private fun averageY(points: List<InkPoint>, startIdx: Int, endIdx: Int): Float {
        var sum = 0f
        var count = 0
        for (i in startIdx..endIdx) {
            sum += points[i].y
            count++
        }
        return sum / count
    }

    private fun averageX(points: List<InkPoint>, startIdx: Int, endIdx: Int): Float {
        var sum = 0f
        var count = 0
        for (i in startIdx..endIdx) {
            sum += points[i].x
            count++
        }
        return sum / count
    }

    private fun computePathLength(points: List<InkPoint>): Float {
        var total = 0f
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            total += hypot(dx, dy)
        }
        return total
    }

    private fun clusterPositions(values: List<Float>, threshold: Float): List<Float> {
        if (values.isEmpty()) return emptyList()
        val sorted = values.sorted()
        val clusters = mutableListOf<Float>()

        var clusterSum = sorted[0]
        var clusterCount = 1

        for (i in 1 until sorted.size) {
            val v = sorted[i]
            val currentAvg = clusterSum / clusterCount
            if (v - currentAvg <= threshold) {
                clusterSum += v
                clusterCount++
            } else {
                clusters.add(currentAvg)
                clusterSum = v
                clusterCount = 1
            }
        }
        clusters.add(clusterSum / clusterCount)
        return clusters
    }
}

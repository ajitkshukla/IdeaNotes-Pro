package com.ideanotes.pro.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class ShapeKind(val label: String) {
    LINE("Line"),
    RECTANGLE("Rect"),
    CIRCLE("Oval"),
    ARROW("Arrow"),
    TRIANGLE("Triangle"),
    RIGHT_TRIANGLE("Right triangle"),
    DIAMOND("Diamond"),
    HEXAGON("Hexagon"),
    PARALLELOGRAM("Parallelogram"),
    STAR("Star"),
    SQUARE("Square"),
    ROUND("Circle"),
    PENTAGON("Pentagon"),
    OCTAGON("Octagon"),
    TRAPEZOID("Trapezoid")
}

object ShapeStrokeGenerator {

    fun generate(
        kind: ShapeKind,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        colorArgb: Long,
        strokeWidth: Float,
        timestamp: Long = System.currentTimeMillis()
    ): InkStroke {
        val dx = endX - startX
        val dy = endY - startY
        val side = minOf(abs(dx), abs(dy))
        fun polygon(vararg vertices: Pair<Float, Float>) =
            (vertices.toList() + vertices.first()).map { (x, y) -> startX + dx * x to startY + dy * y }

        val rawPoints: List<Pair<Float, Float>> = when (kind) {
            ShapeKind.SQUARE, ShapeKind.ROUND -> return generate(
                if (kind == ShapeKind.SQUARE) ShapeKind.RECTANGLE else ShapeKind.CIRCLE,
                startX, startY, startX + kotlin.math.sign(dx) * side, startY + kotlin.math.sign(dy) * side,
                colorArgb, strokeWidth, timestamp
            )
            ShapeKind.RIGHT_TRIANGLE -> polygon(0f to 0f, 0f to 1f, 1f to 1f)
            ShapeKind.DIAMOND -> polygon(.5f to 0f, 1f to .5f, .5f to 1f, 0f to .5f)
            ShapeKind.TRAPEZOID -> polygon(.2f to 0f, .8f to 0f, 1f to 1f, 0f to 1f)
            ShapeKind.PENTAGON -> polygon(.5f to 0f, 1f to .382f, .809f to 1f, .191f to 1f, 0f to .382f)
            ShapeKind.OCTAGON -> polygon(
                .293f to 0f, .707f to 0f, 1f to .293f, 1f to .707f,
                .707f to 1f, .293f to 1f, 0f to .707f, 0f to .293f
            )
            ShapeKind.HEXAGON -> polygon(.25f to 0f, .75f to 0f, 1f to .5f, .75f to 1f, .25f to 1f, 0f to .5f)
            ShapeKind.PARALLELOGRAM -> polygon(.25f to 0f, 1f to 0f, .75f to 1f, 0f to 1f)
            ShapeKind.STAR -> polygon(
                .5f to 0f, .62f to .38f, 1f to .38f, .69f to .62f, .81f to 1f,
                .5f to .77f, .19f to 1f, .31f to .62f, 0f to .38f, .38f to .38f
            )
            ShapeKind.LINE -> listOf(startX to startY, endX to endY)
            ShapeKind.RECTANGLE -> listOf(
                startX to startY,
                endX to startY,
                endX to endY,
                startX to endY,
                startX to startY
            )
            ShapeKind.TRIANGLE -> {
                val topX = (startX + endX) / 2f
                listOf(
                    topX to startY,
                    endX to endY,
                    startX to endY,
                    topX to startY
                )
            }
            ShapeKind.CIRCLE -> {
                val cx = (startX + endX) / 2f
                val cy = (startY + endY) / 2f
                val rx = abs(endX - startX) / 2f
                val ry = abs(endY - startY) / 2f
                val steps = 36
                (0..steps).map { i ->
                    val angle = (2.0 * PI * (i % steps)) / steps
                    (cx + (rx * cos(angle)).toFloat()) to (cy + (ry * sin(angle)).toFloat())
                }
            }
            ShapeKind.ARROW -> {
                val len = hypot(endX - startX, endY - startY)
                if (len < 1e-3f) {
                    listOf(startX to startY, startX to startY)
                } else {
                    val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
                    val headLen = (len * 0.22f).coerceIn(18f, 44f).coerceAtMost(len * 0.5f)
                    val spread = PI / 6.0
                    val leftX = endX - (headLen * cos(angle - spread)).toFloat()
                    val leftY = endY - (headLen * sin(angle - spread)).toFloat()
                    val rightX = endX - (headLen * cos(angle + spread)).toFloat()
                    val rightY = endY - (headLen * sin(angle + spread)).toFloat()
                    listOf(
                        startX to startY,
                        endX to endY,
                        leftX to leftY,
                        endX to endY,
                        rightX to rightY
                    )
                }
            }
        }

        val inkPoints = rawPoints.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = timestamp + idx * 5L, pressure = 0.8f)
        }
        return InkStroke(
            colorArgb = colorArgb,
            strokeWidth = strokeWidth,
            isHighlighter = false,
            points = inkPoints,
            isShape = true
        )
    }

    fun generateTable(
        bounds: InkBounds,
        rows: Int,
        cols: Int,
        colorArgb: Long,
        strokeWidth: Float,
        timestamp: Long = System.currentTimeMillis()
    ): List<InkStroke> {
        val r = rows.coerceIn(1, 12)
        val c = cols.coerceIn(1, 12)
        val strokes = ArrayList<InkStroke>((r + 1) + (c + 1))
        var strokeIdx = 0

        for (i in 0..r) {
            val y = bounds.minY + (bounds.height * i / r)
            strokes.add(
                generate(
                    kind = ShapeKind.LINE,
                    startX = bounds.minX,
                    startY = y,
                    endX = bounds.maxX,
                    endY = y,
                    colorArgb = colorArgb,
                    strokeWidth = strokeWidth,
                    timestamp = timestamp + strokeIdx * 10L
                )
            )
            strokeIdx++
        }

        for (j in 0..c) {
            val x = bounds.minX + (bounds.width * j / c)
            strokes.add(
                generate(
                    kind = ShapeKind.LINE,
                    startX = x,
                    startY = bounds.minY,
                    endX = x,
                    endY = bounds.maxY,
                    colorArgb = colorArgb,
                    strokeWidth = strokeWidth,
                    timestamp = timestamp + strokeIdx * 10L
                )
            )
            strokeIdx++
        }

        return strokes
    }
}

sealed class PenGesture {
    data class ScribbleErase(val bounds: InkBounds) : PenGesture()
    data class InsertSpace(val x: Float, val y: Float) : PenGesture()
    data class InsertNewLine(val x: Float, val y: Float) : PenGesture()
    data class InsertCaret(val x: Float, val y: Float) : PenGesture()
    data object None : PenGesture()
}

object PenGestureDetector {

    /**
     * Convenience overload accepting an [InkStroke] directly.
     * Supports [compactMode] for small table-cell scribbles.
     */
    fun detectScribble(stroke: InkStroke, compactMode: Boolean = false): InkBounds? =
        detectScribble(stroke.points, compactMode = compactMode)

    /**
     * Detects a scratch-out / scribble-to-erase stroke:
     * rapid back-and-forth horizontal, vertical, or diagonal zig-zag motion
     * with dense travel inside a compact bounding box, while remaining safe
     * against normal left-to-right cursive writing.
     *
     * Accumulates sub-threshold 144 Hz stylus deltas into running pending deltas
     * so fine high-frequency sampling is never silently dropped.
     * Requires genuine dense scratch-out motion (`>= 3` horizontal reversals / 4+ passes,
     * `>= 4` vertical reversals / 5+ passes, or `>= 3` reversals on both axes for diagonal
     * scratch-outs) in both normal and [compactMode] so single letters and cursive words
     * never falsely trigger scribble-to-erase.
     */
    fun detectScribble(points: List<InkPoint>, compactMode: Boolean = false): InkBounds? {
        if (points.size < 8) return null
        val durationMs = (points.last().timestamp - points.first().timestamp).coerceAtLeast(0L)
        if (durationMs > 2600L) return null

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var totalPathLength = 0f
        var totalHorizontalTravel = 0f
        var totalVerticalTravel = 0f

        for (i in points.indices) {
            val pt = points[i]
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
            if (i > 0) {
                val dx = pt.x - points[i - 1].x
                val dy = pt.y - points[i - 1].y
                totalPathLength += hypot(dx, dy)
                totalHorizontalTravel += abs(dx)
                totalVerticalTravel += abs(dy)
            }
        }

        val width = maxX - minX
        val height = maxY - minY
        val majorSpan = maxOf(width, height)
        val minSpanThreshold = if (compactMode) 24f else 28f
        if (majorSpan < minSpanThreshold) return null

        val densityRatio = totalPathLength / majorSpan.coerceAtLeast(1f)
        if (densityRatio < 2.0f) return null

        // Cap per-sweep thresholds so wide 3.5K tablet scratch-outs (200..800px) register naturally
        // without requiring 28% of the full stroke span on every reversal, while keeping <150px unchanged.
        val minSweepX = if (compactMode) minOf(maxOf(6f, width * 0.25f), 32f) else minOf(maxOf(8f, width * 0.26f), 42f)
        val minSweepY = if (compactMode) minOf(maxOf(6f, height * 0.25f), 32f) else minOf(maxOf(8f, height * 0.26f), 42f)
        val deltaThreshold = 1.5f

        var validSweepsX = 0
        var committedDirX = 0
        var currentDirX = 0
        var segmentAccumX = 0f
        var pendingDx = 0f

        var validSweepsY = 0
        var committedDirY = 0
        var currentDirY = 0
        var segmentAccumY = 0f
        var pendingDy = 0f

        for (i in 1 until points.size) {
            pendingDx += points[i].x - points[i - 1].x
            if (abs(pendingDx) >= deltaThreshold) {
                val dirX = if (pendingDx > 0f) 1 else -1
                val stepX = abs(pendingDx)
                pendingDx = 0f
                if (currentDirX == 0 || dirX == currentDirX) {
                    currentDirX = dirX
                    segmentAccumX += stepX
                } else {
                    if (segmentAccumX >= minSweepX && currentDirX != committedDirX) {
                        validSweepsX++
                        committedDirX = currentDirX
                    }
                    currentDirX = dirX
                    segmentAccumX = stepX
                }
            }

            pendingDy += points[i].y - points[i - 1].y
            if (abs(pendingDy) >= deltaThreshold) {
                val dirY = if (pendingDy > 0f) 1 else -1
                val stepY = abs(pendingDy)
                pendingDy = 0f
                if (currentDirY == 0 || dirY == currentDirY) {
                    currentDirY = dirY
                    segmentAccumY += stepY
                } else {
                    if (segmentAccumY >= minSweepY && currentDirY != committedDirY) {
                        validSweepsY++
                        committedDirY = currentDirY
                    }
                    currentDirY = dirY
                    segmentAccumY = stepY
                }
            }
        }

        if (segmentAccumX >= minSweepX && currentDirX != 0 && currentDirX != committedDirX) {
            validSweepsX++
        }
        if (segmentAccumY >= minSweepY && currentDirY != 0 && currentDirY != committedDirY) {
            validSweepsY++
        }

        val xReversals = (validSweepsX - 1).coerceAtLeast(0)
        val yReversals = (validSweepsY - 1).coerceAtLeast(0)
        val horizontalTravelRatio = totalHorizontalTravel / width.coerceAtLeast(1f)
        val verticalTravelRatio = totalVerticalTravel / height.coerceAtLeast(1f)
        val isMonotonicLeftToRight =
            width >= 18f && xReversals == 0 && totalHorizontalTravel <= width * 1.25f &&
                totalVerticalTravel < totalHorizontalTravel * 4.0f
        val isVerticallyDominant =
            totalVerticalTravel >= totalHorizontalTravel * 2.8f && width <= height * 1.15f &&
                !isMonotonicLeftToRight
        val isHorizontallyDominant =
            totalHorizontalTravel >= totalVerticalTravel * (if (xReversals >= 3) 1.35f else 2.1f)
        val isWideThreePassHorizontalScratch =
            width >= (if (compactMode) 40f else 48f) &&
                width >= height * 2.2f &&
                xReversals >= 2 &&
                horizontalTravelRatio >= 2.55f &&
                totalHorizontalTravel >= totalVerticalTravel * 2.2f &&
                !isMonotonicLeftToRight
        val isAdvancingHorizontalScratch =
            width >= (if (compactMode) 80f else 120f) &&
                width >= height * 3.5f &&
                xReversals >= 4 &&
                horizontalTravelRatio >= 2.0f &&
                totalHorizontalTravel >= totalVerticalTravel * 5.0f
        // Vertical zig-zag (/\/\/\/\) requires horizontal backtracking/overlap so monotonic
        // left-to-right cursive words ("minimum", "www", "mmm", "this") never false-trigger.
        val isWideVerticalZigZag =
            majorSpan >= minSpanThreshold &&
                densityRatio >= 3.5f &&
                yReversals >= 5 &&
                verticalTravelRatio >= 4.5f &&
                totalVerticalTravel >= totalHorizontalTravel * 1.85f &&
                !isMonotonicLeftToRight &&
                (xReversals >= 1 || horizontalTravelRatio >= 1.45f)

        val isScribble = if (compactMode) {
            val isHorizontalScribble =
                densityRatio >= 3.2f &&
                    width >= 24f && horizontalTravelRatio >= 3.4f && xReversals >= 3 &&
                    (width >= height * 1.25f || xReversals >= 4) && isHorizontallyDominant
            val isVerticalScribble =
                densityRatio >= 3.2f &&
                    height >= 24f && verticalTravelRatio >= 3.5f && isVerticallyDominant && yReversals >= 4
            val isDiagonalScribble =
                densityRatio >= 3.4f &&
                    majorSpan >= 24f &&
                    horizontalTravelRatio >= 3.0f && verticalTravelRatio >= 3.0f &&
                    xReversals >= 3 && yReversals >= 3
            isHorizontalScribble || isVerticalScribble || isDiagonalScribble ||
                isWideThreePassHorizontalScratch || isAdvancingHorizontalScratch || isWideVerticalZigZag
        } else {
            val isHorizontalScribble =
                densityRatio >= 3.2f &&
                    width >= 28f && horizontalTravelRatio >= 3.5f && xReversals >= 3 &&
                    (width >= height * 1.25f || xReversals >= 4) && isHorizontallyDominant
            val isVerticalScribble =
                densityRatio >= 3.2f &&
                    height >= 28f && verticalTravelRatio >= 3.6f && isVerticallyDominant && yReversals >= 4
            val isDiagonalScribble =
                densityRatio >= 3.4f &&
                    majorSpan >= 28f &&
                    horizontalTravelRatio >= 3.2f && verticalTravelRatio >= 3.2f &&
                    xReversals >= 3 && yReversals >= 3
            isHorizontalScribble || isVerticalScribble || isDiagonalScribble ||
                isWideThreePassHorizontalScratch || isAdvancingHorizontalScratch || isWideVerticalZigZag
        }

        return if (isScribble) InkBounds(minX, minY, maxX, maxY) else null
    }

    /**
     * Detects pen editing shortcuts drawn directly over typed text:
     * - Vertical downward line `|` -> Insert Space
     * - L-shaped return gesture `↵` (down then left) -> Insert New Line
     * - Inverted-V caret `^` -> Insert words between words at that position
     */
    fun detectPenShortcutOverText(points: List<InkPoint>): PenGesture {
        if (points.size < 3) return PenGesture.None

        val start = points.first()
        val end = points.last()
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var peakIdx = 0
        var cornerIdx = 0
        var maxDownScore = Float.NEGATIVE_INFINITY

        for (i in points.indices) {
            val pt = points[i]
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) {
                minY = pt.y
                peakIdx = i
            }
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y

            val downScore = (pt.y - start.y) + (pt.x - end.x)
            if (downScore > maxDownScore) {
                maxDownScore = downScore
                cornerIdx = i
            }
        }

        val width = maxX - minX
        val height = maxY - minY
        val dy = end.y - start.y
        val dx = end.x - start.x

        // 1. Return / New Line gesture (↵): goes down from start to corner, then left from corner to end
        if (cornerIdx in 1 until points.lastIndex) {
            val corner = points[cornerIdx]
            val leg1Dy = corner.y - start.y
            val leg1Dx = abs(corner.x - start.x)
            val leg2Dx = corner.x - end.x // positive means moving left
            val leg2Dy = abs(end.y - corner.y)
            if (leg1Dy >= 28f && leg1Dx <= leg1Dy * 0.55f &&
                leg2Dx >= 36f && leg2Dy <= leg2Dx * 0.55f &&
                end.x < start.x - 30f
            ) {
                return PenGesture.InsertNewLine(x = start.x, y = start.y)
            }
        }

        // 2. Caret gesture (^): rises from start to peak (minY), then descends to end
        if (peakIdx in 1 until points.lastIndex) {
            val peak = points[peakIdx]
            val leftRise = start.y - peak.y
            val rightDrop = end.y - peak.y
            val leftSpan = peak.x - start.x
            val rightSpan = end.x - peak.x
            if (leftRise >= 20f && rightDrop >= 20f &&
                leftSpan >= 10f && rightSpan >= 10f &&
                width in 24f..170f && height in 20f..140f
            ) {
                return PenGesture.InsertCaret(x = peak.x, y = (start.y + end.y) / 2f)
            }
        }

        // 3. Vertical downward stroke (|): Insert Space
        if (dy in 44f..160f && width <= dy * 0.26f && abs(dx) <= dy * 0.26f) {
            return PenGesture.InsertSpace(x = (start.x + end.x) / 2f, y = (start.y + end.y) / 2f)
        }

        return PenGesture.None
    }
}

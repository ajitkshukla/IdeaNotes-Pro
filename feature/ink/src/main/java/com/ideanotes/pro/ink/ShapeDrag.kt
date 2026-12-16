package com.ideanotes.pro.ink

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Capture the tool at pen-down. Preview and commit use the same document coordinates. */
class ShapeDrag(
    val noteId: Long?,
    private val kind: ShapeKind,
    private val x: Float,
    private val y: Float,
    private val colorArgb: Long,
    private val width: Float,
    private val snap: Boolean,
    private val ruler: Boolean = false,
    private val protractor: Boolean = false,
    private val snapLength: Boolean = false,
    private val density: Float = 1f
) {
    data class Result(
        val stroke: InkStroke,
        val angleDegrees: Int?,
        val lengthDp: Float? = null,
        val showProtractor: Boolean = false
    )

    fun resolve(currentNoteId: Long?, endX: Float, endY: Float, time: Long): Result? {
        if (noteId != currentNoteId) return null
        val dx = endX - x
        val dy = endY - y
        val length = hypot(dx, dy)
        if (!length.isFinite() || length < 12f) return null

        if (kind != ShapeKind.LINE && kind != ShapeKind.ARROW &&
            (dx == 0f || dy == 0f)
        ) return null
        if ((kind == ShapeKind.SQUARE || kind == ShapeKind.ROUND) &&
            minOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) < 12f
        ) return null

        var toX = endX
        var toY = endY
        var angle: Int? = null
        if (supportsSnap(kind) && (snap || ruler || protractor)) {
            if (!density.isFinite() || density <= 0f) return null
            // Positive angles run counterclockwise, while page Y increases downward.
            val degrees = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble()))
            val step = if (snap) 15 else 1
            angle = (((degrees / step).roundToInt() * step) + 360) % 360
            if (snap || (ruler && snapLength)) {
                val measured = if (ruler && snapLength) {
                    val grid = 10f * density
                    ((length / grid).roundToInt().coerceAtLeast(kotlin.math.ceil(12f / grid).toInt())) * grid
                } else length
                val radians = Math.toRadians(if (snap) angle.toDouble() else degrees)
                toX = if (snap && (angle == 90 || angle == 270)) x else x + (measured * cos(radians)).toFloat()
                toY = if (snap && (angle == 0 || angle == 180)) y else y - (measured * sin(radians)).toFloat()
                if (!toX.isFinite() || !toY.isFinite()) return null
            }
        }
        val stroke = ShapeStrokeGenerator.generate(kind, x, y, toX, toY, colorArgb, width, time)
        val measuredDp = if (ruler && angle != null) hypot(toX - x, toY - y) / density else null
        return Result(stroke, angle, measuredDp, protractor && angle != null)
    }

    companion object {
        fun supportsSnap(kind: ShapeKind) = kind == ShapeKind.LINE || kind == ShapeKind.ARROW
    }
}

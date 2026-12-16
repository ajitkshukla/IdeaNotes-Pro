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
    private val snap: Boolean
) {
    data class Result(val stroke: InkStroke, val angleDegrees: Int?)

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
        if (snap && supportsSnap(kind)) {
            // Positive angles run counterclockwise, while page Y increases downward.
            val degrees = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble()))
            val step = (degrees / 15.0).roundToInt()
            angle = (step * 15 + 360) % 360
            val radians = Math.toRadians(angle.toDouble())
            toX = if (angle == 90 || angle == 270) x else x + (length * cos(radians)).toFloat()
            toY = if (angle == 0 || angle == 180) y else y - (length * sin(radians)).toFloat()
            if (!toX.isFinite() || !toY.isFinite()) return null
        }
        val stroke = ShapeStrokeGenerator.generate(kind, x, y, toX, toY, colorArgb, width, time)
        return Result(stroke, angle)
    }

    companion object {
        fun supportsSnap(kind: ShapeKind) = kind == ShapeKind.LINE || kind == ShapeKind.ARROW
    }
}

package com.ideanotes.pro.ink

import kotlin.math.hypot

/** Only large stylus marks qualify in Pen. Small letters, dots and operators remain handwriting. */
object PenShape {
    fun recognize(stroke: InkStroke, density: Float, zoom: Float = 1f): InkStroke {
        if (!zoom.isFinite() || zoom <= 0f) return stroke
        val pixelsPerDp = density / zoom
        if (stroke.isDrawing || stroke.isShape || stroke.isHighlighter ||
            !pixelsPerDp.isFinite() || pixelsPerDp <= 0f
        ) return stroke
        val bounds = stroke.boundingBox() ?: return stroke
        if (maxOf(bounds.width, bounds.height) < 48f * pixelsPerDp) return stroke
        val fit = FreehandShape.tidy(stroke.copy(isDrawing = true), zoom)
        if (!fit.isShape) return stroke
        if (fit.points.size == 2) {
            if (hypot(bounds.width, bounds.height) < 72f * pixelsPerDp) return stroke
        } else if (minOf(bounds.width, bounds.height) < 36f * pixelsPerDp) return stroke
        return fit
    }
}

/** Bind a destructive action to the exact ink snapshot that was touched. */
class ShapeTarget private constructor(val index: Int, val ink: List<InkStroke>) {
    companion object {
        fun from(group: Set<Int>, strokes: List<InkStroke>): ShapeTarget? {
            val index = group.singleOrNull() ?: return null
            if (strokes.getOrNull(index)?.isShape != true) return null
            return ShapeTarget(index, strokes.toList())
        }
    }

    fun matches(current: List<InkStroke>) =
        current.size == ink.size && current.indices.all { current[it] === ink[it] }
}

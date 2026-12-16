package com.ideanotes.pro.ink

/** A proposal never changes ink. Resolve the references against the live editor before use. */
class PenInkGesture private constructor(
    val original: InkStroke,
    val ink: List<InkStroke>,
    val indices: Set<Int>,
    val erase: Boolean
) {
    fun stillMatches(current: List<InkStroke>): Boolean =
        current.size == ink.size && current.indices.all { current[it] === ink[it] }

    companion object {
        fun propose(stroke: InkStroke, ink: List<InkStroke>): PenInkGesture? {
            if (ink.isEmpty() || stroke.isDrawing || stroke.isHighlighter || stroke.isShape ||
                stroke.points.size !in 9..8192 || stroke.points.any { !it.x.isFinite() || !it.y.isFinite() }
            ) return null
            val scratch = PenGestureDetector.detectScribble(stroke)
            val indices = if (scratch != null) {
                ink.indices.filterTo(linkedSetOf()) { index ->
                    ink[index].points.any { scratch.intersectsPoint(it.x, it.y, padding = 4f) }
                }
            } else {
                val fitted = FreehandShape.tidy(stroke.copy(isDrawing = true))
                if (!fitted.isShape) return null
                val b = stroke.boundingBox() ?: return null
                val oval = ShapeStrokeGenerator.generate(
                    ShapeKind.CIRCLE, b.minX, b.minY, b.maxX, b.maxY,
                    stroke.colorArgb, stroke.strokeWidth, stroke.points.first().timestamp
                )
                if (fitted != oval) return null
                // Use the bounded fitted polygon instead of potentially thousands of samples.
                LassoSelectionHelper.findStrokesInLasso(ink, oval.points)
            }
            if (indices.isEmpty()) return null
            return PenInkGesture(stroke, ink.toList(), indices, scratch != null)
        }
    }
}

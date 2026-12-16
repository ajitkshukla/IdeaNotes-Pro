package com.ideanotes.pro.ui

import com.ideanotes.pro.ink.InkStroke
import kotlin.math.abs

/** A single handwritten fraction. Never guess which additional marks to discard. */
internal object FractionLayout {
    private data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

    fun split(strokes: List<InkStroke>): Pair<List<InkStroke>, List<InkStroke>>? {
        if (strokes.size !in 3..128) return null
        val boxes = strokes.map { stroke ->
            val points = stroke.points
            if (points.isEmpty() || points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
            Bounds(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
        }
        var match: Pair<List<InkStroke>, List<InkStroke>>? = null
        for (i in boxes.indices) {
            val bar = boxes[i]
            val width = bar.right - bar.left
            val line = strokes[i].points
            if (!width.isFinite() || width < 6f || bar.bottom - bar.top > width * .10f ||
                abs(line.last().x - line.first().x) < width * .85f) continue
            val above = mutableListOf<InkStroke>()
            val below = mutableListOf<InkStroke>()
            val aligned = boxes.indices.all { j ->
                if (i == j) return@all true
                val box = boxes[j]
                if (box.left < bar.left - width * .20f || box.right > bar.right + width * .20f) return@all false
                when {
                    box.bottom < bar.top && bar.top - box.bottom <= width -> above.add(strokes[j])
                    box.top > bar.bottom && box.top - bar.bottom <= width -> below.add(strokes[j])
                    else -> false
                }
            }
            if (aligned && above.isNotEmpty() && below.isNotEmpty()) {
                if (match != null) return null
                match = above to below
            }
        }
        return match
    }
}

package com.ideanotes.pro.ui

import com.ideanotes.pro.ink.InkStroke
import kotlin.math.ceil

/** Rasterize immutable batches. The last few strokes use the same path as the live pen. */
internal object InkFramePolicy {
    private const val BATCH = 16

    fun rasterPrefix(strokes: List<InkStroke>): List<InkStroke> {
        val count = strokes.size / BATCH * BATCH
        return if (count == 0) emptyList() else strokes.take(count)
    }

    // The bottom margin grows in blocks so a lower descender does not resize the entire
    // document and invalidate its display list on every pen lift.
    fun pageHeightDp(required: Float): Float =
        ceil(required.coerceIn(960f, 24000f) / 96f) * 96f
}

/** Keep a released stroke visible until Compose observes the next committed snapshot. */
internal class InkHandoff(
    private val before: List<InkStroke>,
    private val stroke: InkStroke
) {
    fun previewFor(current: List<InkStroke>): InkStroke? = if (before === current) stroke else null
}

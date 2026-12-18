package com.ideanotes.pro.ui

import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.MemoCue

/** MotionEvent eventTime and SystemClock.uptimeMillis share the same time base.
 * Persist only the relative offset, never the uptime or an absolute audio path.
 */
internal class MemoCapture(
    private val noteId: Long,
    private val fileName: String,
    private val startedAt: Long
) {
    fun link(owner: Long?, stroke: InkStroke, now: Long): InkStroke {
        val first = stroke.points.firstOrNull()?.timestamp ?: return stroke
        if (owner != noteId || stroke.memoCue != null || startedAt < 0 || first !in startedAt..now) return stroke
        val offset = first - startedAt
        if (offset > Int.MAX_VALUE) return stroke
        val cue = MemoCue(fileName, offset.toInt())
        if (!cue.isValid) return stroke
        // Keep linked handwriting out of automatic OCR so replay survives conversion.
        return stroke.copy(
            memoCue = cue,
            isDrawing = stroke.isDrawing || (!stroke.isHighlighter && !stroke.isShape)
        )
    }
}

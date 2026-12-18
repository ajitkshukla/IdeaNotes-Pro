package com.ideanotes.pro

import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.MemoCue
import com.ideanotes.pro.ui.MemoCapture
import org.junit.Assert.*
import org.junit.Test

class MemoCaptureTest {
    private val capture = MemoCapture(8L, "voice_123.m4a", 2_000L)
    private fun stroke(start: Long) = InkStroke(123L, 3f, points = listOf(
        InkPoint(12f, 6f, start), InkPoint(15f, 10f, start + 500)
    ))

    @Test fun linksFirstPointWithoutModifyingTheDrawingOrOverwritingAnExistingCue() {
        val original = stroke(2_400L)
        val linked = capture.link(8L, original, 4_000L)
        assertEquals(MemoCue("voice_123.m4a", 400), linked.memoCue)
        assertSame(original.points, linked.points)
        assertNull(original.memoCue)
        assertTrue(linked.isDrawing)
        assertFalse(original.isDrawing)
        assertSame(linked, MemoCapture(8L, "voice_321.m4a", 2_100L).link(8L, linked, 4_100L))
        assertEquals(0, capture.link(8L, stroke(2_000L), 3_000L).memoCue?.offsetMs)
    }

    @Test fun keepsHighlighterAndShapeStylesAndRejectsPathKeys() {
        val mark = stroke(2_400L)
        for (styled in listOf(mark.copy(isHighlighter = true), mark.copy(isShape = true))) {
            val linked = capture.link(8L, styled, 3_000L)
            assertEquals(styled, linked.copy(memoCue = null))
            assertNotNull(linked.memoCue)
        }
        assertSame(mark, MemoCapture(8L, "../voice_123.m4a", 2_000L).link(8L, mark, 3_000L))
    }

    @Test fun rejectsStaleOwnerAndNonRecordingTimestamps() {
        val mark = stroke(2_500L)
        assertSame(mark, capture.link(null, mark, 3_000L))
        assertSame(mark, capture.link(9L, mark, 3_000L))
        for (invalid in listOf(stroke(1_999L), stroke(1_720_000_000_000L), mark.copy(points = emptyList()))) {
            assertSame(invalid, capture.link(8L, invalid, 4_000L))
        }
        val tooLong = stroke(Int.MAX_VALUE + 2_001L)
        assertSame(tooLong, capture.link(8L, tooLong, Long.MAX_VALUE))
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.MemoCue
import com.ideanotes.pro.ui.memoInkLayout
import com.ideanotes.pro.ui.nearestMemoCue
import org.junit.Assert.*
import org.junit.Test

class MemoInkLayoutTest {
    private fun line(time: Int, vararg points: InkPoint) =
        InkStroke(0L, 3f, points = points.toList(), memoCue = MemoCue("voice_123.m4a", time))
    private val sparse = line(700, InkPoint(-30f, -20f, 50000L), InkPoint(70f, 80f, 50300L))

    @Test fun fitAndSeekToSegmentAfterResize() {
        for ((w, h) in listOf(420 to 180, 200 to 840)) {
            val traces = memoInkLayout(listOf(sparse), w, h, 1f)
            val trace = traces.single()
            assertEquals(trace.x.last() - trace.x.first(), trace.y.last() - trace.y.first(), .01f)
            assertTrue(trace.x.all { it in 14f..(w - 14f) })
            assertTrue(trace.y.all { it in 14f..(h - 14f) })
            assertEquals(700, nearestMemoCue(traces, w / 2f, h / 2f, 16f))
            assertNull(nearestMemoCue(traces, trace.x.first(), trace.y.last(), 16f))
        }
    }

    @Test fun strokeClockUsesRelativeEventTimesAndRewinds() {
        val trace = memoInkLayout(listOf(sparse), 200, 100, 1f).single()
        assertEquals(0, trace.visibleCount(699))
        assertEquals(1, trace.visibleCount(700))
        assertEquals(1, trace.visibleCount(999))
        assertEquals(2, trace.visibleCount(1000))
        assertEquals(0, trace.visibleCount(0))
        val outOfOrder = sparse.copy(points = sparse.points.reversed())
        assertEquals(2, memoInkLayout(listOf(outOfOrder), 100, 120, 1f).single().visibleCount(700))
    }

    @Test fun isolatedDotsAndLegacyOrMalformedInk() {
        val dot = line(100, InkPoint(3f, 9f, 99L))
        val traces = memoInkLayout(listOf(dot, dot.copy(memoCue = null),
            line(0, InkPoint(Float.NaN, 0f, 1L)), line(30)), 300, 180, 2f)
        assertEquals(1, traces.size)
        assertEquals(100, nearestMemoCue(traces, 150f, 90f, 20f))
        assertNull(nearestMemoCue(traces, Float.POSITIVE_INFINITY, 90f, 20f))
        assertTrue(memoInkLayout(listOf(dot), 0, 120, 2f).isEmpty())
    }

    @Test fun nearestTargetWinsAndTiesSeekTopmostStroke() {
        val a = line(40, InkPoint(10f, 0f, 1L))
        val b = line(90, InkPoint(12f, 0f, 3L))
        val traces = memoInkLayout(listOf(b, sparse, a), 128, 128, 1f)
        assertEquals(listOf(40, 90, 700), traces.map { it.startMs })
        assertEquals(90, nearestMemoCue(traces, 56f, 34f, 10f))
        assertEquals(40, nearestMemoCue(traces, 54f, 34f, 10f))
        assertEquals(90, nearestMemoCue(traces, 55f, 34f, 10f))
    }
}

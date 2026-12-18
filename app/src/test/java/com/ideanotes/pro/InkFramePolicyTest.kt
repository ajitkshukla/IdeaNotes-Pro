package com.ideanotes.pro

import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.InkFramePolicy
import com.ideanotes.pro.ui.InkHandoff
import org.junit.Assert.*
import org.junit.Test

class InkFramePolicyTest {
    private fun mark(i: Int) = InkStroke(1L, 2f, points = listOf(InkPoint(i.toFloat(), 3f, i.toLong())))

    @Test fun unchangedPrefixSurvivesAppendsAndUndoWithoutMissingOrDoublingInk() {
        val ink = List(48, ::mark)
        val first = InkFramePolicy.rasterPrefix(ink.take(16))
        assertEquals(16, first.size)
        for (count in 0..48) {
            val current = ink.take(count)
            val prefix = InkFramePolicy.rasterPrefix(current)
            if (count in 16..31) assertEquals(first, prefix)
            assertEquals(current, prefix + current.drop(prefix.size))
            assertTrue(count - prefix.size in 0..15)
        }
        val edited = ink.toMutableList().also { it[0] = mark(99) }
        assertNotEquals(first, InkFramePolicy.rasterPrefix(edited.take(16)))
    }

    @Test fun penUpBridgesOnlyTheExactSnapshotBeforeCommit() {
        val old = listOf(mark(1))
        val next = mark(2)
        val handoff = InkHandoff(old, next)
        assertSame(next, handoff.previewFor(old))
        assertNull(handoff.previewFor(old + next))
        assertNull(handoff.previewFor(old.toList()))
        assertNull(handoff.previewFor(emptyList()))
    }

    @Test fun bottomMarginStaysSteadyAcrossSmallHeightChanges() {
        assertEquals(960f, InkFramePolicy.pageHeightDp(10f), 0f)
        assertEquals(1056f, InkFramePolicy.pageHeightDp(961f), 0f)
        assertEquals(1056f, InkFramePolicy.pageHeightDp(1055f), 0f)
        assertEquals(24000f, InkFramePolicy.pageHeightDp(25000f), 0f)
    }
}

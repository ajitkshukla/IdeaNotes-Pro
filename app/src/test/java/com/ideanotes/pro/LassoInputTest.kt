package com.ideanotes.pro

import com.ideanotes.pro.ui.LassoInput
import org.junit.Assert.*
import org.junit.Test

class LassoInputTest {
    @Test fun stationaryAndShakyTapsDoNotDragOrSelect() {
        assertFalse(LassoInput.exceedsTap(0f, 0f, 1f, 1f))
        assertFalse(LassoInput.exceedsTap(-3f, 2f, 1f, 1f))
        assertFalse(LassoInput.exceedsTap(5f, 5f, 1f, 2f))
    }
    @Test fun intentionalMotionUsesPhysicalScreenDistance() {
        for (zoom in listOf(.5f, 1f, 2f, 4f)) {
            assertFalse(LassoInput.exceedsTap(7f / zoom, 0f, zoom, 2f))
            assertTrue(LassoInput.exceedsTap(0f, -8f / zoom, zoom, 2f))
            assertTrue(LassoInput.exceedsTap(-6f / zoom, 6f / zoom, zoom, 2f))
        }
    }
    @Test fun malformedMotionNeverMovesContent() {
        assertFalse(LassoInput.exceedsTap(Float.NaN, 7f, 1f, 1f))
        assertFalse(LassoInput.exceedsTap(10f, 0f, 0f, 1f))
    }
}

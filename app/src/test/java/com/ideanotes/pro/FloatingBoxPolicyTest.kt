package com.ideanotes.pro

import com.ideanotes.pro.ui.FloatingBoxPolicy
import com.ideanotes.pro.ui.FloatingBoxPolicy.Bounds
import org.junit.Assert.*
import org.junit.Test

class FloatingBoxPolicyTest {
    @Test fun placesBesideTableOnScrolledPage() {
        val viewport = Bounds(500f, 950f, 1400f, 1400f)
        val table = Bounds(500f, 940f, 935f, 1500f)
        val (x, y) = FloatingBoxPolicy.place(viewport, 1.5f, listOf(table))
        assertTrue(x >= table.right && x + 390f <= viewport.right)
        assertTrue(y >= viewport.top && y + 180f <= viewport.bottom)
    }

    @Test fun nextBoxAvoidsFirstBoxAndImage() {
        val viewport = Bounds(0f, 0f, 350f, 600f)
        val image = Bounds(0f, 0f, 350f, 120f)
        val (x, y) = FloatingBoxPolicy.place(viewport, 1f, listOf(image))
        val first = Bounds(x, y, x + 260f, y + 120f)
        val second = FloatingBoxPolicy.place(viewport, 1f, listOf(image, first))
        assertTrue(y >= image.bottom)
        assertTrue(second.second >= first.bottom)
    }

    @Test fun filledAndVerySmallViewportStillShowsTopLeftOfNewBox() {
        val viewport = Bounds(100f, 900f, 220f, 1050f)
        assertEquals(100f to 900f, FloatingBoxPolicy.place(viewport, 2f, listOf(viewport)))
    }

    @Test fun penModeProtectsHeaderPalmContactAndImmediatePostInkTouches() {
        assertFalse(FloatingBoxPolicy.allowFinger(20f, 20f, 500L))
        assertFalse(FloatingBoxPolicy.allowFinger(40f, 68f, 500L))
        assertFalse(FloatingBoxPolicy.allowFinger(50f, 28f, 80L))
        assertTrue(FloatingBoxPolicy.allowFinger(50f, 28f, 600L))
    }
}

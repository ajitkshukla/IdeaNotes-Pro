package com.ideanotes.pro

import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenInkGesture
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeResizeHandle
import com.ideanotes.pro.ink.ShapeResizeHelper
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapeResizeAndScratchTargetsTest {

    @Test
    fun hitTestHandle_detectsAllEightHandlesAndRespectsRadius() {
        val bounds = InkBounds(100f, 100f, 300f, 220f)
        val pad = 10f
        for ((handle, pos) in ShapeResizeHelper.handlePositions(bounds, pad)) {
            assertEquals(handle, ShapeResizeHelper.hitTestHandle(pos.first, pos.second, bounds, pad, hitRadiusPx = 24f))
        }
        // Center of shape is not a handle
        assertNull(ShapeResizeHelper.hitTestHandle(200f, 160f, bounds, pad, hitRadiusPx = 24f))
    }

    @Test
    fun computeResizedBounds_anchorsOppositeEdgeAndClampsMinimumSpan() {
        val initial = InkBounds(100f, 100f, 200f, 180f)
        val br = ShapeResizeHelper.computeResizedBounds(initial, ShapeResizeHandle.BOTTOM_RIGHT, 80f, 40f, 16f)
        assertEquals(100f, br.minX, 0.01f)
        assertEquals(100f, br.minY, 0.01f)
        assertEquals(280f, br.maxX, 0.01f)
        assertEquals(220f, br.maxY, 0.01f)

        val clamped = ShapeResizeHelper.computeResizedBounds(initial, ShapeResizeHandle.LEFT, 200f, 0f, 16f)
        assertEquals(184f, clamped.minX, 0.01f)
        assertEquals(200f, clamped.maxX, 0.01f)

        // Pure horizontal line dragged at RIGHT preserves Y alignment
        val hLine = InkBounds(100f, 150f, 200f, 150f)
        val stretched = ShapeResizeHelper.computeResizedBounds(hLine, ShapeResizeHandle.RIGHT, 120f, 30f, 16f)
        assertEquals(320f, stretched.maxX, 0.01f)
        assertEquals(150f, stretched.minY, 0.01f)
        assertEquals(150f, stretched.maxY, 0.01f)
    }

    @Test
    fun erasedInkTargets_includesDrawingsAndShapesWhileRespectingReviewAndHighlighters() {
        val bounds = InkBounds(100f, 100f, 200f, 150f)
        val handwriting = InkStroke(1L, 4f, points = listOf(InkPoint(120f, 120f, 1L), InkPoint(160f, 125f, 2L)))
        val drawing = handwriting.copy(isDrawing = true)
        val shape = ShapeStrokeGenerator.generate(ShapeKind.RECTANGLE, 110f, 110f, 180f, 140f, 1L, 4f, 3L)
        val highlighter = handwriting.copy(isHighlighter = true)
        val distant = InkStroke(1L, 4f, points = listOf(InkPoint(500f, 500f, 4L), InkPoint(520f, 520f, 5L)))
        val ink = listOf(handwriting, drawing, shape, highlighter, distant)

        assertTrue(PenInkGesture.erasedInkTargets(bounds, ink, review = true).isEmpty())
        assertEquals(
            setOf(0, 1, 2),
            PenInkGesture.erasedInkTargets(bounds, ink, includeDrawingsAndShapes = true, includeHighlighters = false)
        )
        assertEquals(
            setOf(0, 1, 2, 3),
            PenInkGesture.erasedInkTargets(bounds, ink, includeDrawingsAndShapes = true, includeHighlighters = true)
        )
        // Legacy directScratchTargets remains restricted strictly to pending OCR handwriting
        assertEquals(setOf(0), PenInkGesture.directScratchTargets(bounds, ink, review = false))
        assertNotNull(ShapeResizeHelper.hitTestHandle(90f, 90f, bounds, 10f, 12f))
    }

    @Test
    fun effectivePadPx_expandsTinyShapesAndPreservesNormalShapes() {
        val normal = InkBounds(100f, 100f, 300f, 220f)
        assertEquals(10f, ShapeResizeHelper.effectivePadPx(normal, basePadPx = 10f, minSpanPx = 64f), 0.01f)

        val tiny = InkBounds(100f, 100f, 114f, 114f)
        val expanded = ShapeResizeHelper.effectivePadPx(tiny, basePadPx = 10f, minSpanPx = 64f)
        assertEquals(25f, expanded, 0.01f)
        val positions = ShapeResizeHelper.handlePositions(tiny, expanded)
        val tl = positions.getValue(ShapeResizeHandle.TOP_LEFT)
        val t = positions.getValue(ShapeResizeHandle.TOP)
        assertTrue((t.first - tl.first) >= 31f)
    }
}

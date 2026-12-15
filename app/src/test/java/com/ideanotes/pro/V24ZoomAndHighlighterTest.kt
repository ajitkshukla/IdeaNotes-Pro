package com.ideanotes.pro

import com.ideanotes.pro.ui.CanvasZoomHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V24ZoomAndHighlighterTest {

    @Test
    fun clampZoom_enforcesBoundsAndHandlesNonFinite() {
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(0.1f), 1e-5f)
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(-2.0f), 1e-5f)
        assertEquals(CanvasZoomHelper.MAX_ZOOM, CanvasZoomHelper.clampZoom(5.0f), 1e-5f)
        assertEquals(1.75f, CanvasZoomHelper.clampZoom(1.75f), 1e-5f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NaN), 1e-5f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.POSITIVE_INFINITY), 1e-5f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NEGATIVE_INFINITY), 1e-5f)
    }

    @Test
    fun screenToDoc_scalesWithZoomAndScrollOffsets() {
        val (docXZoomedIn, docYZoomedIn) = CanvasZoomHelper.screenToDoc(
            screenX = 200f,
            screenY = 300f,
            scrollX = 100f,
            scrollY = 50f,
            zoom = 2.0f
        )
        assertEquals(150f, docXZoomedIn, 1e-4f)
        assertEquals(175f, docYZoomedIn, 1e-4f)

        val (docXZoomedOut, docYZoomedOut) = CanvasZoomHelper.screenToDoc(
            screenX = 100f,
            screenY = 200f,
            scrollX = 50f,
            scrollY = 50f,
            zoom = 0.5f
        )
        assertEquals(300f, docXZoomedOut, 1e-4f)
        assertEquals(500f, docYZoomedOut, 1e-4f)
    }

    @Test
    fun computePinchScrollOffset_keepsFocalPointStationaryOnZoomIn() {
        val focusScreen = 400f
        val currentScroll = 200f
        val oldZoom = 1.0f
        val newZoom = 2.0f

        val newScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = focusScreen,
            currentScroll = currentScroll,
            oldZoom = oldZoom,
            newZoom = newZoom
        )

        assertEquals(800f, newScroll, 1e-4f)
        val docBefore = (focusScreen + currentScroll) / oldZoom
        val docAfter = (focusScreen + newScroll) / newZoom
        assertEquals(docBefore, docAfter, 1e-4f)
    }

    @Test
    fun computePinchScrollOffset_clampsNegativeScrollToZero() {
        val newScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 300f,
            currentScroll = 0f,
            oldZoom = 2.0f,
            newZoom = 1.0f
        )
        assertEquals(0f, newScroll, 1e-5f)
    }

    @Test
    fun zoomPercentLabel_formatsReadablePercentage() {
        assertEquals("50%", CanvasZoomHelper.zoomPercentLabel(0.5f))
        assertEquals("100%", CanvasZoomHelper.zoomPercentLabel(1.0f))
        assertEquals("150%", CanvasZoomHelper.zoomPercentLabel(1.5f))
        assertEquals("300%", CanvasZoomHelper.zoomPercentLabel(3.0f))
        assertEquals("100%", CanvasZoomHelper.zoomPercentLabel(Float.NaN))
        assertEquals("300%", CanvasZoomHelper.zoomPercentLabel(10.0f))
    }

    @Test
    fun highlighterPalette_containsSixDistinctColorsStartingWithYellow() {
        val palette = CanvasZoomHelper.HIGHLIGHTER_PALETTE
        assertEquals(6, palette.size)
        assertEquals(6, palette.toSet().size)
        assertEquals(0xFFFFD54FL, palette.first())
    }

    @Test
    fun highlighterPalette_includesGreenPinkBlueOrangePurple() {
        val palette = CanvasZoomHelper.HIGHLIGHTER_PALETTE
        assertTrue(palette.contains(0xFF69F0AEL)) // Mint Green
        assertTrue(palette.contains(0xFFFF80ABL)) // Pink
        assertTrue(palette.contains(0xFF80D8FFL)) // Sky Blue
        assertTrue(palette.contains(0xFFFFB74DL)) // Orange
        assertTrue(palette.contains(0xFFEA80FCL)) // Lavender Purple
    }

    @Test
    fun screenToDoc_identityAtDefaultZoomAndZeroScroll() {
        val (docX, docY) = CanvasZoomHelper.screenToDoc(
            screenX = 123.5f,
            screenY = 456.25f,
            scrollX = 0f,
            scrollY = 0f,
            zoom = CanvasZoomHelper.DEFAULT_ZOOM
        )
        assertEquals(123.5f, docX, 1e-5f)
        assertEquals(456.25f, docY, 1e-5f)
    }
}

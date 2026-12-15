package com.ideanotes.pro.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Stage 2B Dedicated Unit QA test suite for IdeaNotes Pro v2.8.6.
 * Verifies bottom padding clearance logic for the floating zoom control pill
 * in [CanvasZoomHelper.zoomPillBottomPaddingDp].
 */
class ZoomPillOverlayV286UnitTest {

    @Test
    fun zoomPillBottomPaddingDp_noOverlays_returnsDefault14Dp() {
        val padding = CanvasZoomHelper.zoomPillBottomPaddingDp(
            hasLivePreviewBanner = false,
            hasBottomDockOverlay = false
        )
        assertEquals(14f, padding, 0.0001f)
        assertEquals(
            14f,
            CanvasZoomHelper.zoomPillBottomPaddingDp(hasLivePreviewBanner = false),
            0.0001f
        )
    }

    @Test
    fun zoomPillBottomPaddingDp_livePreviewBannerOnly_returns96Dp() {
        val padding = CanvasZoomHelper.zoomPillBottomPaddingDp(
            hasLivePreviewBanner = true,
            hasBottomDockOverlay = false
        )
        assertEquals(96f, padding, 0.0001f)
        assertEquals(
            96f,
            CanvasZoomHelper.zoomPillBottomPaddingDp(hasLivePreviewBanner = true),
            0.0001f
        )
    }

    @Test
    fun zoomPillBottomPaddingDp_bottomDockOverlayOnly_returns84Dp() {
        val padding = CanvasZoomHelper.zoomPillBottomPaddingDp(
            hasLivePreviewBanner = false,
            hasBottomDockOverlay = true
        )
        assertEquals(84f, padding, 0.0001f)
    }

    @Test
    fun zoomPillBottomPaddingDp_bothOverlaysActive_prioritizesLivePreview96Dp() {
        val padding = CanvasZoomHelper.zoomPillBottomPaddingDp(
            hasLivePreviewBanner = true,
            hasBottomDockOverlay = true
        )
        assertEquals(96f, padding, 0.0001f)
    }
}

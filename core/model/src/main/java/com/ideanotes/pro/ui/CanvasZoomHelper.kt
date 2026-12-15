package com.ideanotes.pro.ui

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

data class PinchPanResult(
    val newZoom: Float,
    val newScrollX: Float,
    val newScrollY: Float
)

data class FlingVelocity(
    val vx: Float,
    val vy: Float
) {
    val isStopped: Boolean
        get() = vx == 0f && vy == 0f
}

/**
 * Pure-Kotlin zoom math and highlighter palette definitions for the IdeaNotes Pro canvas.
 * Kept free of Android framework imports so it runs cleanly in fast JVM unit tests.
 */
object CanvasZoomHelper {

    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 3.0f
    const val DEFAULT_ZOOM = 1.0f

    // Yellow, Mint Green, Pink, Sky Blue, Orange, Lavender Purple
    val HIGHLIGHTER_PALETTE: List<Long> = listOf(
        0xFFFFD54FL,
        0xFF69F0AEL,
        0xFFFF80ABL,
        0xFF80D8FFL,
        0xFFFFB74DL,
        0xFFEA80FCL
    )

    fun clampZoom(zoom: Float): Float {
        if (!zoom.isFinite()) return DEFAULT_ZOOM
        return zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun screenToDoc(
        screenX: Float,
        screenY: Float,
        scrollX: Float,
        scrollY: Float,
        zoom: Float
    ): Pair<Float, Float> {
        val safeZoom = clampZoom(zoom)
        return ((screenX + scrollX) / safeZoom) to ((screenY + scrollY) / safeZoom)
    }

    fun computePinchScrollOffset(
        focusScreen: Float,
        currentScroll: Float,
        oldZoom: Float,
        newZoom: Float
    ): Float {
        val z0 = clampZoom(oldZoom)
        val z1 = clampZoom(newZoom)
        val docFocus = (focusScreen + currentScroll) / z0
        return (docFocus * z1 - focusScreen).coerceAtLeast(0f)
    }

    fun computeAtomicPinchPan(
        oldZoom: Float,
        scaleFactor: Float,
        oldScrollX: Float,
        oldScrollY: Float,
        prevFocusX: Float,
        prevFocusY: Float,
        currFocusX: Float,
        currFocusY: Float,
        maxScrollX: Float = Float.POSITIVE_INFINITY,
        maxScrollY: Float = Float.POSITIVE_INFINITY
    ): PinchPanResult {
        val safeOldZoom = clampZoom(oldZoom)
        val safeScale = if (scaleFactor.isFinite() && scaleFactor > 0f) scaleFactor else 1f
        val newZoom = clampZoom(safeOldZoom * safeScale)

        val safeOldScrollX = if (oldScrollX.isFinite()) oldScrollX.coerceAtLeast(0f) else 0f
        val safeOldScrollY = if (oldScrollY.isFinite()) oldScrollY.coerceAtLeast(0f) else 0f
        val safePrevFocusX = if (prevFocusX.isFinite()) prevFocusX else 0f
        val safePrevFocusY = if (prevFocusY.isFinite()) prevFocusY else 0f
        val safeCurrFocusX = if (currFocusX.isFinite()) currFocusX else safePrevFocusX
        val safeCurrFocusY = if (currFocusY.isFinite()) currFocusY else safePrevFocusY

        val docX = (safeOldScrollX + safePrevFocusX) / safeOldZoom
        val docY = (safeOldScrollY + safePrevFocusY) / safeOldZoom

        val rawScrollX = docX * newZoom - safeCurrFocusX
        val rawScrollY = docY * newZoom - safeCurrFocusY

        return PinchPanResult(
            newZoom = newZoom,
            newScrollX = clampScroll(rawScrollX, maxScrollX),
            newScrollY = clampScroll(rawScrollY, maxScrollY)
        )
    }

    fun computeDampedFlingStep(
        vx: Float,
        vy: Float,
        dtSeconds: Float,
        friction: Float = 4.5f,
        stopThresholdPxPerSec: Float = 25f
    ): FlingVelocity {
        if (!vx.isFinite() || !vy.isFinite() || !dtSeconds.isFinite() ||
            !friction.isFinite() || !stopThresholdPxPerSec.isFinite()
        ) {
            return FlingVelocity(0f, 0f)
        }
        val safeDt = dtSeconds.coerceIn(0f, 0.1f)
        val safeFriction = friction.coerceAtLeast(0f)
        val safeThreshold = stopThresholdPxPerSec.coerceAtLeast(0f)

        val decay = exp(-safeFriction * safeDt)
        val nextVx = vx * decay
        val nextVy = vy * decay
        if (!nextVx.isFinite() || !nextVy.isFinite() || hypot(nextVx, nextVy) < safeThreshold) {
            return FlingVelocity(0f, 0f)
        }
        return FlingVelocity(nextVx, nextVy)
    }

    private fun clampScroll(rawScroll: Float, maxScroll: Float): Float {
        val safeRaw = if (rawScroll.isFinite()) rawScroll else 0f
        return if (maxScroll.isFinite() && maxScroll >= 0f) {
            safeRaw.coerceIn(0f, maxScroll)
        } else {
            safeRaw.coerceAtLeast(0f)
        }
    }

    fun zoomPercentLabel(zoom: Float): String {
        return "${(clampZoom(zoom) * 100f).roundToInt()}%"
    }

    fun zoomPillBottomPaddingDp(
        hasLivePreviewBanner: Boolean,
        hasBottomDockOverlay: Boolean = false
    ): Float {
        return when {
            hasLivePreviewBanner -> 96f
            hasBottomDockOverlay -> 84f
            else -> 14f
        }
    }
}

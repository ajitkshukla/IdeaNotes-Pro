package com.ideanotes.pro.ink

import kotlin.math.hypot

enum class ShapeResizeHandle {
    TOP_LEFT,
    TOP,
    TOP_RIGHT,
    RIGHT,
    BOTTOM_RIGHT,
    BOTTOM,
    BOTTOM_LEFT,
    LEFT
}

/**
 * Pure-Kotlin 8-handle bounding-box geometry for resizing inserted shapes and lassoed ink selections.
 */
object ShapeResizeHelper {
    fun effectivePadPx(
        bounds: InkBounds,
        basePadPx: Float = 10f,
        minSpanPx: Float = 48f
    ): Float {
        val minSide = minOf(bounds.width, bounds.height)
        val extra = ((minSpanPx - minSide) * 0.5f).coerceAtLeast(0f)
        return maxOf(basePadPx, extra)
    }

    fun handlePositions(
        bounds: InkBounds,
        padPx: Float = 10f
    ): Map<ShapeResizeHandle, Pair<Float, Float>> {
        val left = bounds.minX - padPx
        val right = bounds.maxX + padPx
        val top = bounds.minY - padPx
        val bottom = bounds.maxY + padPx
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        return linkedMapOf(
            ShapeResizeHandle.TOP_LEFT to (left to top),
            ShapeResizeHandle.TOP to (cx to top),
            ShapeResizeHandle.TOP_RIGHT to (right to top),
            ShapeResizeHandle.RIGHT to (right to cy),
            ShapeResizeHandle.BOTTOM_RIGHT to (right to bottom),
            ShapeResizeHandle.BOTTOM to (cx to bottom),
            ShapeResizeHandle.BOTTOM_LEFT to (left to bottom),
            ShapeResizeHandle.LEFT to (left to cy)
        )
    }

    fun hitTestHandle(
        docX: Float,
        docY: Float,
        bounds: InkBounds,
        padPx: Float = 10f,
        hitRadiusPx: Float = 32f
    ): ShapeResizeHandle? {
        if (!docX.isFinite() || !docY.isFinite() || !hitRadiusPx.isFinite() || hitRadiusPx <= 0f) {
            return null
        }
        var bestHandle: ShapeResizeHandle? = null
        var bestDist = hitRadiusPx
        for ((handle, pos) in handlePositions(bounds, padPx)) {
            val d = hypot(docX - pos.first, docY - pos.second)
            if (d <= bestDist) {
                bestDist = d
                bestHandle = handle
            }
        }
        return bestHandle
    }

    fun computeResizedBounds(
        initial: InkBounds,
        handle: ShapeResizeHandle,
        dx: Float,
        dy: Float,
        minSpanPx: Float = 16f
    ): InkBounds {
        if (!dx.isFinite() || !dy.isFinite()) return initial
        val safeMin = minSpanPx.coerceAtLeast(1f)
        val allowHorizontalResize = initial.width >= 1f ||
            handle == ShapeResizeHandle.LEFT || handle == ShapeResizeHandle.RIGHT ||
            handle == ShapeResizeHandle.TOP_LEFT || handle == ShapeResizeHandle.TOP_RIGHT ||
            handle == ShapeResizeHandle.BOTTOM_LEFT || handle == ShapeResizeHandle.BOTTOM_RIGHT
        val allowVerticalResize = initial.height >= 1f ||
            handle == ShapeResizeHandle.TOP || handle == ShapeResizeHandle.BOTTOM ||
            handle == ShapeResizeHandle.TOP_LEFT || handle == ShapeResizeHandle.TOP_RIGHT ||
            handle == ShapeResizeHandle.BOTTOM_LEFT || handle == ShapeResizeHandle.BOTTOM_RIGHT

        var left = initial.minX
        var right = initial.maxX
        var top = initial.minY
        var bottom = initial.maxY

        val movesLeft = handle == ShapeResizeHandle.TOP_LEFT ||
            handle == ShapeResizeHandle.LEFT ||
            handle == ShapeResizeHandle.BOTTOM_LEFT
        val movesRight = handle == ShapeResizeHandle.TOP_RIGHT ||
            handle == ShapeResizeHandle.RIGHT ||
            handle == ShapeResizeHandle.BOTTOM_RIGHT
        val movesTop = handle == ShapeResizeHandle.TOP_LEFT ||
            handle == ShapeResizeHandle.TOP ||
            handle == ShapeResizeHandle.TOP_RIGHT
        val movesBottom = handle == ShapeResizeHandle.BOTTOM_LEFT ||
            handle == ShapeResizeHandle.BOTTOM ||
            handle == ShapeResizeHandle.BOTTOM_RIGHT

        if (allowHorizontalResize) {
            if (movesLeft) {
                left = minOf(initial.minX + dx, right - safeMin)
            } else if (movesRight) {
                right = maxOf(initial.maxX + dx, left + safeMin)
            }
        }
        if (allowVerticalResize) {
            if (movesTop) {
                top = minOf(initial.minY + dy, bottom - safeMin)
            } else if (movesBottom) {
                bottom = maxOf(initial.maxY + dy, top + safeMin)
            }
        }

        // Preserve exact 1D alignment when dragging a pure vertical/horizontal line along its axis
        if (initial.width < 1f && (handle == ShapeResizeHandle.TOP || handle == ShapeResizeHandle.BOTTOM)) {
            left = initial.minX
            right = initial.maxX
        }
        if (initial.height < 1f && (handle == ShapeResizeHandle.LEFT || handle == ShapeResizeHandle.RIGHT)) {
            top = initial.minY
            bottom = initial.maxY
        }

        return InkBounds(minX = left, minY = top, maxX = right, maxY = bottom)
    }
}

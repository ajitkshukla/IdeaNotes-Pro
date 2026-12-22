package com.ideanotes.pro.ui

/** Canvas coordinates are unscaled pixels, including after a two-finger pan. */
internal object FloatingBoxPolicy {
    data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

    fun place(
        view: Bounds,
        density: Float,
        occupied: List<Bounds>,
        widthDp: Float = 260f,
        heightDp: Float = 120f
    ): Pair<Float, Float> {
        val width = widthDp * density
        val height = heightDp * density
        val inset = 12f * density
        val xMax = (view.right - width).coerceAtLeast(view.left)
        val yMax = (view.bottom - height).coerceAtLeast(view.top)
        val startX = (view.left + inset).coerceAtMost(xMax)
        val startY = (view.top + inset).coerceAtMost(yMax)
        val obstacles = occupied.filter {
            it.right > view.left && it.left < view.right && it.bottom > view.top && it.top < view.bottom
        }
        var best = startX to startY
        var minimum = Float.POSITIVE_INFINITY
        // Bounded work even in an import with hundreds of overlapping cards.
        for (row in 0..8) for (column in 0..8) {
            val x = startX + (xMax - startX) * column / 8f
            val y = startY + (yMax - startY) * row / 8f
            var overlap = 0f
            for (card in obstacles) {
                val w = minOf(card.right + inset, x + width) - maxOf(card.left - inset, x)
                val h = minOf(card.bottom + inset, y + height) - maxOf(card.top - inset, y)
                if (w > 0f && h > 0f) overlap += w * h
            }
            if (overlap == 0f) return x to y
            if (overlap < minimum) {
                minimum = overlap
                best = x to y
            }
        }
        return best
    }

    // Grant only the card body a deliberate finger tap, never the page beneath it.
    fun allowFinger(yFromTopDp: Float, touchMajorDp: Float, sinceInkMs: Long): Boolean =
        yFromTopDp >= 32f && touchMajorDp in 0f..56f && sinceInkMs >= 350L
}

package com.ideanotes.pro.ui

import kotlin.math.hypot

/** Keep the pen's tap tolerance constant on screen across document zoom levels. */
internal object LassoInput {
    fun exceedsTap(dx: Float, dy: Float, zoom: Float, density: Float): Boolean =
        dx.isFinite() && dy.isFinite() && zoom.isFinite() && zoom > 0f &&
            density.isFinite() && density > 0f && hypot(dx, dy) * zoom >= 4f * density
}

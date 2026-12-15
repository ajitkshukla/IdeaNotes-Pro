package com.ideanotes.pro.ui

/**
 * Pure-Kotlin ergonomics and floating dock policy constants and helpers for IdeaNotes Pro.
 */
object WorkspaceErgonomicsPolicy {
    const val MIN_TOUCH_TARGET_DP: Int = 48
    const val FLOATING_DOCK_CORNER_DP: Int = 24
    const val PILL_CORNER_DP: Int = 999
    const val TOAST_AUTO_DISMISS_MS: Long = 2200L

    fun isAccessibleTouchTarget(sizeDp: Int): Boolean = sizeDp >= MIN_TOUCH_TARGET_DP

    fun coerceTouchTargetDp(requestedDp: Int): Int = requestedDp.coerceAtLeast(MIN_TOUCH_TARGET_DP)
}

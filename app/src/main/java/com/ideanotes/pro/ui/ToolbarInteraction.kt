package com.ideanotes.pro.ui

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope

/**
 * Scrollable consumes the first down while it is still flinging. Tool strips must stop
 * on release so a quick tap after a swipe selects the tool underneath the pointer.
 * Deliberately leave note scrolling, popups and canvas stylus interception unchanged.
 */
internal object ToolbarInteraction : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float = 0f

    fun shortcutsLabel(enabled: Boolean): String =
        if (enabled) "Pen Shortcuts On" else "Pen Shortcuts Off"
}

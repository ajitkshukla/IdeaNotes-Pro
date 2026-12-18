package com.ideanotes.pro

import androidx.compose.foundation.gestures.ScrollScope
import com.ideanotes.pro.ui.ToolbarInteraction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarInteractionTest {
    @Test fun toolbarDoesNotKeepMovingOrPassVelocityToParentAfterSwipe() = runBlocking {
        val scope = object : ScrollScope {
            override fun scrollBy(pixels: Float): Float = error("Toolbar moved after release by $pixels")
        }
        with(ToolbarInteraction) {
            for (velocity in listOf(-4000f, -1f, 0f, 1f, 4000f)) {
                assertEquals(0f, scope.performFling(velocity), 0f)
            }
        }
    }

    @Test fun shortcutsStateIsReadableWithoutColor() {
        assertEquals("Pen Shortcuts On", ToolbarInteraction.shortcutsLabel(true))
        assertEquals("Pen Shortcuts Off", ToolbarInteraction.shortcutsLabel(false))
    }
}

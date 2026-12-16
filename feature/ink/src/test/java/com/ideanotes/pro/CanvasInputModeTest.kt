package com.ideanotes.pro

import com.ideanotes.pro.ui.CanvasInputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasInputModeTest {
    @Test
    fun writingNeverOptsIntoTypingFromTouch() {
        var mode = CanvasInputMode.WRITING
        assertFalse(mode.acceptsText(nativeHandwriting = false))
        repeat(100) {
            mode = mode.onPointerDown(stylusOrEraser = false)
            assertFalse(mode.acceptsText(nativeHandwriting = false))
        }
    }

    @Test
    fun penAfterTypingRelocksUntilExplicitOptIn() {
        val typing = CanvasInputMode.WRITING.toggleTyping()
        assertTrue(typing.onPointerDown(stylusOrEraser = false).acceptsText(false))
        val locked = typing.onPointerDown(stylusOrEraser = true)
        assertEquals(CanvasInputMode.WRITING, locked)
        assertFalse(locked.onPointerDown(stylusOrEraser = false).acceptsText(false))
        assertTrue(locked.toggleTyping().acceptsText(false))
        assertEquals(locked, typing.toggleTyping())
    }

    @Test
    fun nativeHandwritingCanReceiveTextWithoutEnablingTouchMode() {
        val mode = CanvasInputMode.WRITING
        assertTrue(mode.acceptsText(nativeHandwriting = true))
        assertFalse(mode.acceptsText(nativeHandwriting = false))
    }
}

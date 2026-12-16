package com.ideanotes.pro

import com.ideanotes.pro.ai.prepareWebAiPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAiPromptTest {
    @Test fun copyFailureBlocksLaunchWithStaleClipboard() {
        assertFalse(prepareWebAiPrompt("note") { false })
    }

    @Test fun browserOnlyLaunchLeavesClipboardUntouched() {
        for (payload in listOf(null, "", "  ")) {
            assertTrue(prepareWebAiPrompt(payload) { error("Unexpected copy") })
        }
    }

    @Test fun copyPreservesExactPromptOnce() {
        val copied = mutableListOf<String>()
        assertTrue(prepareWebAiPrompt(" page 1\ntext ") { copied.add(it) })
        assertEquals(listOf(" page 1\ntext "), copied)
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.ai.prepareWebAiPrompt
import com.ideanotes.pro.ai.accountPrompt
import com.ideanotes.pro.ai.useAccountByDefault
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

    @Test fun accountIsDefaultUnlessLocalOrCloudIsConfigured() {
        assertTrue(useAccountByDefault(false, false))
        assertFalse(useAccountByDefault(true, false))
        assertFalse(useAccountByDefault(false, true))
    }

    @Test fun privateNoteOmittedUnlessSelected() {
        assertEquals("Explain", accountPrompt(" Explain ", "Private", "Secret", false))
        assertEquals("", accountPrompt("", "Private", "Secret", false))
    }

    @Test fun accountActionCombinesInstructionAndTextWithoutTruncating() {
        val text = "長".repeat(13000)
        assertEquals("Extract tasks\n\nNote text:\nTitle\n$text", accountPrompt("Extract tasks", "Title", text, true))
    }
}

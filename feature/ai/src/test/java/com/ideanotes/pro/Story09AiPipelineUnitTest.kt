package com.ideanotes.pro

import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.WebSearchContextBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for STORY-09 AI pipeline helpers:
 * [LocalLlmCatalog.formatDisplayLabel] and [WebSearchContextBuilder.shouldSearchWeb].
 */
class Story09AiPipelineUnitTest {

    @Test
    fun localLlmCatalog_formatDisplayLabel_resolvesKnownModelIdsAndCustomImport() {
        assertEquals(
            "Qwen 2.5 0.5B Instruct",
            LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.QWEN25_05B_ID)
        )
        assertEquals(
            "SmolLM 135M Instruct",
            LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.SMOLLM_135M_ID)
        )
        assertEquals(
            "Qwen 2.5 1.5B Instruct",
            LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.QWEN25_15B_ID)
        )
        assertEquals(
            "Custom Imported Model",
            LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.CUSTOM_IMPORTED_ID)
        )
        assertEquals(
            "Custom Imported Model",
            LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME)
        )
    }

    @Test
    fun localLlmCatalog_formatDisplayLabel_stripsPathsAndExtensionsIntoHumanReadableLabels() {
        val taskLabel = LocalLlmCatalog.formatDisplayLabel("/data/models/gemma-2b-it.task")
        assertFalse(taskLabel.contains(".task", ignoreCase = true))
        assertFalse(taskLabel.contains('/'))
        assertEquals("Gemma 2b It", taskLabel)

        val litertLabel = LocalLlmCatalog.formatDisplayLabel("/storage/emulated/0/Download/llama_3_1b.litertlm")
        assertFalse(litertLabel.contains(".litertlm", ignoreCase = true))
        assertFalse(litertLabel.contains('/'))
        assertEquals("Llama 3 1b", litertLabel)

        val ggufLabel = LocalLlmCatalog.formatDisplayLabel("C:\\models\\phi-3-mini.gguf")
        assertFalse(ggufLabel.contains(".gguf", ignoreCase = true))
        assertFalse(ggufLabel.contains('\\'))
        assertEquals("Phi 3 Mini", ggufLabel)
    }

    @Test
    fun localLlmCatalog_formatDisplayLabel_returnsOnDeviceAiForBlankOrExtensionOnlyInput() {
        assertEquals("On-Device AI", LocalLlmCatalog.formatDisplayLabel(""))
        assertEquals("On-Device AI", LocalLlmCatalog.formatDisplayLabel("   "))
        assertEquals("On-Device AI", LocalLlmCatalog.formatDisplayLabel(".task"))
    }

    @Test
    fun webSearchContextBuilder_shouldSearchWeb_returnsFalseForNoteLocalPrompts() {
        val noteLocalPrompts = listOf(
            "Summarize this note",
            "Fix grammar",
            "Proofread my draft",
            "Make flashcards from this note",
            "Extract action items",
            "Clean up my handwriting"
        )

        for (prompt in noteLocalPrompts) {
            assertFalse(
                "Note-local prompt '$prompt' should skip web search",
                WebSearchContextBuilder.shouldSearchWeb(prompt)
            )
        }
    }

    @Test
    fun webSearchContextBuilder_shouldSearchWeb_returnsTrueForExplicitWebAndLivePrompts() {
        val webPrompts = listOf(
            "What is the latest Android 16 release?",
            "Search the web for Kotlin 2.1 features",
            "Current weather in Irving TX"
        )

        for (prompt in webPrompts) {
            assertTrue(
                "Web/live prompt '$prompt' should trigger web search",
                WebSearchContextBuilder.shouldSearchWeb(prompt)
            )
        }
    }

    @Test
    fun webSearchContextBuilder_shouldSearchWeb_returnsFalseForGreetingsAndBlankInput() {
        val skippedPrompts = listOf("hi", "thanks", "Hello!", "   ", "")

        for (prompt in skippedPrompts) {
            assertFalse(
                "Greeting/blank prompt '$prompt' should skip web search",
                WebSearchContextBuilder.shouldSearchWeb(prompt)
            )
        }
    }
}

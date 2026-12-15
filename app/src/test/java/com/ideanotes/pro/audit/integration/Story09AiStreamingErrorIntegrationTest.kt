package com.ideanotes.pro.audit.integration

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.NotesCoordinator
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-09 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies real [NotesCoordinator] AI streaming, error isolation, state reset helpers
 * (`clearAiError`, `cancelAiState`), and `CancellationException` propagation.
 */
class Story09AiStreamingErrorIntegrationTest {

    private class ImmediateCoroutineDispatcher : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = true
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            block.run()
        }
    }

    private class FakeHandwritingRecognitionService : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private class FakeStreamingAiAssistantService(
        private val onStream: suspend (
            noteTitle: String,
            noteBody: String,
            userPrompt: String,
            onPartialResponse: (String) -> Unit
        ) -> Result<String>
    ) : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = onStream(noteTitle, noteBody, userPrompt) {}

        override suspend fun askAboutNoteStreaming(
            noteTitle: String,
            noteBody: String,
            userPrompt: String,
            onPartialResponse: (String) -> Unit
        ): Result<String> = onStream(noteTitle, noteBody, userPrompt, onPartialResponse)
    }

    @Test
    fun streamingSuccess_emitsPartialChunks_updatesFinalAiResponseClearsLoadingAndRecordsLastPrompt() =
        runTest {
            val repository = InMemoryNoteRepository()
            val observedMidStreamResponses = mutableListOf<String>()
            lateinit var coordinator: NotesCoordinator

            val streamingService = FakeStreamingAiAssistantService { _, _, _, onPartial ->
                onPartial("Hello")
                assertTrue("aiLoading must remain true while streaming", coordinator.uiState.value.aiLoading)
                observedMidStreamResponses.add(coordinator.uiState.value.aiResponse)

                onPartial("Hello world")
                assertTrue("aiLoading must remain true while streaming", coordinator.uiState.value.aiLoading)
                observedMidStreamResponses.add(coordinator.uiState.value.aiResponse)

                Result.success("Hello world!")
            }

            coordinator = NotesCoordinator(
                repository = repository,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = streamingService,
                computeDispatcher = ImmediateCoroutineDispatcher()
            )
            coordinator.createNewNote(initialTitle = "Streaming Note", initialBody = "Draft content")

            val result = coordinator.askAi("  Summarize key points  ")

            assertTrue("askAi should succeed", result.isSuccess)
            assertEquals("Hello world!", result.getOrNull())
            assertEquals(listOf("Hello", "Hello world"), observedMidStreamResponses)
            assertEquals("Hello world!", coordinator.uiState.value.aiResponse)
            assertFalse("aiLoading must be false after completion", coordinator.uiState.value.aiLoading)
            assertNull("aiError must be null on success", coordinator.uiState.value.aiError)
            assertEquals("Summarize key points", coordinator.uiState.value.lastAiPrompt)
        }

    @Test
    fun errorIsolation_failureSetsAiErrorWithoutMutatingNoteBodyOrPollutingAiResponse() = runTest {
        val repository = InMemoryNoteRepository()
        val failingService = FakeStreamingAiAssistantService { _, _, _, _ ->
            Result.failure(RuntimeException("Quota exceeded"))
        }
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = failingService,
            computeDispatcher = ImmediateCoroutineDispatcher()
        )
        val originalBody = "Original user note content that must never be mutated."
        val note = coordinator.createNewNote(initialTitle = "Protected Note", initialBody = originalBody)

        val result = coordinator.askAi("Explain this note")

        assertTrue("askAi should return failure Result", result.isFailure)
        val state = coordinator.uiState.value
        assertNotNull("aiError must be populated on failure", state.aiError)
        assertTrue(
            "aiError should contain the underlying failure message",
            state.aiError!!.contains("Quota exceeded")
        )
        assertFalse("aiLoading must be false after failure", state.aiLoading)
        assertEquals("Note body in uiState must remain untouched", originalBody, state.body)
        assertEquals(
            "Persisted note body in repository must remain untouched",
            originalBody,
            repository.getNoteById(note.id)?.body
        )
        assertFalse(
            "aiResponse must NOT contain legacy 'AI Error:' prefix",
            state.aiResponse.contains("AI Error:")
        )
    }

    @Test
    fun clearAiErrorAndCancelAiState_resetErrorAndLoadingFlagsCleanly() = runTest {
        val repository = InMemoryNoteRepository()
        var failNext = true
        lateinit var coordinator: NotesCoordinator

        val service = FakeStreamingAiAssistantService { _, _, _, _ ->
            if (failNext) {
                Result.failure(RuntimeException("Quota exceeded"))
            } else {
                // Verify cancelAiState clears aiLoading while an AI call is active
                assertTrue(coordinator.uiState.value.aiLoading)
                coordinator.cancelAiState()
                assertFalse("cancelAiState must clear aiLoading", coordinator.uiState.value.aiLoading)
                assertNull("cancelAiState must clear aiError", coordinator.uiState.value.aiError)
                Result.success("Completed")
            }
        }

        coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = service,
            computeDispatcher = ImmediateCoroutineDispatcher()
        )
        coordinator.createNewNote(initialTitle = "State Reset Note", initialBody = "Body")

        // 1. Trigger error and verify clearAiError() clears it
        coordinator.askAi("First prompt")
        assertNotNull(coordinator.uiState.value.aiError)
        coordinator.clearAiError()
        assertNull("clearAiError must reset aiError to null", coordinator.uiState.value.aiError)

        // 2. Trigger error again and verify cancelAiState() clears both aiLoading and aiError
        coordinator.askAi("Second prompt")
        assertNotNull(coordinator.uiState.value.aiError)
        coordinator.cancelAiState()
        assertFalse(coordinator.uiState.value.aiLoading)
        assertNull("cancelAiState must reset aiError to null", coordinator.uiState.value.aiError)

        // 3. Verify cancelAiState() clears active aiLoading mid-request
        failNext = false
        coordinator.askAi("Third prompt")
        assertFalse(coordinator.uiState.value.aiLoading)
        assertNull(coordinator.uiState.value.aiError)
    }

    @Test
    fun cancellationException_clearsLoadingLeavesAiErrorNullAndRethrows() = runTest {
        val repository = InMemoryNoteRepository()
        val cancellingService = FakeStreamingAiAssistantService { _, _, _, onPartial ->
            onPartial("Partial chunk before cancel")
            throw CancellationException("User cancelled AI request")
        }
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = cancellingService,
            computeDispatcher = ImmediateCoroutineDispatcher()
        )
        coordinator.createNewNote(initialTitle = "Cancel Note", initialBody = "Body")

        var caughtCancellation: CancellationException? = null
        try {
            coordinator.askAi("Long analysis")
        } catch (ce: CancellationException) {
            caughtCancellation = ce
        }

        assertNotNull("CancellationException must be rethrown by askAi", caughtCancellation)
        assertFalse("aiLoading must be cleared to false on cancellation", coordinator.uiState.value.aiLoading)
        assertNull("aiError must remain null on cancellation", coordinator.uiState.value.aiError)
    }
}

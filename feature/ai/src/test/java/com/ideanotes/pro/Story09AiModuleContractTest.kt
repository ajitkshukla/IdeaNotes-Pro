package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.cloud.AiBackendMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class Story09AiModuleContractTest {

    @Test
    fun localLlmAssistantClient_containsNoRunBlockingAndUsesNonBlockingTryLockClose() {
        val source = locateAiFile("src/main/java/com/ideanotes/pro/ai/LocalLlmAssistantClient.kt").readText()

        assertFalse(
            "LocalLlmAssistantClient.kt must never use runBlocking",
            source.contains("runBlocking")
        )

        val closeBlock = extractBlock(source, "fun close()")
        assertTrue(
            "close() must attempt non-blocking mutex.tryLock()",
            closeBlock.contains("if (mutex.tryLock())")
        )
        assertTrue(
            "close() must unlock mutex in finally when tryLock succeeds",
            closeBlock.contains("closeLocked()") && closeBlock.contains("mutex.unlock()")
        )
        assertTrue(
            "close() must fall back to async closeScope.launch with mutex.withLock when busy",
            closeBlock.contains("closeScope.launch") && closeBlock.contains("mutex.withLock")
        )
    }

    @Test
    fun aiAssistantService_declaresAskAboutNoteStreamingWithDefaultFallbackToAskAboutNote() = runTest {
        val source = locateAiFile("src/main/java/com/ideanotes/pro/ai/GeminiAssistantClient.kt").readText()
        val interfaceBlock = extractBlock(source, "interface AiAssistantService")

        assertTrue(
            "AiAssistantService must declare suspend fun askAboutNoteStreaming with default fallback to askAboutNote",
            interfaceBlock.contains("suspend fun askAboutNoteStreaming(") &&
                interfaceBlock.contains("askAboutNote(noteTitle, noteBody, userPrompt).onSuccess { onPartialResponse(it) }")
        )

        // Runtime verification: implementation overriding only askAboutNote gets default streaming fallback
        val successOnlyService = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.success("Default fallback reply for $noteTitle")
        }

        val receivedPartials = mutableListOf<String>()
        val okResult = successOnlyService.askAboutNoteStreaming(
            noteTitle = "Sprint Plan",
            noteBody = "Notes",
            userPrompt = "Summarize"
        ) { chunk -> receivedPartials += chunk }

        assertEquals(Result.success("Default fallback reply for Sprint Plan"), okResult)
        assertEquals(listOf("Default fallback reply for Sprint Plan"), receivedPartials)

        val failingService = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.failure(IllegalStateException("backend failure"))
        }

        val failedPartials = mutableListOf<String>()
        val errResult = failingService.askAboutNoteStreaming(
            noteTitle = "Sprint Plan",
            noteBody = "Notes",
            userPrompt = "Summarize"
        ) { chunk -> failedPartials += chunk }

        assertTrue(errResult.isFailure)
        assertTrue("onPartialResponse must not fire on failure", failedPartials.isEmpty())
    }

    @Test
    fun routingAiAssistantClient_askAboutNoteStreaming_forwardsPartialTokensFromLocalClient() = runTest {
        var cloudCalled = false
        val localClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = error("Expected streaming path")

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                onPartialResponse("Hel")
                onPartialResponse("Hello")
                onPartialResponse("Hello world")
                return Result.success("Hello world")
            }
        }
        val cloudClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> {
                cloudCalled = true
                return Result.success("Cloud")
            }
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val partials = mutableListOf<String>()
        val result = router.askAboutNoteStreaming(
            noteTitle = "Meeting",
            noteBody = "Outline",
            userPrompt = "Summarize"
        ) { partials += it }

        assertEquals(Result.success("Hello world"), result)
        assertEquals(listOf("Hel", "Hello", "Hello world"), partials)
        assertFalse("Cloud client should not be called when local succeeds", cloudCalled)
    }

    @Test
    fun routingAiAssistantClient_askAboutNoteStreaming_fallsBackFromLocalToCloudOnFailure() = runTest {
        var localCalled = false
        var cloudCalled = false

        val localClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.failure(IllegalStateException("local failure"))

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                localCalled = true
                return Result.failure(IllegalStateException("local OOM"))
            }
        }

        val cloudClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = error("Expected cloud streaming fallback")

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                cloudCalled = true
                onPartialResponse("Cloud ")
                onPartialResponse("Cloud answer")
                return Result.success("Cloud answer")
            }
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val partials = mutableListOf<String>()
        val result = router.askAboutNoteStreaming(
            noteTitle = "Architecture",
            noteBody = "Details",
            userPrompt = "Summarize"
        ) { partials += it }

        assertTrue("Local client must be tried first", localCalled)
        assertTrue("Cloud client must be invoked as fallback", cloudCalled)
        assertEquals(Result.success("Cloud answer"), result)
        assertEquals(listOf("Cloud ", "Cloud answer"), partials)
    }

    @Test
    fun routingAiAssistantClient_askAboutNoteStreaming_rethrowsCancellationExceptionWithoutSwallowing() = runTest {
        var cloudFallbackCalled = false

        val cancellingLocalClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = throw CancellationException("cancelled")

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                throw CancellationException("user cancelled local stream")
            }
        }

        val cloudClient = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> {
                cloudFallbackCalled = true
                return Result.success("unexpected fallback")
            }
        }

        val router = RoutingAiAssistantClient(
            localClient = cancellingLocalClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        try {
            router.askAboutNoteStreaming(
                noteTitle = "Draft",
                noteBody = "Body",
                userPrompt = "Summarize"
            ) {}
            fail("Expected CancellationException to be rethrown")
        } catch (ce: CancellationException) {
            assertEquals("user cancelled local stream", ce.message)
        }

        assertFalse("Cloud fallback must NOT run after CancellationException", cloudFallbackCalled)
    }

    private fun locateAiFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("feature/ai/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
    }

    private fun extractBlock(source: String, signature: String): String {
        val startIdx = source.indexOf(signature)
        assertTrue("Expected signature not found: $signature", startIdx >= 0)
        val openBrace = source.indexOf('{', startIdx)
        assertTrue("Expected opening brace for: $signature", openBrace >= 0)

        var depth = 0
        for (i in openBrace until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(startIdx, i + 1)
                    }
                }
            }
        }
        error("Unclosed block for signature: $signature")
    }
}

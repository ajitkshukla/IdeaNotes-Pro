package com.ideanotes.pro.ai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.ideanotes.pro.cloud.AiBackendMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocalModelNotInstalledException(message: String) : IllegalStateException(message)

class NoAiBackendConfiguredException(message: String) : IllegalStateException(message)

object LocalLlmPromptFormatter {

    const val TRUNCATION_SUFFIX = "\n...[note trimmed to fit on-device context]"

    private val CODE_FENCE_MULTILINE_REGEX =
        Regex("""^```[a-zA-Z0-9_-]*[ \t]*\r?\n([\s\S]*?)\r?\n?```$""")

    private val CHATTER_PREFIX_REGEX = Regex(
        """^(?:here(?:'s| is) (?:the )?(?:cleaned|polished|corrected|fixed)(?: markdown)? (?:table|text)|(?:cleaned|polished|corrected)(?: markdown)? (?:table|text)|output)\s*:\s*""",
        RegexOption.IGNORE_CASE
    )

    fun maxBodyCharsForContext(contextTokens: Int): Int = when {
        contextTokens >= 4096 -> 8000
        contextTokens >= 2048 -> 4500
        else -> 2400
    }

    fun buildCompactPrompt(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        contextTokens: Int = 1280
    ): String {
        val cleanTitle = noteTitle.trim().ifBlank { "(Untitled)" }.take(140)
        val maxRequestChars = if (contextTokens >= 4096) 2200 else 1400
        val cleanRequest = userPrompt.trim().ifBlank { "Summarize this note." }.take(maxRequestChars)
        val maxBodyChars = maxBodyCharsForContext(contextTokens)
        val rawBody = noteBody.trim()
        val trimmedBody = when {
            rawBody.isBlank() -> "(Empty note)"
            rawBody.length <= maxBodyChars -> rawBody
            else -> rawBody.take(maxBodyChars).trimEnd() + TRUNCATION_SUFFIX
        }
        val isGroundedRequest =
            cleanRequest.contains("Live Web Search Results") || cleanRequest.contains("Current Date:")
        val systemPreamble = if (isGroundedRequest) {
            "You are a helpful AI assistant in IdeaNotes Pro. Answer the user's question directly and concisely using the Current Date and Live Web Search Results provided."
        } else {
            "You are an offline note assistant in IdeaNotes Pro. Be concise, clear, and helpful."
        }

        return buildString {
            append(systemPreamble).append('\n')
            append("Title: ").append(cleanTitle).append('\n')
            append("Note:\n").append(trimmedBody).append("\n\n")
            append("Request: ").append(cleanRequest).append('\n')
            append("Response:")
        }
    }

    fun buildHandwritingPolishPrompt(rawOcrText: String, isMarkdownTable: Boolean): String {
        val clean = rawOcrText.trim()
        return if (isMarkdownTable) {
            "Fix OCR typos in this Markdown table and keep the exact row/column structure. Output ONLY the cleaned Markdown table with no commentary:\n\n$clean"
        } else {
            "Fix handwriting OCR typos, spacing, and punctuation. Use clean Markdown bullets/headings only if clearly implied. Output ONLY the cleaned text with no commentary:\n\n$clean"
        }
    }

    fun sanitizePolishedOutput(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""

        // Strip common leading chatter prefixes (e.g., "Here is the cleaned text:")
        text = CHATTER_PREFIX_REGEX.replaceFirst(text, "").trim()

        // Strip surrounding triple-backtick code fences (e.g., ```markdown ... ``` or ``` ... ```)
        val multilineMatch = CODE_FENCE_MULTILINE_REGEX.matchEntire(text)
        if (multilineMatch != null) {
            text = multilineMatch.groupValues[1].trim()
        } else if (text.startsWith("```") && text.endsWith("```") && text.length >= 6) {
            text = text.removePrefix("```").removeSuffix("```").trim()
        }

        // Re-check chatter prefix in case it was placed inside a code block
        text = CHATTER_PREFIX_REGEX.replaceFirst(text, "").trim()
        return text
    }
}

class LocalLlmAssistantClient(
    private val context: Context,
    private val activeModelProvider: () -> ActiveLocalModelDescriptor?
) : AiAssistantService {

    private val mutex = Mutex()
    private val closeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cachedInference: LlmInference? = null
    private var cachedModelPath: String? = null
    private var cachedMaxTokens: Int = 0

    override suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String> = runInferenceWithPrompt(
        promptBuilder = { contextTokens ->
            LocalLlmPromptFormatter.buildCompactPrompt(
                noteTitle = noteTitle,
                noteBody = noteBody,
                userPrompt = userPrompt,
                contextTokens = contextTokens
            )
        },
        temperature = 0.4f
    )

    override suspend fun askAboutNoteStreaming(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        onPartialResponse: (String) -> Unit
    ): Result<String> {
        currentCoroutineContext().ensureActive()
        val result = runInferenceWithPrompt(
            promptBuilder = { contextTokens ->
                LocalLlmPromptFormatter.buildCompactPrompt(
                    noteTitle = noteTitle,
                    noteBody = noteBody,
                    userPrompt = userPrompt,
                    contextTokens = contextTokens
                )
            },
            temperature = 0.4f
        )
        return result.onSuccess { reply ->
            currentCoroutineContext().ensureActive()
            onPartialResponse(reply)
        }
    }

    override suspend fun polishHandwriting(
        rawOcrText: String,
        isMarkdownTable: Boolean
    ): Result<String> {
        val cleanInput = rawOcrText.trim()
        if (cleanInput.isBlank()) return Result.success("")
        return runInferenceWithPrompt(
            promptBuilder = {
                LocalLlmPromptFormatter.buildHandwritingPolishPrompt(
                    rawOcrText = cleanInput,
                    isMarkdownTable = isMarkdownTable
                )
            },
            temperature = 0.2f
        ).map { LocalLlmPromptFormatter.sanitizePolishedOutput(it) }
    }

    private suspend fun runInferenceWithPrompt(
        promptBuilder: (contextTokens: Int) -> String,
        temperature: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            try {
                val activeModel = activeModelProvider()
                    ?: throw LocalModelNotInstalledException(NOT_INSTALLED_MESSAGE)
                val modelFile = File(activeModel.filePath)
                if (!modelFile.exists() || modelFile.length() <= 0L) {
                    throw LocalModelNotInstalledException(NOT_INSTALLED_MESSAGE)
                }

                val inference = getOrCreateInference(
                    modelPath = activeModel.filePath,
                    maxTokens = activeModel.contextTokens
                )
                currentCoroutineContext().ensureActive()
                val prompt = promptBuilder(activeModel.contextTokens)

                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTopK(40)
                    .setTopP(0.9f)
                    .setTemperature(temperature)
                    .build()

                val reply = LlmInferenceSession.createFromOptions(inference, sessionOptions).use { session ->
                    session.addQueryChunk(prompt)
                    session.generateResponse()
                }?.trim().orEmpty()

                currentCoroutineContext().ensureActive()

                if (reply.isBlank()) {
                    error("On-device model returned an empty response. Try rephrasing your prompt.")
                }
                Result.success(reply)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    private fun getOrCreateInference(modelPath: String, maxTokens: Int): LlmInference {
        val existing = cachedInference
        if (existing != null && cachedModelPath == modelPath && cachedMaxTokens == maxTokens) {
            return existing
        }
        closeLocked()

        val created = createWithGpuCpuFallback(modelPath, maxTokens)
        cachedInference = created
        cachedModelPath = modelPath
        cachedMaxTokens = maxTokens
        return created
    }

    private fun createWithGpuCpuFallback(modelPath: String, maxTokens: Int): LlmInference {
        val gpuOptions = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(maxTokens)
            .setMaxTopK(64)
            .setPreferredBackend(LlmInference.Backend.GPU)
            .build()

        return try {
            LlmInference.createFromOptions(context.applicationContext, gpuOptions)
        } catch (_: Throwable) {
            val cpuOptions = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(maxTokens)
                .setMaxTopK(64)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build()
            LlmInference.createFromOptions(context.applicationContext, cpuOptions)
        }
    }

    suspend fun invalidateCache() {
        mutex.withLock {
            closeLocked()
        }
    }

    fun close() {
        if (mutex.tryLock()) {
            try {
                closeLocked()
            } finally {
                mutex.unlock()
            }
        } else {
            closeScope.launch {
                mutex.withLock {
                    closeLocked()
                }
            }
        }
    }

    private fun closeLocked() {
        runCatching { cachedInference?.close() }
        cachedInference = null
        cachedModelPath = null
        cachedMaxTokens = 0
    }

    companion object {
        const val NOT_INSTALLED_MESSAGE =
            "No on-device AI model is installed yet. Tap Extensions -> On-Device Local AI to install a model in 1 tap (100% offline, no API key required)."
    }
}

class RoutingAiAssistantClient(
    private val localClient: AiAssistantService,
    private val cloudClient: AiAssistantService,
    private val backendModeProvider: () -> AiBackendMode,
    private val isLocalModelInstalledProvider: () -> Boolean,
    private val hasCloudApiKeyProvider: () -> Boolean,
    private val webSearchService: WebSearchService? = null,
    private val webSearchEnabledProvider: () -> Boolean = { false },
    private val usesNativeCloudWebSearchProvider: () -> Boolean = { false },
    private val currentDateProvider: () -> String = {
        SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US).format(Date())
    },
    private val cloudProviderNameProvider: () -> String = { "Cloud AI" }
) : AiAssistantService {

    override suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String> = executeRoutedAsk(
        noteTitle = noteTitle,
        noteBody = noteBody,
        userPrompt = userPrompt,
        onPartialResponse = null
    )

    override suspend fun askAboutNoteStreaming(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        onPartialResponse: (String) -> Unit
    ): Result<String> = executeRoutedAsk(
        noteTitle = noteTitle,
        noteBody = noteBody,
        userPrompt = userPrompt,
        onPartialResponse = onPartialResponse
    )

    private suspend fun executeRoutedAsk(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        onPartialResponse: ((String) -> Unit)?
    ): Result<String> {
        currentCoroutineContext().ensureActive()
        val mode = backendModeProvider()
        val hasLocal = isLocalModelInstalledProvider()
        val hasCloud = hasCloudApiKeyProvider()

        if (!hasLocal && !hasCloud) {
            return Result.failure(
                NoAiBackendConfiguredException(NO_BACKEND_CONFIGURED_MESSAGE)
            )
        }

        if (mode == AiBackendMode.GEMINI_CLOUD && !hasCloud) {
            return Result.failure(
                MissingApiKeyException(
                    "No API key configured for ${cloudProviderNameProvider()}. Tap Models in the AI panel to paste your free API key, or tap the provider chip to switch to Local AI."
                )
            )
        }

        val useLocal = mode == AiBackendMode.LOCAL_ON_DEVICE && hasLocal
        val usesNativeCloudSearch = !useLocal && usesNativeCloudWebSearchProvider()
        val searchService = webSearchService
        val shouldSearch = WebSearchContextBuilder.shouldSearchWeb(userPrompt)

        val webResults = if (!usesNativeCloudSearch &&
            webSearchEnabledProvider() &&
            searchService != null &&
            shouldSearch
        ) {
            try {
                searchService.search(userPrompt).getOrDefault(emptyList())
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        } else {
            emptyList()
        }

        currentCoroutineContext().ensureActive()

        val groundedPrompt = when {
            webResults.isNotEmpty() -> WebSearchContextBuilder.buildGroundedPrompt(
                userPrompt = userPrompt,
                results = webResults,
                currentDateIso = currentDateProvider()
            )
            shouldSearch -> WebSearchContextBuilder.buildDateAnchoredPrompt(
                userPrompt = userPrompt,
                currentDateFull = currentDateProvider()
            )
            else -> userPrompt
        }

        suspend fun invokeClient(client: AiAssistantService, prompt: String): Result<String> {
            return if (onPartialResponse != null) {
                client.askAboutNoteStreaming(noteTitle, noteBody, prompt, onPartialResponse)
            } else {
                client.askAboutNote(noteTitle, noteBody, prompt)
            }
        }

        val rawResult = when (mode) {
            AiBackendMode.LOCAL_ON_DEVICE -> {
                if (hasLocal) {
                    val localResult = invokeClient(localClient, groundedPrompt)
                    if (localResult.isFailure && hasCloud) {
                        currentCoroutineContext().ensureActive()
                        val cloudUsesNative = usesNativeCloudWebSearchProvider()
                        val fallbackPrompt = if (cloudUsesNative) userPrompt else groundedPrompt
                        val fallbackResult = invokeClient(cloudClient, fallbackPrompt)
                        return if (!cloudUsesNative && webResults.isNotEmpty()) {
                            fallbackResult.map { WebSearchContextBuilder.appendSourcesFooter(it, webResults) }
                        } else {
                            fallbackResult
                        }
                    } else {
                        localResult
                    }
                } else {
                    invokeClient(cloudClient, groundedPrompt)
                }
            }
            AiBackendMode.GEMINI_CLOUD -> {
                if (hasCloud) {
                    invokeClient(cloudClient, groundedPrompt)
                } else {
                    invokeClient(localClient, groundedPrompt)
                }
            }
        }

        return if (webResults.isNotEmpty()) {
            rawResult.map { WebSearchContextBuilder.appendSourcesFooter(it, webResults) }
        } else {
            rawResult
        }
    }

    override suspend fun polishHandwriting(
        rawOcrText: String,
        isMarkdownTable: Boolean
    ): Result<String> {
        val cleanInput = rawOcrText.trim()
        if (cleanInput.isBlank()) return Result.success("")

        val mode = backendModeProvider()
        val hasLocal = isLocalModelInstalledProvider()
        val hasCloud = hasCloudApiKeyProvider()

        if (!hasLocal && !hasCloud) {
            return Result.failure(
                NoAiBackendConfiguredException(NO_BACKEND_CONFIGURED_MESSAGE)
            )
        }

        if (mode == AiBackendMode.GEMINI_CLOUD && !hasCloud) {
            return Result.failure(
                MissingApiKeyException(
                    "No API key configured for ${cloudProviderNameProvider()}. Tap Models in the AI panel to paste your free API key, or tap the provider chip to switch to Local AI."
                )
            )
        }

        val result = when (mode) {
            AiBackendMode.LOCAL_ON_DEVICE -> {
                if (hasLocal) {
                    val localResult = localClient.polishHandwriting(cleanInput, isMarkdownTable)
                    if (localResult.isFailure && hasCloud) {
                        cloudClient.polishHandwriting(cleanInput, isMarkdownTable)
                    } else {
                        localResult
                    }
                } else {
                    cloudClient.polishHandwriting(cleanInput, isMarkdownTable)
                }
            }
            AiBackendMode.GEMINI_CLOUD -> {
                if (hasCloud) {
                    cloudClient.polishHandwriting(cleanInput, isMarkdownTable)
                } else {
                    localClient.polishHandwriting(cleanInput, isMarkdownTable)
                }
            }
        }
        return result.map { LocalLlmPromptFormatter.sanitizePolishedOutput(it) }
    }

    companion object {
        const val NO_BACKEND_CONFIGURED_MESSAGE =
            "No AI backend is configured yet. Tap Extensions -> On-Device Local AI to install an offline model in 1 tap (no API key needed), or add a Gemini API key in Settings."
    }
}

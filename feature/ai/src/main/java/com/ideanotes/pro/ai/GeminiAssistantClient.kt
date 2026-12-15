package com.ideanotes.pro.ai

import com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private fun JSONObject.optNonNullString(key: String): String =
    if (isNull(key)) "" else optString(key, "")

private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        try {
            cancel()
        } catch (_: Throwable) {
            // Best-effort cancellation of in-flight OkHttp call
        }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) {
                cont.resumeWithException(e)
            }
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) {
                cont.resume(response)
            } else {
                response.close()
            }
        }
    })
}

enum class AiQuickAction(val label: String, val instruction: String) {
    SUMMARIZE("Summarize", "Summarize this note into concise, clear bullet points."),
    CLEAN_HANDWRITING(
        "Fix OCR / Polish",
        "Fix any handwriting-to-text recognition errors, grammar, and formatting while preserving the original meaning."
    ),
    ACTION_ITEMS("Action Items", "Extract a checklist of concrete action items and next steps from this note."),
    EXPLAIN("Expand & Explain", "Expand on the key concepts in this note with brief explanations and examples.")
}

interface AiAssistantService {
    suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String>

    suspend fun askAboutNoteStreaming(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        onPartialResponse: (String) -> Unit
    ): Result<String> = askAboutNote(noteTitle, noteBody, userPrompt).onSuccess { onPartialResponse(it) }

    suspend fun polishHandwriting(
        rawOcrText: String,
        isMarkdownTable: Boolean = false
    ): Result<String> {
        val cleanInput = rawOcrText.trim()
        if (cleanInput.isBlank()) return Result.success("")
        val instruction = if (isMarkdownTable) {
            "Fix OCR typos in this Markdown table and keep the exact row/column structure. Output ONLY the cleaned Markdown table with no commentary."
        } else {
            "Fix handwriting OCR typos, spacing, and punctuation. Use clean Markdown bullets/headings only if clearly implied. Output ONLY the cleaned text with no commentary."
        }
        return askAboutNote(
            noteTitle = "Handwriting OCR",
            noteBody = cleanInput,
            userPrompt = instruction
        ).map { LocalLlmPromptFormatter.sanitizePolishedOutput(it) }
    }
}

class MissingApiKeyException(message: String) : IllegalStateException(message)

object GeminiPromptBuilder {

    fun fastThinkingLevelForModel(model: String): String? {
        val lower = model.trim().lowercase()
        return when {
            lower.startsWith("gemini-3.5-flash-lite") || lower.startsWith("gemini-3.6-flash") -> "MINIMAL"
            lower.startsWith("gemini-3.8-flash") || lower.startsWith("gemini-4") -> "LOW"
            else -> null
        }
    }

    fun buildPrompt(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): String = buildString {
        append("You are an intelligent note-taking assistant inside IdeaNotes Pro on an Android tablet.\n")
        append("Respond clearly and concisely so the user can directly read or append your answer into their note.\n\n")
        append("Note Title: ${noteTitle.trim().ifBlank { "(Untitled)" }}\n")
        append("Note Content:\n${noteBody.trim().ifBlank { "(Empty note)" }}\n\n")
        append("User Request: ${userPrompt.trim()}")
    }

    fun buildRequestPayloadJson(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        enableGoogleSearch: Boolean = false,
        thinkingLevel: String? = null
    ): String {
        val fullPrompt = buildPrompt(noteTitle, noteBody, userPrompt)
        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", fullPrompt))
                        )
                    }
                )
            )
            if (enableGoogleSearch) {
                put(
                    "tools",
                    JSONArray().put(
                        JSONObject().put("google_search", JSONObject())
                    )
                )
            }
            if (!thinkingLevel.isNullOrBlank()) {
                put(
                    "generationConfig",
                    JSONObject().put(
                        "thinkingConfig",
                        JSONObject().put("thinkingLevel", thinkingLevel.trim())
                    )
                )
            }
        }.toString()
    }
}

object GeminiResponseParser {

    fun parseGenerateContentResponse(rawJson: String): Result<String> = runCatching {
        if (rawJson.isBlank()) {
            error("Gemini returned an empty response.")
        }

        val root = JSONObject(rawJson)
        val blockReason = root.optJSONObject("promptFeedback")
            ?.optNonNullString("blockReason")
            ?.trim()
            .orEmpty()
        if (blockReason.isNotEmpty()) {
            error("Request was blocked by Gemini safety filters ($blockReason).")
        }

        val firstCandidate = root.optJSONArray("candidates")?.optJSONObject(0)
            ?: error("Gemini did not return any response candidates.")

        val parts = firstCandidate.optJSONObject("content")?.optJSONArray("parts")
        val combinedText = buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val partText = parts.optJSONObject(i)?.optNonNullString("text").orEmpty()
                    if (partText.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(partText.trim())
                    }
                }
            }
        }

        if (combinedText.isNotBlank()) {
            val groundingSources = extractGroundingSources(firstCandidate)
            if (groundingSources.isNotEmpty()) {
                WebSearchContextBuilder.appendSourcesFooter(combinedText, groundingSources)
            } else {
                combinedText
            }
        } else {
            val finishReason = firstCandidate.optNonNullString("finishReason").trim()
            if (finishReason.isNotEmpty() && finishReason != "STOP") {
                error("Gemini stopped without returning text (reason: $finishReason).")
            } else {
                error("No response text returned by Gemini.")
            }
        }
    }

    private fun extractGroundingSources(candidate: JSONObject): List<WebSearchResult> {
        val chunks = candidate.optJSONObject("groundingMetadata")
            ?.optJSONArray("groundingChunks")
            ?: return emptyList()

        val results = mutableListOf<WebSearchResult>()
        val seenUris = mutableSetOf<String>()
        for (i in 0 until chunks.length()) {
            val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
            val uri = web.optNonNullString("uri").trim()
            if (uri.isBlank() || !seenUris.add(uri)) continue
            val title = web.optNonNullString("title").trim().ifBlank { uri }
            results += WebSearchResult(title = title, snippet = "", url = uri)
        }
        return results
    }

    fun parseApiErrorMessage(httpCode: Int, rawBody: String): String {
        val apiMessage = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optNonNullString("message").orEmpty()
        }.getOrDefault("").trim()

        val lower = apiMessage.lowercase()
        return when {
            httpCode == 401 || httpCode == 403 || lower.contains("api key") ->
                "Invalid or unauthorized Gemini API key ($httpCode). Check your key in Settings."
            httpCode == 429 ->
                if (apiMessage.isNotBlank()) {
                    "Gemini rate limit exceeded (429): ${apiMessage.take(240).trimEnd()}"
                } else {
                    "Gemini rate limit exceeded (429). Wait a moment and try again."
                }
            apiMessage.isNotBlank() ->
                "Gemini API error ($httpCode): $apiMessage"
            else ->
                "Gemini API error ($httpCode)."
        }
    }
}

class GeminiAssistantClient(
    private val apiKeyProvider: () -> String = { "" },
    private val modelProvider: () -> String = { DEFAULT_GEMINI_MODEL },
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val webSearchEnabledProvider: () -> Boolean = { false },
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val defaultApiKey: String = ""
) : AiAssistantService {

    companion object {
        const val MODEL_COOLDOWN_MS = 10L * 60L * 1000L
        const val GROUNDING_COOLDOWN_MS = 10L * 60L * 1000L

        val FREE_TIER_FALLBACK_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash",
            "gemini-2.5-flash"
        )

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private val throttledModelsUntilMs = ConcurrentHashMap<String, Long>()
    @Volatile private var groundingBlockedUntilMs: Long = 0L

    override suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String> {
        val shouldUseSearch = webSearchEnabledProvider() &&
            WebSearchContextBuilder.shouldSearchWeb(userPrompt)
        return executeRequest(
            noteTitle = noteTitle,
            noteBody = noteBody,
            userPrompt = userPrompt,
            enableGoogleSearch = shouldUseSearch
        )
    }

    override suspend fun polishHandwriting(
        rawOcrText: String,
        isMarkdownTable: Boolean
    ): Result<String> {
        val cleanInput = rawOcrText.trim()
        if (cleanInput.isBlank()) return Result.success("")
        val instruction = if (isMarkdownTable) {
            "Fix OCR typos in this Markdown table and keep the exact row/column structure. Output ONLY the cleaned Markdown table with no commentary."
        } else {
            "Fix handwriting OCR typos, spacing, and punctuation. Use clean Markdown bullets/headings only if clearly implied. Output ONLY the cleaned text with no commentary."
        }
        return executeRequest(
            noteTitle = "Handwriting OCR",
            noteBody = cleanInput,
            userPrompt = instruction,
            enableGoogleSearch = false
        ).map { LocalLlmPromptFormatter.sanitizePolishedOutput(it) }
    }

    private suspend fun executeRequest(
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        enableGoogleSearch: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiKey = apiKeyProvider().trim().ifBlank { defaultApiKey.trim() }
            if (apiKey.isBlank()) {
                throw MissingApiKeyException(
                    "Gemini API key not configured. Tap the Settings (gear) icon in the sidebar to paste your free key from aistudio.google.com/apikey."
                )
            }
            val model = modelProvider().trim().ifBlank { DEFAULT_GEMINI_MODEL }
            fun buildModelUrl(targetModel: String): String =
                "https://generativelanguage.googleapis.com/v1beta/models/$targetModel:generateContent?key=$apiKey"

            val now = clockMillisProvider()
            val tryGrounded = enableGoogleSearch && groundingBlockedUntilMs <= now

            val allCandidates = buildList {
                add(model)
                FREE_TIER_FALLBACK_MODELS.forEach { fallback ->
                    if (!fallback.equals(model, ignoreCase = true)) {
                        add(fallback)
                    }
                }
            }
            val nonCooledCandidates = allCandidates.filter { candidate ->
                (throttledModelsUntilMs[candidate.lowercase()] ?: 0L) <= now
            }
            val cooledCandidates = allCandidates.filter { candidate ->
                (throttledModelsUntilMs[candidate.lowercase()] ?: 0L) > now
            }
            val orderedCandidates = nonCooledCandidates + cooledCandidates

            var lastCode = 0
            var lastBody = ""

            for ((index, candidateModel) in orderedCandidates.withIndex()) {
                currentCoroutineContext().ensureActive()
                val url = buildModelUrl(candidateModel)
                var effectiveThinkingLevel = GeminiPromptBuilder.fastThinkingLevelForModel(candidateModel)
                val attemptGrounded = tryGrounded && index == 0

                suspend fun callCandidate(useSearch: Boolean): Pair<Int, String> {
                    val (code, body) = sendGenerateContent(
                        url = url,
                        noteTitle = noteTitle,
                        noteBody = noteBody,
                        userPrompt = userPrompt,
                        enableGoogleSearch = useSearch,
                        thinkingLevel = effectiveThinkingLevel
                    )
                    if (code == 400 && effectiveThinkingLevel != null && body.lowercase().contains("thinking")) {
                        effectiveThinkingLevel = null
                        return sendGenerateContent(
                            url = url,
                            noteTitle = noteTitle,
                            noteBody = noteBody,
                            userPrompt = userPrompt,
                            enableGoogleSearch = useSearch,
                            thinkingLevel = null
                        )
                    }
                    return code to body
                }

                if (attemptGrounded) {
                    val (groundedCode, groundedBody) = callCandidate(useSearch = true)
                    lastCode = groundedCode
                    lastBody = groundedBody

                    if (lastCode in 200..299) {
                        throttledModelsUntilMs.remove(candidateModel.lowercase())
                        return@withContext GeminiResponseParser.parseGenerateContentResponse(lastBody)
                    }

                    if (lastCode == 401) {
                        break
                    }

                    val shouldRetryWithoutSearch =
                        (lastCode == 400 && isGoogleSearchUnsupportedError(lastBody)) ||
                            lastCode == 403 ||
                            lastCode == 429

                    if (lastCode == 429 || lastCode == 403) {
                        groundingBlockedUntilMs = now + GROUNDING_COOLDOWN_MS
                    }

                    if (shouldRetryWithoutSearch) {
                        val (retryCode, retryBody) = callCandidate(useSearch = false)
                        lastCode = retryCode
                        lastBody = retryBody

                        if (lastCode in 200..299) {
                            throttledModelsUntilMs.remove(candidateModel.lowercase())
                            return@withContext GeminiResponseParser.parseGenerateContentResponse(lastBody)
                        }
                    }
                } else {
                    val (code, body) = callCandidate(useSearch = false)
                    lastCode = code
                    lastBody = body

                    if (lastCode in 200..299) {
                        throttledModelsUntilMs.remove(candidateModel.lowercase())
                        return@withContext GeminiResponseParser.parseGenerateContentResponse(lastBody)
                    }
                }

                if (lastCode == 429) {
                    throttledModelsUntilMs[candidateModel.lowercase()] = now + MODEL_COOLDOWN_MS
                }

                if (lastCode == 401 || lastCode == 403) {
                    break
                }

                if (lastCode != 429 && lastCode != 404) {
                    break
                }
            }

            Result.failure(IllegalStateException(GeminiResponseParser.parseApiErrorMessage(lastCode, lastBody)))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun sendGenerateContent(
        url: String,
        noteTitle: String,
        noteBody: String,
        userPrompt: String,
        enableGoogleSearch: Boolean,
        thinkingLevel: String? = null
    ): Pair<Int, String> {
        val payload = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = noteTitle,
            noteBody = noteBody,
            userPrompt = userPrompt,
            enableGoogleSearch = enableGoogleSearch,
            thinkingLevel = thinkingLevel
        )
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return httpClient.newCall(request).awaitResponse().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    private fun isGoogleSearchUnsupportedError(rawBody: String): Boolean {
        val lower = rawBody.lowercase()
        return lower.contains("google_search") || lower.contains("tool")
    }
}

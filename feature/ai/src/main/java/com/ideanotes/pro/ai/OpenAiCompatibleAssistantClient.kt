package com.ideanotes.pro.ai

import com.ideanotes.pro.cloud.CloudAiProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

object OpenAiPromptBuilder {

    private const val SYSTEM_PROMPT =
        "You are an intelligent note-taking assistant inside IdeaNotes Pro on an Android tablet. " +
            "Respond clearly and concisely so the user can directly read or append your answer into their note."

    fun buildRequestPayloadJson(
        model: String,
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): String {
        val userContent = buildString {
            append("Note Title: ").append(noteTitle.trim().ifBlank { "(Untitled)" }).append('\n')
            append("Note Content:\n").append(noteBody.trim().ifBlank { "(Empty note)" }).append("\n\n")
            append("User Request: ").append(userPrompt.trim())
        }

        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", SYSTEM_PROMPT)
                }
            )
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userContent)
                }
            )
        }

        return JSONObject().apply {
            put("model", model.trim())
            put("messages", messages)
            put("temperature", 0.4)
        }.toString()
    }

    fun resolveChatCompletionsUrl(baseUrl: String): String {
        val normalized = baseUrl.trim().trimEnd('/')
        require(normalized.isNotBlank()) { "Base URL cannot be blank." }
        val lower = normalized.lowercase()
        require(lower.startsWith("http://") || lower.startsWith("https://")) {
            "Base URL must start with http:// or https://."
        }
        return if (lower.endsWith("/chat/completions")) {
            normalized
        } else {
            "$normalized/chat/completions"
        }
    }
}

object OpenAiResponseParser {

    private val THINK_BLOCK_REGEX = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)

    fun parseChatCompletionResponse(rawJson: String): Result<String> = runCatching {
        if (rawJson.isBlank()) {
            error("AI provider returned an empty response.")
        }

        val root = JSONObject(rawJson)
        val choices = root.optJSONArray("choices")
        val firstChoice = choices?.optJSONObject(0)
            ?: error("AI provider did not return any response choices.")

        val rawContent = firstChoice.optJSONObject("message")?.optNonNullString("content")
            ?.trim()
            .orEmpty()
        if (rawContent.isBlank()) {
            error("No response text returned by AI provider.")
        }

        val stripped = THINK_BLOCK_REGEX.replace(rawContent, "").trim()
        stripped.ifBlank { rawContent }
    }

    fun parseApiErrorMessage(providerName: String, httpCode: Int, rawBody: String): String {
        val apiMessage = runCatching {
            val root = JSONObject(rawBody)
            val errObj = root.optJSONObject("error")
            if (errObj != null) {
                errObj.optNonNullString("message").trim()
            } else {
                root.optNonNullString("error").ifBlank { root.optNonNullString("message") }.trim()
            }
        }.getOrDefault("")

        val lower = apiMessage.lowercase()
        return when {
            httpCode == 401 || httpCode == 403 || lower.contains("api key") || lower.contains("unauthorized") ->
                "Invalid or unauthorized $providerName API key ($httpCode). Check your key in Settings."
            httpCode == 404 ->
                if (apiMessage.isNotBlank()) {
                    "$providerName endpoint or model not found (404): $apiMessage"
                } else {
                    "$providerName endpoint or model not found (404). Check your base URL and model ID."
                }
            httpCode == 429 ->
                if (apiMessage.isNotBlank()) {
                    "$providerName rate limit exceeded (429): ${apiMessage.take(240).trimEnd()}"
                } else {
                    "$providerName rate limit exceeded (429). Wait a moment and try again."
                }
            apiMessage.isNotBlank() ->
                "$providerName API error ($httpCode): $apiMessage"
            else ->
                "$providerName API error ($httpCode)."
        }
    }
}

class OpenAiCompatibleAssistantClient(
    private val providerProvider: () -> CloudAiProvider,
    private val apiKeyProvider: () -> String,
    private val modelProvider: () -> String,
    private val baseUrlProvider: () -> String = { providerProvider().defaultBaseUrl },
    private val httpClient: OkHttpClient = defaultHttpClient()
) : AiAssistantService {

    companion object {
        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val provider = providerProvider()
            val apiKey = apiKeyProvider().trim()
            if (provider.requiresApiKey && apiKey.isBlank()) {
                throw MissingApiKeyException(
                    "${provider.displayName} API key not configured. ${provider.signupHint}"
                )
            }

            val rawBaseUrl = baseUrlProvider().trim().ifBlank { provider.defaultBaseUrl }
            val url = OpenAiPromptBuilder.resolveChatCompletionsUrl(rawBaseUrl)
            val model = modelProvider().trim().ifBlank { provider.defaultModel }
            val payload = OpenAiPromptBuilder.buildRequestPayloadJson(
                model = model,
                noteTitle = noteTitle,
                noteBody = noteBody,
                userPrompt = userPrompt
            )

            val requestBuilder = Request.Builder()
                .url(url)
                .header("HTTP-Referer", "https://ideanotes.pro")
                .header("X-Title", "IdeaNotes Pro")
                .post(payload.toRequestBody("application/json".toMediaType()))

            if (apiKey.isNotBlank()) {
                requestBuilder.header("Authorization", "Bearer $apiKey")
            }

            httpClient.newCall(requestBuilder.build()).awaitResponse().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error(
                        OpenAiResponseParser.parseApiErrorMessage(
                            providerName = provider.displayName,
                            httpCode = resp.code,
                            rawBody = raw
                        )
                    )
                }
                OpenAiResponseParser.parseChatCompletionResponse(raw)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}

class CloudAiDispatcher(
    private val providerProvider: () -> CloudAiProvider,
    private val geminiClient: AiAssistantService,
    private val openAiClient: AiAssistantService
) : AiAssistantService {

    private fun activeClient(): AiAssistantService =
        if (providerProvider() == CloudAiProvider.GEMINI) geminiClient else openAiClient

    override suspend fun askAboutNote(
        noteTitle: String,
        noteBody: String,
        userPrompt: String
    ): Result<String> = activeClient().askAboutNote(noteTitle, noteBody, userPrompt)

    override suspend fun polishHandwriting(
        rawOcrText: String,
        isMarkdownTable: Boolean
    ): Result<String> = activeClient().polishHandwriting(rawOcrText, isMarkdownTable)
}

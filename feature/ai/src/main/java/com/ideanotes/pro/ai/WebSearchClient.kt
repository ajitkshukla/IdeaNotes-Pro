package com.ideanotes.pro.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchResult(
    val title: String,
    val snippet: String,
    val url: String
)

interface WebSearchService {
    suspend fun search(query: String, maxResults: Int = 4): Result<List<WebSearchResult>>
}

object WebSearchParser {

    private val DDG_ANCHOR_REGEX = Regex(
        """<a\b([^>]*class="[^"]*\bresult__a\b[^"]*"[^>]*)>([\s\S]*?)</a>""",
        RegexOption.IGNORE_CASE
    )
    private val DDG_SNIPPET_REGEX = Regex(
        """<(?:a|div|span)\b[^>]*class="[^"]*\bresult__snippet\b[^"]*"[^>]*>([\s\S]*?)</(?:a|div|span)>""",
        RegexOption.IGNORE_CASE
    )
    private val HREF_REGEX = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val UDDG_PARAM_REGEX = Regex("""(?:[?&]|&amp;)uddg=([^&]+)""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(\d+);""")
    private val HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")

    fun parseDuckDuckGoHtml(html: String, maxResults: Int = 4): List<WebSearchResult> {
        if (html.isBlank() || maxResults <= 0) return emptyList()

        val anchors = DDG_ANCHOR_REGEX.findAll(html).toList()
        if (anchors.isEmpty()) return emptyList()

        val results = mutableListOf<WebSearchResult>()
        val seenUrls = mutableSetOf<String>()

        for (index in anchors.indices) {
            if (results.size >= maxResults) break
            val anchorMatch = anchors[index]
            val attrs = anchorMatch.groupValues[1]
            val rawTitle = anchorMatch.groupValues[2]
            val rawHref = HREF_REGEX.find(attrs)?.groupValues?.getOrNull(1).orEmpty()

            val sliceStart = anchorMatch.range.last + 1
            val sliceEnd = if (index + 1 < anchors.size) anchors[index + 1].range.first else html.length
            val blockSlice = if (sliceStart < sliceEnd) html.substring(sliceStart, sliceEnd) else ""
            val rawSnippet = DDG_SNIPPET_REGEX.find(blockSlice)?.groupValues?.getOrNull(1).orEmpty()

            val title = cleanHtmlText(rawTitle)
            val snippet = cleanHtmlText(rawSnippet)
            val url = unwrapDuckDuckGoUrl(rawHref)

            if (title.isNotBlank() && snippet.isNotBlank() && url.isNotBlank() && seenUrls.add(url)) {
                results += WebSearchResult(title = title, snippet = snippet, url = url)
            }
        }

        return results
    }

    fun parseWikipediaSearchJson(rawJson: String, maxResults: Int = 3): List<WebSearchResult> {
        if (rawJson.isBlank() || maxResults <= 0) return emptyList()

        return runCatching {
            val root = JSONObject(rawJson)
            val searchArray = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            val results = mutableListOf<WebSearchResult>()

            for (i in 0 until searchArray.length()) {
                if (results.size >= maxResults) break
                val item = searchArray.optJSONObject(i) ?: continue
                val title = cleanHtmlText(item.optString("title", ""))
                val snippet = cleanHtmlText(item.optString("snippet", ""))
                if (title.isBlank() || snippet.isBlank()) continue

                val encodedTitle = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
                    .replace("%2F", "/")
                val url = "https://en.wikipedia.org/wiki/$encodedTitle"
                results += WebSearchResult(title = title, snippet = snippet, url = url)
            }

            results
        }.getOrDefault(emptyList())
    }

    internal fun unwrapDuckDuckGoUrl(rawHref: String): String {
        val unescaped = unescapeHtmlEntities(rawHref).trim()
        if (unescaped.isBlank()) return ""

        val uddgMatch = UDDG_PARAM_REGEX.find(unescaped)
        if (uddgMatch != null) {
            val encodedTarget = uddgMatch.groupValues[1]
            val decoded = runCatching { URLDecoder.decode(encodedTarget, "UTF-8") }
                .getOrDefault("")
                .trim()
            if (decoded.startsWith("http://", ignoreCase = true) ||
                decoded.startsWith("https://", ignoreCase = true)
            ) {
                return decoded
            }
            return ""
        }

        return when {
            unescaped.startsWith("http://", ignoreCase = true) ||
                unescaped.startsWith("https://", ignoreCase = true) -> unescaped
            unescaped.startsWith("//") -> "https:$unescaped"
            else -> ""
        }
    }

    internal fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        val withoutTags = HTML_TAG_REGEX.replace(raw, " ")
        val unescaped = unescapeHtmlEntities(withoutTags)
        return WHITESPACE_REGEX.replace(unescaped, " ").trim()
    }

    internal fun unescapeHtmlEntities(text: String): String {
        if (text.isEmpty() || !text.contains('&')) return text
        var result = text
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
        result = NUMERIC_ENTITY_REGEX.replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        result = HEX_ENTITY_REGEX.replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        // Decode &amp; last so double-encoded entities don't prematurely decode tags
        return result.replace("&amp;", "&")
    }
}

object WebSearchContextBuilder {

    private val NOTE_INTERNAL_INSTRUCTIONS = setOf(
        AiQuickAction.SUMMARIZE.instruction.trim(),
        AiQuickAction.CLEAN_HANDWRITING.instruction.trim(),
        AiQuickAction.ACTION_ITEMS.instruction.trim()
    )

    private val CONVERSATIONAL_GREETINGS = setOf(
        "hi", "hello", "hey", "yo", "sup", "thanks", "thank you", "thx",
        "ok", "okay", "cool", "great", "good morning", "good afternoon",
        "good evening", "test", "testing", "ping"
    )

    private val WHITESPACE_REGEX = Regex("""\s+""")

    private val NOTE_LOCAL_PHRASES = listOf(
        "summarize this note",
        "summarize my note",
        "summarize the note",
        "summarize this",
        "fix grammar",
        "fix typos",
        "fix spelling",
        "proofread",
        "rewrite this",
        "rephrase this",
        "format this",
        "clean up this note",
        "clean up my handwriting",
        "clean up handwriting",
        "polish this note",
        "polish my note",
        "convert to bullet",
        "turn into bullet",
        "make flashcards",
        "create flashcards",
        "generate flashcards",
        "extract action items",
        "action items from this note",
        "translate this note",
        "translate my note"
    )

    private val EXPLICIT_WEB_SIGNALS = listOf(
        "search the web",
        "search online",
        "look up online",
        "web search",
        "latest",
        "today",
        "current"
    )

    fun isConversationalGreeting(userPrompt: String): Boolean {
        val normalized = userPrompt.trim().lowercase().trimEnd('!', '.', '?', ',').trim()
        return normalized in CONVERSATIONAL_GREETINGS
    }

    fun shouldSearchWeb(userPrompt: String): Boolean {
        val effective = extractEffectiveUserPrompt(userPrompt)
        if (effective.isBlank()) return false
        if (effective in NOTE_INTERNAL_INSTRUCTIONS) return false
        if (isConversationalGreeting(effective)) return false
        val normalized = effective.lowercase().replace(WHITESPACE_REGEX, " ")
        val requestsLiveWebInfo = EXPLICIT_WEB_SIGNALS.any { normalized.contains(it) }
        if (!requestsLiveWebInfo && NOTE_LOCAL_PHRASES.any { normalized.contains(it) }) {
            return false
        }
        return true
    }

    private fun extractEffectiveUserPrompt(userPrompt: String): String {
        val trimmed = userPrompt.trim()
        val marker = "User Question:"
        val markerIdx = trimmed.indexOf(marker)
        if (markerIdx >= 0 && trimmed.startsWith("Current Date:")) {
            return trimmed.substring(markerIdx + marker.length).trim()
        }
        return trimmed
    }

    fun buildGroundedPrompt(
        userPrompt: String,
        results: List<WebSearchResult>,
        currentDateIso: String
    ): String {
        if (results.isEmpty()) return userPrompt
        return buildString {
            append("Current Date: ").append(currentDateIso.trim()).append('\n')
            append("User Question: ").append(userPrompt.trim()).append("\n\n")
            append("Live Web Search Results (prioritize these live web results over outdated training data when answering):\n")
            results.forEachIndexed { index, item ->
                append('[').append(index + 1).append("] ")
                append(item.title.trim()).append(": ").append(item.snippet.trim().take(180)).append('\n')
            }
        }.trimEnd()
    }

    fun buildDateAnchoredPrompt(
        userPrompt: String,
        currentDateFull: String
    ): String {
        val trimmedPrompt = userPrompt.trim()
        if (trimmedPrompt.isBlank()) return userPrompt
        val trimmedDate = currentDateFull.trim()
        if (trimmedDate.isBlank()) return trimmedPrompt
        return "Current Date: $trimmedDate\nUser Question: $trimmedPrompt"
    }

    fun appendSourcesFooter(answer: String, results: List<WebSearchResult>): String {
        val trimmedAnswer = answer.trimEnd()
        val validResults = results.filter { it.url.isNotBlank() }
        if (trimmedAnswer.isBlank() || validResults.isEmpty()) return answer
        if (trimmedAnswer.contains("\nSources:\n") || trimmedAnswer.startsWith("Sources:\n")) {
            return answer
        }

        return buildString {
            append(trimmedAnswer)
            append("\n\nSources:\n")
            validResults.forEachIndexed { idx, item ->
                val label = item.title.trim().ifBlank { item.url.trim() }
                append("- ").append(label).append(" (").append(item.url.trim()).append(')')
                if (idx < validResults.lastIndex) append('\n')
            }
        }
    }
}

class LiveWebSearchClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) : WebSearchService {

    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanedQuery = query.trim()
                if (cleanedQuery.isBlank() || maxResults <= 0) return@runCatching emptyList()

                val encodedQuery = URLEncoder.encode(cleanedQuery, "UTF-8")

                val ddgResults = runCatching {
                    val ddgUrl = "https://html.duckduckgo.com/html/?q=$encodedQuery"
                    val request = Request.Builder()
                        .url(ddgUrl)
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Accept", "text/html,application/xhtml+xml")
                        .get()
                        .build()
                    httpClient.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) emptyList()
                        else WebSearchParser.parseDuckDuckGoHtml(resp.body?.string().orEmpty(), maxResults)
                    }
                }.getOrDefault(emptyList())

                if (ddgResults.isNotEmpty()) {
                    return@runCatching ddgResults
                }

                val wikiLimit = maxResults.coerceAtMost(5)
                val wikiUrl =
                    "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedQuery&format=json&utf8=1&srlimit=$wikiLimit"
                val wikiRequest = Request.Builder()
                    .url(wikiUrl)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()

                httpClient.newCall(wikiRequest).execute().use { resp ->
                    if (!resp.isSuccessful) emptyList()
                    else WebSearchParser.parseWikipediaSearchJson(resp.body?.string().orEmpty(), maxResults)
                }
            }
        }
}

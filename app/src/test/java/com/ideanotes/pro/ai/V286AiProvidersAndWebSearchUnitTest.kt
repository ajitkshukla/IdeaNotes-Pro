package com.ideanotes.pro.ai

import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class V286AiProvidersAndWebSearchUnitTest {

    // =========================================================================
    // 1. CloudAiProvider catalog & AppSettings
    // =========================================================================

    @Test
    fun cloudAiProviderCatalog_containsAllSevenProvidersWithValidMetadataAndFreeModels() {
        val expectedNames = setOf(
            "GEMINI",
            "OPENCODE_ZEN",
            "OPENROUTER",
            "NVIDIA_NIM",
            "GROQ",
            "DEEPSEEK_DIRECT",
            "CUSTOM_OPENAI"
        )
        assertEquals(7, CloudAiProvider.entries.size)
        assertEquals(expectedNames, CloudAiProvider.entries.map { it.name }.toSet())

        for (provider in CloudAiProvider.entries) {
            assertTrue("${provider.name} displayName must not be blank", provider.displayName.isNotBlank())
            assertTrue("${provider.name} signupHint must not be blank", provider.signupHint.isNotBlank())
            assertTrue(
                "${provider.name} defaultBaseUrl must use http or https",
                provider.defaultBaseUrl.startsWith("https://") || provider.defaultBaseUrl.startsWith("http://")
            )
            assertTrue("${provider.name} defaultModel must not be blank", provider.defaultModel.isNotBlank())
            assertTrue("${provider.name} freeModels must not be empty", provider.freeModels.isNotEmpty())
            assertTrue(
                "${provider.name} defaultModel should be included in freeModels",
                provider.freeModels.any { it.id == provider.defaultModel }
            )
            for (preset in provider.freeModels) {
                assertTrue("${provider.name} preset id must not be blank", preset.id.isNotBlank())
                assertTrue("${provider.name} preset label must not be blank", preset.label.isNotBlank())
                assertTrue("${provider.name} preset badge must not be blank", preset.badge.isNotBlank())
            }
        }

        assertFalse(CloudAiProvider.GEMINI.isOpenAiCompatible)
        assertTrue(CloudAiProvider.OPENCODE_ZEN.isOpenAiCompatible)
        assertTrue(CloudAiProvider.OPENROUTER.isOpenAiCompatible)
        assertTrue(CloudAiProvider.NVIDIA_NIM.isOpenAiCompatible)
        assertTrue(CloudAiProvider.GROQ.isOpenAiCompatible)
        assertTrue(CloudAiProvider.DEEPSEEK_DIRECT.isOpenAiCompatible)
        assertTrue(CloudAiProvider.CUSTOM_OPENAI.isOpenAiCompatible)

        assertFalse(CloudAiProvider.CUSTOM_OPENAI.requiresApiKey)
        assertTrue(CloudAiProvider.GEMINI.requiresApiKey)
        assertTrue(CloudAiProvider.OPENCODE_ZEN.requiresApiKey)
        assertTrue(CloudAiProvider.OPENROUTER.requiresApiKey)
        assertTrue(CloudAiProvider.NVIDIA_NIM.requiresApiKey)
        assertTrue(CloudAiProvider.GROQ.requiresApiKey)
        assertTrue(CloudAiProvider.DEEPSEEK_DIRECT.requiresApiKey)

        // v2.8.7 OPENCODE_ZEN metadata & presets
        val openCode = CloudAiProvider.OPENCODE_ZEN
        assertEquals("https://opencode.ai/zen/v1", openCode.defaultBaseUrl)
        assertEquals("deepseek-v4.1-flash-free", openCode.defaultModel)
        val openCodeModelIds = openCode.freeModels.map { it.id }
        assertTrue(openCodeModelIds.contains("deepseek-v4.1-flash-free"))
        assertTrue(openCodeModelIds.contains("big-pickle"))
        assertTrue(openCodeModelIds.contains("mimo-v2.6-flash-free"))
        assertTrue(openCodeModelIds.contains("nemotron-3-ultra-free"))

        // v2.8.7 GEMINI includes gemini-4-hydrogen
        assertTrue(
            "GEMINI freeModels must include gemini-4-hydrogen",
            CloudAiProvider.GEMINI.freeModels.any { it.id == "gemini-4-hydrogen" }
        )
    }

    @Test
    fun cloudAiProvider_fromStoredName_resolvesKnownAndFallsBackToGemini() {
        for (provider in CloudAiProvider.entries) {
            assertEquals(provider, CloudAiProvider.fromStoredName(provider.name))
        }

        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName(null))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName(""))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName("   "))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName("NON_EXISTENT_PROVIDER"))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName("groq"))
    }

    @Test
    fun appSettings_effectiveCloudBaseUrl_usesTrimmedOverrideOrProviderDefault() {
        val defaultGroq = AppSettings(cloudProvider = CloudAiProvider.GROQ, cloudBaseUrl = "")
        assertEquals(CloudAiProvider.GROQ.defaultBaseUrl, defaultGroq.effectiveCloudBaseUrl)

        val whitespaceOverride = AppSettings(cloudProvider = CloudAiProvider.OPENROUTER, cloudBaseUrl = "   \t ")
        assertEquals(CloudAiProvider.OPENROUTER.defaultBaseUrl, whitespaceOverride.effectiveCloudBaseUrl)

        val customOverride = AppSettings(
            cloudProvider = CloudAiProvider.CUSTOM_OPENAI,
            cloudBaseUrl = "  http://192.168.1.50:11434/v1  "
        )
        assertEquals("http://192.168.1.50:11434/v1", customOverride.effectiveCloudBaseUrl)
    }

    @Test
    fun appSettings_hasCloudConfig_requiresKeyExceptForCustomOpenAi() {
        val keyedProviders = CloudAiProvider.entries.filter { it != CloudAiProvider.CUSTOM_OPENAI }
        for (provider in keyedProviders) {
            assertFalse(
                "${provider.name} should require API key when blank",
                AppSettings(cloudProvider = provider, geminiApiKey = "").hasCloudConfig
            )
            assertFalse(
                "${provider.name} should require API key when whitespace",
                AppSettings(cloudProvider = provider, geminiApiKey = "   ").hasCloudConfig
            )
            assertTrue(
                "${provider.name} should be configured when key is present",
                AppSettings(cloudProvider = provider, geminiApiKey = "sk-test-123").hasCloudConfig
            )
        }

        assertTrue(
            "CUSTOM_OPENAI should not require an API key",
            AppSettings(cloudProvider = CloudAiProvider.CUSTOM_OPENAI, geminiApiKey = "").hasCloudConfig
        )
        assertTrue(
            "CUSTOM_OPENAI should remain configured with whitespace key",
            AppSettings(cloudProvider = CloudAiProvider.CUSTOM_OPENAI, geminiApiKey = "   ").hasCloudConfig
        )
    }

    // =========================================================================
    // 2. WebSearchParser.parseDuckDuckGoHtml
    // =========================================================================

    @Test
    fun parseDuckDuckGoHtml_parsesStandardResultsAndUnwrapsUddgRedirects() {
        val html = """
            <div class="results">
              <div class="result">
                <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fnews%3Fid%3D42%26lang%3Den&amp;rut=abc">
                  Breaking <b>News</b> &amp; Updates
                </a>
                <a class="result__snippet" href="#">Latest updates &mdash; &quot;today&apos;s&quot; summary &amp; highlights&#8230;</a>
              </div>
              <div class="result">
                <a rel="nofollow" class="result__a" href="/l/?kh=-1&amp;uddg=https%3A%2F%2Fdocs.kotlinlang.org%2Fcoroutines">
                  Kotlin Coroutines
                </a>
                <div class="result__snippet">Structured concurrency with <b>Kotlin</b> &lt;2.0&gt; &amp;amp; flows.</div>
              </div>
              <div class="result">
                <a class="result__a" href="https://direct.example.org/page">Direct Link</a>
                <span class="result__snippet">Direct snippet with hex &#x2019; and numeric &#39; quotes.</span>
              </div>
            </div>
        """.trimIndent()

        val results = WebSearchParser.parseDuckDuckGoHtml(html, maxResults = 5)
        assertEquals(3, results.size)

        assertEquals("Breaking News & Updates", results[0].title)
        assertEquals("https://example.com/news?id=42&lang=en", results[0].url)
        assertEquals("Latest updates — \"today's\" summary & highlights…", results[0].snippet)

        assertEquals("Kotlin Coroutines", results[1].title)
        assertEquals("https://docs.kotlinlang.org/coroutines", results[1].url)
        assertEquals("Structured concurrency with Kotlin <2.0> &amp; flows.", results[1].snippet)

        assertEquals("Direct Link", results[2].title)
        assertEquals("https://direct.example.org/page", results[2].url)
        assertEquals("Direct snippet with hex \u2019 and numeric ' quotes.", results[2].snippet)
    }

    @Test
    fun parseDuckDuckGoHtml_enforcesMaxResultsDeduplicatesAndRejectsUnsafeSchemes() {
        val html = """
            <div class="result">
              <a class="result__a" href="//duckduckgo.com/l/?uddg=javascript%3Aalert(1)">XSS Attempt</a>
              <div class="result__snippet">Should be skipped because scheme is javascript.</div>
            </div>
            <div class="result">
              <a class="result__a" href="file:///etc/passwd">Local File</a>
              <div class="result__snippet">Should be skipped because scheme is file.</div>
            </div>
            <div class="result">
              <a class="result__a" href="https://example.com/1">First Valid</a>
              <div class="result__snippet">Snippet one.</div>
            </div>
            <div class="result">
              <a class="result__a" href="https://example.com/1">Duplicate URL</a>
              <div class="result__snippet">Duplicate should be deduplicated.</div>
            </div>
            <div class="result">
              <a class="result__a" href="//protocol-relative.example.com/2">Second Valid</a>
              <div class="result__snippet">Snippet two.</div>
            </div>
            <div class="result">
              <a class="result__a" href="https://example.com/3">Third Valid</a>
              <div class="result__snippet">Snippet three should be capped out.</div>
            </div>
        """.trimIndent()

        val capped = WebSearchParser.parseDuckDuckGoHtml(html, maxResults = 2)
        assertEquals(2, capped.size)
        assertEquals("https://example.com/1", capped[0].url)
        assertEquals("https://protocol-relative.example.com/2", capped[1].url)

        assertTrue(WebSearchParser.parseDuckDuckGoHtml(html, maxResults = 0).isEmpty())
        assertTrue(WebSearchParser.parseDuckDuckGoHtml(html, maxResults = -3).isEmpty())
    }

    @Test
    fun parseDuckDuckGoHtml_handlesEmptyBlankAndMalformedHtmlSafely() {
        assertTrue(WebSearchParser.parseDuckDuckGoHtml("").isEmpty())
        assertTrue(WebSearchParser.parseDuckDuckGoHtml("   \n\t  ").isEmpty())
        assertTrue(WebSearchParser.parseDuckDuckGoHtml("<html><body>No results found</body></html>").isEmpty())
        assertTrue(WebSearchParser.parseDuckDuckGoHtml("<a class=\"result__a\" href=\"https://a.com\">Unclosed").isEmpty())
        assertTrue(
            WebSearchParser.parseDuckDuckGoHtml(
                """<a class="result__a" href="https://a.com">Title Without Snippet</a>"""
            ).isEmpty()
        )
    }

    // =========================================================================
    // 3. WebSearchParser.parseWikipediaSearchJson
    // =========================================================================

    @Test
    fun parseWikipediaSearchJson_stripsHighlightTagsAndBuildsCanonicalUrls() {
        val json = """
            {
              "query": {
                "search": [
                  {
                    "title": "President of the United States",
                    "snippet": "The <span class=\"searchmatch\">president</span> of the <span class=\"searchmatch\">United States</span> &amp; head of state."
                  },
                  {
                    "title": "AC/DC",
                    "snippet": "Australian rock band formed in <b>1973</b> &ndash; Sydney."
                  },
                  {
                    "title": "Blank Snippet Entry",
                    "snippet": "   "
                  },
                  {
                    "title": "Third Valid",
                    "snippet": "Should be excluded by maxResults=2."
                  }
                ]
              }
            }
        """.trimIndent()

        val results = WebSearchParser.parseWikipediaSearchJson(json, maxResults = 2)
        assertEquals(2, results.size)

        assertEquals("President of the United States", results[0].title)
        assertEquals("The president of the United States & head of state.", results[0].snippet)
        assertEquals("https://en.wikipedia.org/wiki/President_of_the_United_States", results[0].url)

        assertEquals("AC/DC", results[1].title)
        assertEquals("Australian rock band formed in 1973 – Sydney.", results[1].snippet)
        assertEquals("https://en.wikipedia.org/wiki/AC/DC", results[1].url)
    }

    @Test
    fun parseWikipediaSearchJson_handlesMalformedAndEmptyJsonSafely() {
        assertTrue(WebSearchParser.parseWikipediaSearchJson("").isEmpty())
        assertTrue(WebSearchParser.parseWikipediaSearchJson("   ").isEmpty())
        assertTrue(WebSearchParser.parseWikipediaSearchJson("{not valid json").isEmpty())
        assertTrue(WebSearchParser.parseWikipediaSearchJson("[]").isEmpty())
        assertTrue(WebSearchParser.parseWikipediaSearchJson("{}").isEmpty())
        assertTrue(WebSearchParser.parseWikipediaSearchJson("""{"query":{}}""").isEmpty())
        assertTrue(
            WebSearchParser.parseWikipediaSearchJson(
                """{"query":{"search":[{"title":"A","snippet":"B"}]}}""",
                maxResults = 0
            ).isEmpty()
        )
    }

    // =========================================================================
    // 4. WebSearchContextBuilder
    // =========================================================================

    @Test
    fun webSearchContextBuilder_shouldSearchWeb_filtersBlankAndNoteInternalQuickActions() {
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(""))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("   \n\t "))

        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.SUMMARIZE.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("  ${AiQuickAction.SUMMARIZE.instruction}  "))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.CLEAN_HANDWRITING.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.ACTION_ITEMS.instruction))

        assertTrue(WebSearchContextBuilder.shouldSearchWeb("Who is the current US president?"))
        assertTrue(WebSearchContextBuilder.shouldSearchWeb("Latest Android SDK release version"))
        assertTrue(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.EXPLAIN.instruction))
    }

    @Test
    fun webSearchContextBuilder_buildGroundedPrompt_includesDateAndNumberedResults() {
        val sampleResults = listOf(
            WebSearchResult("Source One", "Fact A from web.", "https://one.example.com"),
            WebSearchResult("Source Two", "Fact B from web.", "https://two.example.com")
        )

        val prompt = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "Who is the current US president?",
            results = sampleResults,
            currentDateIso = "2026-12-12"
        )

        assertTrue(prompt.contains("Current Date: 2026-12-12"))
        assertTrue(prompt.contains("[1] Source One: Fact A from web."))
        assertTrue(prompt.contains("[2] Source Two: Fact B from web."))
        assertTrue(prompt.contains("User Question: Who is the current US president?"))

        val dateIdx = prompt.indexOf("Current Date:")
        val questionIdx = prompt.indexOf("User Question:")
        val resultsIdx = prompt.indexOf("Live Web Search Results")
        assertTrue("Current Date must appear before User Question", dateIdx in 0 until questionIdx)
        assertTrue("User Question must appear before Live Web Search Results", questionIdx in 0 until resultsIdx)

        // Empty results returns original prompt unchanged
        assertEquals(
            "Keep my prompt as is",
            WebSearchContextBuilder.buildGroundedPrompt("Keep my prompt as is", emptyList(), "2026-12-12")
        )
    }

    @Test
    fun webSearchContextBuilder_buildGroundedPrompt_capsSnippetsAt180CharsAndPlacesQuestionBeforeResults() {
        val longSnippet1 = "A".repeat(320)
        val longSnippet2 = "B".repeat(250)
        val results = listOf(
            WebSearchResult("Alpha", longSnippet1, "https://alpha.example.com"),
            WebSearchResult("Beta", longSnippet2, "https://beta.example.com")
        )

        val prompt = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "what day is today",
            results = results,
            currentDateIso = "Sunday, December 13, 2026"
        )

        val dateIdx = prompt.indexOf("Current Date: Sunday, December 13, 2026")
        val questionIdx = prompt.indexOf("User Question: what day is today")
        val resultsIdx = prompt.indexOf("Live Web Search Results")
        assertTrue("Current Date must appear first", dateIdx == 0)
        assertTrue("User Question must precede Live Web Search Results", questionIdx in (dateIdx + 1) until resultsIdx)

        assertTrue(prompt.contains("[1] Alpha: ${"A".repeat(180)}"))
        assertFalse("Snippet 1 must be capped at 180 chars", prompt.contains("A".repeat(181)))
        assertTrue(prompt.contains("[2] Beta: ${"B".repeat(180)}"))
        assertFalse("Snippet 2 must be capped at 180 chars", prompt.contains("B".repeat(181)))
    }

    @Test
    fun webSearchContextBuilder_buildDateAnchoredPrompt_formatsCleanlyAndHandlesBlankInputs() {
        val anchored = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "  what day is today  ",
            currentDateFull = "  Sunday, December 13, 2026  "
        )
        assertEquals(
            "Current Date: Sunday, December 13, 2026\nUser Question: what day is today",
            anchored
        )

        assertEquals(
            "   ",
            WebSearchContextBuilder.buildDateAnchoredPrompt("   ", "Sunday, December 13, 2026")
        )
        assertEquals(
            "what day is today",
            WebSearchContextBuilder.buildDateAnchoredPrompt("  what day is today  ", "   ")
        )
    }

    @Test
    fun localLlmPromptFormatter_buildCompactPrompt_preservesQuestionInLongGroundedPromptAndUsesHelpfulPreamble() {
        val fourLongDdgResults = (1..4).map { idx ->
            WebSearchResult(
                title = "DuckDuckGo Result $idx About Current Calendar Date",
                snippet = "Detailed web snippet number $idx " + "content ".repeat(45),
                url = "https://example.com/result-$idx"
            )
        }
        val groundedPrompt = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "what day is today",
            results = fourLongDdgResults,
            currentDateIso = "Sunday, December 13, 2026"
        )

        for (contextTokens in listOf(1280, 2048, 4096)) {
            val compact = LocalLlmPromptFormatter.buildCompactPrompt(
                noteTitle = "Daily Journal",
                noteBody = "Quick note",
                userPrompt = groundedPrompt,
                contextTokens = contextTokens
            )

            assertTrue(
                "Question 'what day is today' must never be truncated at contextTokens=$contextTokens",
                compact.contains("what day is today")
            )
            assertTrue(
                "Current Date must be preserved at contextTokens=$contextTokens",
                compact.contains("Current Date: Sunday, December 13, 2026")
            )
            assertTrue(
                "Grounded prompt must use helpful date/web-search preamble",
                compact.contains("You are a helpful AI assistant in IdeaNotes Pro.") &&
                    compact.contains("Current Date and Live Web Search Results")
            )
            assertFalse(
                "Grounded prompt must not use 'offline note assistant' preamble",
                compact.contains("offline note assistant")
            )
        }

        // Date-anchored prompt without web results also uses the helpful preamble
        val dateAnchored = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "what day is today",
            currentDateFull = "Sunday, December 13, 2026"
        )
        val compactDateAnchored = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Journal",
            noteBody = "Quick note",
            userPrompt = dateAnchored,
            contextTokens = 1280
        )
        assertTrue(compactDateAnchored.contains("what day is today"))
        assertTrue(compactDateAnchored.contains("You are a helpful AI assistant in IdeaNotes Pro."))
        assertFalse(compactDateAnchored.contains("offline note assistant"))

        // Plain non-grounded note prompt still uses offline note assistant preamble
        val plainCompact = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Journal",
            noteBody = "Quick note",
            userPrompt = "Summarize this note.",
            contextTokens = 1280
        )
        assertTrue(plainCompact.contains("offline note assistant"))
    }

    @Test
    fun webSearchContextBuilder_appendSourcesFooter_appendsOnceAndDoesNotDuplicate() {
        val results = listOf(
            WebSearchResult("Reuters", "News snippet", "https://reuters.com/story"),
            WebSearchResult("", "Fallback label", "https://example.org/doc"),
            WebSearchResult("No URL", "Ignored", "   ")
        )

        val withSources = WebSearchContextBuilder.appendSourcesFooter("Here is the answer.", results)
        assertEquals(
            "Here is the answer.\n\nSources:\n- Reuters (https://reuters.com/story)\n- https://example.org/doc (https://example.org/doc)",
            withSources
        )

        // Calling again must not duplicate Sources:
        val secondPass = WebSearchContextBuilder.appendSourcesFooter(withSources, results)
        assertEquals(withSources, secondPass)

        // Already starting with Sources:\n must not duplicate
        val startsWithSources = "Sources:\n- Existing (https://existing.example.com)"
        assertEquals(startsWithSources, WebSearchContextBuilder.appendSourcesFooter(startsWithSources, results))

        // Blank answer or empty valid URLs returns original answer
        assertEquals("   ", WebSearchContextBuilder.appendSourcesFooter("   ", results))
        assertEquals(
            "Answer",
            WebSearchContextBuilder.appendSourcesFooter("Answer", listOf(WebSearchResult("Title", "Snippet", "")))
        )
    }

    // =========================================================================
    // 5. OpenAiPromptBuilder
    // =========================================================================

    @Test
    fun openAiPromptBuilder_resolveChatCompletionsUrl_normalizesAndRejectsUnsafeSchemes() {
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("https://api.groq.com/openai/v1")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("  https://api.groq.com/openai/v1///  ")
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("http://localhost:11434/v1/")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("https://openrouter.ai/api/v1/chat/completions")
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("https://openrouter.ai/api/v1/chat/completions/")
        )

        val invalidUrls = listOf(
            "",
            "   ",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "ftp://example.com/v1",
            "api.openai.com/v1"
        )
        for (badUrl in invalidUrls) {
            try {
                OpenAiPromptBuilder.resolveChatCompletionsUrl(badUrl)
                fail("Expected IllegalArgumentException for invalid base URL: '$badUrl'")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun openAiPromptBuilder_buildRequestPayloadJson_producesValidOpenAiChatPayload() {
        val raw = OpenAiPromptBuilder.buildRequestPayloadJson(
            model = "  deepseek/deepseek-r1:free  ",
            noteTitle = "Meeting Notes",
            noteBody = "Discuss Q4 roadmap",
            userPrompt = "List key milestones"
        )

        val root = JSONObject(raw)
        assertEquals("deepseek/deepseek-r1:free", root.getString("model"))
        assertEquals(0.4, root.getDouble("temperature"), 0.0001)

        val messages = root.getJSONArray("messages")
        assertEquals(2, messages.length())

        val systemMsg = messages.getJSONObject(0)
        assertEquals("system", systemMsg.getString("role"))
        assertTrue(systemMsg.getString("content").contains("IdeaNotes Pro"))

        val userMsg = messages.getJSONObject(1)
        assertEquals("user", userMsg.getString("role"))
        val userContent = userMsg.getString("content")
        assertTrue(userContent.contains("Note Title: Meeting Notes"))
        assertTrue(userContent.contains("Discuss Q4 roadmap"))
        assertTrue(userContent.contains("User Request: List key milestones"))

        // Blank title/body fallback
        val emptyNoteJson = JSONObject(
            OpenAiPromptBuilder.buildRequestPayloadJson(
                model = "openrouter/free",
                noteTitle = "  ",
                noteBody = "",
                userPrompt = "Hello"
            )
        )
        val fallbackContent = emptyNoteJson.getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue(fallbackContent.contains("Note Title: (Untitled)"))
        assertTrue(fallbackContent.contains("(Empty note)"))
    }

    // =========================================================================
    // 6. OpenAiResponseParser
    // =========================================================================

    @Test
    fun openAiResponseParser_extractsContentAndStripsDeepSeekThinkBlocks() {
        val standardJson = """
            {
              "choices": [
                { "message": { "role": "assistant", "content": "  Clean answer here.  " } }
              ]
            }
        """.trimIndent()
        assertEquals("Clean answer here.", OpenAiResponseParser.parseChatCompletionResponse(standardJson).getOrThrow())

        val deepSeekJson = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "<think>\nStep 1: analyze note.\nStep 2: verify dates.\n</think>\n\nFinal concise answer."
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("Final concise answer.", OpenAiResponseParser.parseChatCompletionResponse(deepSeekJson).getOrThrow())

        val upperCaseThinkJson = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "<THINK>Internal chain of thought</THINK>Visible result."
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("Visible result.", OpenAiResponseParser.parseChatCompletionResponse(upperCaseThinkJson).getOrThrow())
    }

    @Test
    fun openAiResponseParser_keepsTextIfResponseContainsOnlyThinkingTags() {
        val onlyThinkJson = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "<think>Only internal reasoning was returned.</think>"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = OpenAiResponseParser.parseChatCompletionResponse(onlyThinkJson).getOrThrow()
        assertEquals("<think>Only internal reasoning was returned.</think>", parsed)
    }

    @Test
    fun openAiResponseParser_failsOnEmptyOrMalformedResponses() {
        assertTrue(OpenAiResponseParser.parseChatCompletionResponse("").isFailure)
        assertTrue(OpenAiResponseParser.parseChatCompletionResponse("{bad json").isFailure)
        assertTrue(OpenAiResponseParser.parseChatCompletionResponse("""{"choices":[]}""").isFailure)
        assertTrue(
            OpenAiResponseParser.parseChatCompletionResponse(
                """{"choices":[{"message":{"content":"   "}}]}"""
            ).isFailure
        )
    }

    @Test
    fun openAiResponseParser_formatsHttp401_403_404_429AndGenericErrorsCleanly() {
        val err401 = OpenAiResponseParser.parseApiErrorMessage("OpenRouter", 401, """{"error":{"message":"Invalid auth"}}""")
        assertTrue(err401.contains("OpenRouter"))
        assertTrue(err401.contains("401"))
        assertTrue(err401.contains("API key", ignoreCase = true))

        val err403 = OpenAiResponseParser.parseApiErrorMessage("NVIDIA NIM", 403, "")
        assertTrue(err403.contains("NVIDIA NIM"))
        assertTrue(err403.contains("403"))
        assertTrue(err403.contains("unauthorized", ignoreCase = true))

        val err404WithMsg = OpenAiResponseParser.parseApiErrorMessage("Groq", 404, """{"error":{"message":"model_not_found"}}""")
        assertTrue(err404WithMsg.contains("Groq"))
        assertTrue(err404WithMsg.contains("404"))
        assertTrue(err404WithMsg.contains("model_not_found"))

        val err404NoMsg = OpenAiResponseParser.parseApiErrorMessage("Custom / Ollama", 404, "not json")
        assertTrue(err404NoMsg.contains("Custom / Ollama"))
        assertTrue(err404NoMsg.contains("404"))
        assertTrue(err404NoMsg.contains("base URL", ignoreCase = true))

        val err429 = OpenAiResponseParser.parseApiErrorMessage("Groq", 429, """{"error":{"message":"Too many requests"}}""")
        assertTrue(err429.contains("Groq"))
        assertTrue(err429.contains("429"))
        assertTrue(err429.contains("rate limit", ignoreCase = true))

        val err500 = OpenAiResponseParser.parseApiErrorMessage("DeepSeek Direct", 500, """{"message":"Upstream timeout"}""")
        assertTrue(err500.contains("DeepSeek Direct"))
        assertTrue(err500.contains("500"))
        assertTrue(err500.contains("Upstream timeout"))
    }

    // =========================================================================
    // 7. GeminiPromptBuilder, GeminiResponseParser & CloudAiDispatcher
    // =========================================================================

    @Test
    fun geminiPromptBuilder_togglesGoogleSearchToolsArrayProperly() {
        val withSearchRaw = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Research",
            noteBody = "Check current rates",
            userPrompt = "What is the latest Fed rate?",
            enableGoogleSearch = true
        )
        val withSearch = JSONObject(withSearchRaw)
        assertTrue(withSearch.has("tools"))
        val tools = withSearch.getJSONArray("tools")
        assertEquals(1, tools.length())
        val googleSearchObj = tools.getJSONObject(0).optJSONObject("google_search")
        assertNotNull("Expected tools[0].google_search object", googleSearchObj)
        assertEquals(0, googleSearchObj!!.length())

        val withoutSearchRaw = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Research",
            noteBody = "Check current rates",
            userPrompt = "Summarize this note",
            enableGoogleSearch = false
        )
        val withoutSearch = JSONObject(withoutSearchRaw)
        assertFalse("tools must be omitted when enableGoogleSearch = false", withoutSearch.has("tools"))

        val defaultRaw = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Research",
            noteBody = "Body",
            userPrompt = "Prompt"
        )
        assertFalse("tools must be omitted by default", JSONObject(defaultRaw).has("tools"))
    }

    @Test
    fun geminiResponseParser_appendsSourcesWhenGroundingChunksExistAndLeavesNonGroundedUntouched() {
        val groundedJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Current answer line 1." },
                      { "text": "Current answer line 2." }
                    ]
                  },
                  "groundingMetadata": {
                    "groundingChunks": [
                      { "web": { "uri": "https://apnews.com/article/1", "title": "AP News" } },
                      { "web": { "uri": "https://apnews.com/article/1", "title": "AP News Duplicate" } },
                      { "web": { "uri": "https://whitehouse.gov" } },
                      { "web": { "uri": "   ", "title": "Blank URI" } }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val grounded = GeminiResponseParser.parseGenerateContentResponse(groundedJson).getOrThrow()
        assertEquals(
            "Current answer line 1.\nCurrent answer line 2.\n\nSources:\n- AP News (https://apnews.com/article/1)\n- https://whitehouse.gov (https://whitehouse.gov)",
            grounded
        )

        val nonGroundedJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Plain non-grounded answer." }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val nonGrounded = GeminiResponseParser.parseGenerateContentResponse(nonGroundedJson).getOrThrow()
        assertEquals("Plain non-grounded answer.", nonGrounded)
        assertFalse(nonGrounded.contains("Sources:"))
    }

    @Test
    fun geminiResponseParser_handlesBlockedAndEmptyResponses() {
        val blockedJson = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        val blockedResult = GeminiResponseParser.parseGenerateContentResponse(blockedJson)
        assertTrue(blockedResult.isFailure)
        assertTrue(blockedResult.exceptionOrNull()?.message.orEmpty().contains("SAFETY"))

        val emptyPartsWithReason = """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[]}}]}"""
        val maxTokensResult = GeminiResponseParser.parseGenerateContentResponse(emptyPartsWithReason)
        assertTrue(maxTokensResult.isFailure)
        assertTrue(maxTokensResult.exceptionOrNull()?.message.orEmpty().contains("MAX_TOKENS"))

        assertTrue(GeminiResponseParser.parseGenerateContentResponse("").isFailure)
        assertTrue(GeminiResponseParser.parseGenerateContentResponse("""{"candidates":[]}""").isFailure)
    }

    @Test
    fun cloudAiDispatcher_routesGeminiToGeminiClientAndOthersToOpenAiClient() = runTest {
        var activeProvider = CloudAiProvider.GEMINI
        val fakeGemini = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String) =
                Result.success("gemini:$userPrompt")
        }
        val fakeOpenAi = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String) =
                Result.success("openai:$userPrompt")
        }

        val dispatcher = CloudAiDispatcher(
            providerProvider = { activeProvider },
            geminiClient = fakeGemini,
            openAiClient = fakeOpenAi
        )

        assertEquals("gemini:hi", dispatcher.askAboutNote("T", "B", "hi").getOrThrow())

        for (provider in CloudAiProvider.entries.filter { it != CloudAiProvider.GEMINI }) {
            activeProvider = provider
            assertEquals("openai:hi", dispatcher.askAboutNote("T", "B", "hi").getOrThrow())
        }
    }

    @Test
    fun routingAiAssistantClient_cloudModeWithoutApiKeyFailsWithMissingApiKeyExceptionInsteadOfSilentLocalFallback() = runTest {
        var localAskCalls = 0
        var localPolishCalls = 0
        var cloudCalls = 0

        val fakeLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                localAskCalls++
                return Result.success("local-fallback")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                localPolishCalls++
                return Result.success("local-polish")
            }
        }
        val fakeCloud = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                cloudCalls++
                return Result.success("cloud-answer")
            }
        }

        val router = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            cloudProviderNameProvider = { CloudAiProvider.OPENCODE_ZEN.displayName }
        )

        val askResult = router.askAboutNote("Title", "Body", "what day is today")
        assertTrue("Cloud mode with missing key must fail", askResult.isFailure)
        val askErr = askResult.exceptionOrNull()
        assertTrue("Expected MissingApiKeyException, got $askErr", askErr is MissingApiKeyException)
        assertTrue(askErr?.message.orEmpty().contains("OpenCode Zen"))

        val polishResult = router.polishHandwriting("Helo wrld", isMarkdownTable = false)
        assertTrue("Cloud mode polish with missing key must fail", polishResult.isFailure)
        val polishErr = polishResult.exceptionOrNull()
        assertTrue("Expected MissingApiKeyException, got $polishErr", polishErr is MissingApiKeyException)
        assertTrue(polishErr?.message.orEmpty().contains("OpenCode Zen"))

        assertEquals("Must not silently fall back to localClient for askAboutNote", 0, localAskCalls)
        assertEquals("Must not silently fall back to localClient for polishHandwriting", 0, localPolishCalls)
        assertEquals(0, cloudCalls)
    }

    // =========================================================================
    // 8. v2.8.8 Defaults, Gemini Fallback/Retry & 429 Error Parsing
    // =========================================================================

    private data class RecordedHttpCall(
        val url: String,
        val body: String
    )

    private fun buildMockGeminiHttpClient(
        responses: ArrayDeque<Pair<Int, String>>,
        recordedCalls: MutableList<RecordedHttpCall>
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val bodyBuffer = Buffer()
            request.body?.writeTo(bodyBuffer)
            recordedCalls += RecordedHttpCall(
                url = request.url.toString(),
                body = bodyBuffer.readUtf8()
            )
            val (code, rawBody) = responses.removeFirstOrNull()
                ?: error("Unexpected HTTP call #${recordedCalls.size} to ${request.url}")
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(rawBody.toResponseBody("application/json".toMediaType()))
                .build()
        }
        .build()

    private fun geminiSuccessJson(text: String): String =
        """{"candidates":[{"content":{"parts":[{"text":"$text"}]},"finishReason":"STOP"}]}"""

    @Test
    fun v288_aiBackendModeAndAppSettings_defaultToGeminiCloudAndFlashLite() {
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(null))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(""))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("UNKNOWN_MODE"))
        assertEquals(AiBackendMode.LOCAL_ON_DEVICE, AiBackendMode.fromStoredName("LOCAL_ON_DEVICE"))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("GEMINI_CLOUD"))

        val defaults = AppSettings()
        assertEquals(AiBackendMode.GEMINI_CLOUD, defaults.aiBackendMode)
        assertEquals("gemini-3.5-flash-lite", defaults.preferredModel)
        assertEquals(CloudAiProvider.GEMINI, defaults.cloudProvider)
    }

    @Test
    fun v288_geminiDefaultModelAndFreeModelsCatalog_matchExpectedPresets() {
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", CloudAiProvider.GEMINI.defaultModel)

        val expectedGeminiModels = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash",
            "gemini-4-hydrogen",
            "gemini-4-neon",
            "gemini-2.5-flash"
        )
        val actualIds = CloudAiProvider.GEMINI.freeModels.map { it.id }
        for (modelId in expectedGeminiModels) {
            assertTrue("CloudAiProvider.GEMINI.freeModels must include $modelId", modelId in actualIds)
        }
        assertEquals(expectedGeminiModels, actualIds)
        assertEquals(actualIds, AppSettingsStore.AVAILABLE_MODELS)
        assertEquals(
            listOf(
                "gemini-3.5-flash-lite",
                "gemini-3.6-flash",
                "gemini-3.8-flash",
                "gemini-2.5-flash"
            ),
            GeminiAssistantClient.FREE_TIER_FALLBACK_MODELS
        )
    }

    @Test
    fun v288_geminiClient_retriesSameModelNonGroundedOn429WhenGoogleSearchEnabled() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                429 to """{"error":{"message":"Quota exceeded for search grounding"}}""",
                200 to geminiSuccessJson("Succeeded without grounding")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { true }
        )

        val result = client.askAboutNote("Title", "Body", "What is new today?")
        assertTrue("Expected retry without grounding to succeed, got $result", result.isSuccess)
        assertEquals("Succeeded without grounding", result.getOrThrow())
        assertEquals(2, calls.size)

        assertTrue(calls[0].url.contains("/models/gemini-3.8-flash:generateContent?key=test-gemini-key"))
        assertTrue("First call must include google_search tools", JSONObject(calls[0].body).has("tools"))

        assertTrue(calls[1].url.contains("/models/gemini-3.8-flash:generateContent?key=test-gemini-key"))
        assertFalse("Second call must omit tools when retrying non-grounded", JSONObject(calls[1].body).has("tools"))
    }

    @Test
    fun v288_geminiClient_retriesSameModelNonGroundedOn403WhenGoogleSearchEnabled() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                403 to """{"error":{"message":"Search grounding forbidden on this tier"}}""",
                200 to geminiSuccessJson("Succeeded after 403 non-grounded retry")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.6-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { true }
        )

        val result = client.askAboutNote("Title", "Body", "Latest news")
        assertTrue(result.isSuccess)
        assertEquals("Succeeded after 403 non-grounded retry", result.getOrThrow())
        assertEquals(2, calls.size)

        assertTrue(calls[0].url.contains("/models/gemini-3.6-flash:generateContent?key=test-gemini-key"))
        assertTrue(JSONObject(calls[0].body).has("tools"))
        assertTrue(calls[1].url.contains("/models/gemini-3.6-flash:generateContent?key=test-gemini-key"))
        assertFalse(JSONObject(calls[1].body).has("tools"))
    }

    @Test
    fun v288_geminiClient_fallsBackAcrossFreeTierModelsOn429SkippingPrimaryModel() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                429 to """{"error":{"message":"gemini-3.8-flash quota exceeded"}}""",
                429 to """{"error":{"message":"gemini-3.5-flash-lite quota exceeded"}}""",
                429 to """{"error":{"message":"gemini-3.6-flash quota exceeded"}}""",
                200 to geminiSuccessJson("Answered by gemini-2.5-flash")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { false }
        )

        val result = client.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result.isSuccess)
        assertEquals("Answered by gemini-2.5-flash", result.getOrThrow())

        val requestedModels = calls.map { call ->
            Regex("/models/([^:]+):generateContent").find(call.url)!!.groupValues[1]
        }
        assertEquals(
            listOf(
                "gemini-3.8-flash",
                "gemini-3.5-flash-lite",
                "gemini-3.6-flash",
                "gemini-2.5-flash"
            ),
            requestedModels
        )
        assertTrue("All non-grounded primary and fallback calls must omit tools", calls.none { JSONObject(it.body).has("tools") })
    }

    @Test
    fun v288_geminiClient_fallsBackAcrossFreeTierModelsOn404AndReturnsFirst200() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                404 to """{"error":{"message":"Model not found"}}""",
                404 to """{"error":{"message":"Model not found"}}""",
                200 to geminiSuccessJson("Answered by gemini-3.6-flash")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { false }
        )

        val result = client.askAboutNote("Title", "Body", "Explain")
        assertTrue(result.isSuccess)
        assertEquals("Answered by gemini-3.6-flash", result.getOrThrow())

        val requestedModels = calls.map { call ->
            Regex("/models/([^:]+):generateContent").find(call.url)!!.groupValues[1]
        }
        assertEquals(
            listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.6-flash"),
            requestedModels
        )
    }

    @Test
    fun v288_geminiClient_grounded429RetriesSameModelThenFallsBackAcrossFreeTierModels() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                429 to """{"error":{"message":"Grounded 429"}}""",
                429 to """{"error":{"message":"Non-grounded 429 on primary"}}""",
                200 to geminiSuccessJson("Fallback flash-lite answer")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { true }
        )

        val result = client.askAboutNote("Title", "Body", "Latest headlines")
        assertTrue(result.isSuccess)
        assertEquals("Fallback flash-lite answer", result.getOrThrow())
        assertEquals(3, calls.size)

        val requestedModels = calls.map { call ->
            Regex("/models/([^:]+):generateContent").find(call.url)!!.groupValues[1]
        }
        assertEquals(
            listOf("gemini-3.8-flash", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
            requestedModels
        )
        assertTrue(JSONObject(calls[0].body).has("tools"))
        assertFalse(JSONObject(calls[1].body).has("tools"))
        assertFalse(JSONObject(calls[2].body).has("tools"))
    }

    @Test
    fun v288_geminiClient_stopsEarlyOn401Or403DuringFallbackWithoutCallingRemainingModels() = runTest {
        // Case 1: 401 during fallback stops immediately
        val calls401 = mutableListOf<RecordedHttpCall>()
        val responses401 = ArrayDeque(
            listOf(
                429 to """{"error":{"message":"Rate limited on primary"}}""",
                401 to """{"error":{"message":"Unauthorized key"}}"""
            )
        )
        val client401 = GeminiAssistantClient(
            apiKeyProvider = { "bad-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses401, calls401),
            webSearchEnabledProvider = { false }
        )

        val result401 = client401.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result401.isFailure)
        assertEquals(2, calls401.size)
        assertTrue(calls401[0].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(calls401[1].url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertTrue(result401.exceptionOrNull()?.message.orEmpty().contains("401"))
        assertTrue(result401.exceptionOrNull()?.message.orEmpty().contains("API key", ignoreCase = true))

        // Case 2: 403 during fallback stops immediately
        val calls403 = mutableListOf<RecordedHttpCall>()
        val responses403 = ArrayDeque(
            listOf(
                404 to """{"error":{"message":"Primary model missing"}}""",
                403 to """{"error":{"message":"Forbidden"}}"""
            )
        )
        val client403 = GeminiAssistantClient(
            apiKeyProvider = { "revoked-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses403, calls403),
            webSearchEnabledProvider = { false }
        )

        val result403 = client403.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result403.isFailure)
        assertEquals(2, calls403.size)
        assertTrue(calls403[0].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(calls403[1].url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertTrue(result403.exceptionOrNull()?.message.orEmpty().contains("403"))
        assertTrue(result403.exceptionOrNull()?.message.orEmpty().contains("API key", ignoreCase = true))
    }

    @Test
    fun v288_responseParsers_429PreservesUpstreamMessageCappedAt240CharsAndFallsBackWhenBlank() {
        // Gemini 429: preserves short upstream message
        val geminiShort = GeminiResponseParser.parseApiErrorMessage(
            429,
            """{"error":{"message":"Quota exceeded for metric generate_content_free_tier_requests"}}"""
        )
        assertEquals(
            "Gemini rate limit exceeded (429): Quota exceeded for metric generate_content_free_tier_requests",
            geminiShort
        )

        // Gemini 429: caps upstream message at 240 chars and trims trailing spaces
        val longUpstream = "Quota limit detail: " + "a".repeat(218) + "  EXTRA_BEYOND_240_CHARS"
        val geminiCapped = GeminiResponseParser.parseApiErrorMessage(
            429,
            JSONObject().put("error", JSONObject().put("message", longUpstream)).toString()
        )
        val geminiPrefix = "Gemini rate limit exceeded (429): "
        assertTrue(geminiCapped.startsWith(geminiPrefix))
        val geminiDetail = geminiCapped.removePrefix(geminiPrefix)
        assertTrue("Gemini 429 detail must be <= 240 chars, was ${geminiDetail.length}", geminiDetail.length <= 240)
        assertEquals(longUpstream.take(240).trimEnd(), geminiDetail)
        assertFalse(geminiCapped.contains("EXTRA_BEYOND_240_CHARS"))

        // Gemini 429: falls back cleanly when blank or malformed
        val expectedGeminiFallback = "Gemini rate limit exceeded (429). Wait a moment and try again."
        assertEquals(expectedGeminiFallback, GeminiResponseParser.parseApiErrorMessage(429, ""))
        assertEquals(expectedGeminiFallback, GeminiResponseParser.parseApiErrorMessage(429, "{}"))
        assertEquals(
            expectedGeminiFallback,
            GeminiResponseParser.parseApiErrorMessage(429, """{"error":{"message":"   \t  "}}""")
        )

        // OpenAI 429: preserves short upstream message
        val openAiShort = OpenAiResponseParser.parseApiErrorMessage(
            "Groq",
            429,
            """{"error":{"message":"Requests per minute limit reached for qwen3.8"}}"""
        )
        assertEquals(
            "Groq rate limit exceeded (429): Requests per minute limit reached for qwen3.8",
            openAiShort
        )

        // OpenAI 429: caps upstream message at 240 chars and trims trailing spaces
        val openAiCapped = OpenAiResponseParser.parseApiErrorMessage(
            "OpenRouter",
            429,
            JSONObject().put("error", JSONObject().put("message", longUpstream)).toString()
        )
        val openAiPrefix = "OpenRouter rate limit exceeded (429): "
        assertTrue(openAiCapped.startsWith(openAiPrefix))
        val openAiDetail = openAiCapped.removePrefix(openAiPrefix)
        assertTrue("OpenAI 429 detail must be <= 240 chars, was ${openAiDetail.length}", openAiDetail.length <= 240)
        assertEquals(longUpstream.take(240).trimEnd(), openAiDetail)
        assertFalse(openAiCapped.contains("EXTRA_BEYOND_240_CHARS"))

        // OpenAI 429: falls back cleanly when blank or malformed
        val expectedOpenAiFallback = "NVIDIA NIM rate limit exceeded (429). Wait a moment and try again."
        assertEquals(expectedOpenAiFallback, OpenAiResponseParser.parseApiErrorMessage("NVIDIA NIM", 429, ""))
        assertEquals(expectedOpenAiFallback, OpenAiResponseParser.parseApiErrorMessage("NVIDIA NIM", 429, "{}"))
        assertEquals(
            expectedOpenAiFallback,
            OpenAiResponseParser.parseApiErrorMessage("NVIDIA NIM", 429, """{"error":{"message":"   "}}""")
        )
    }

    // =========================================================================
    // 9. v2.8.9 Latency Optimizations: Greeting Filter, ThinkingLevel & Cooldowns
    // =========================================================================

    @Test
    fun v289_webSearchContextBuilder_filtersConversationalGreetingsAndPreservesRealQueries() {
        val greetings = listOf("hi", "Hello!", "hey", "thanks.", "ok", "test")
        for (greeting in greetings) {
            assertTrue(
                "Expected '$greeting' to be detected as a conversational greeting",
                WebSearchContextBuilder.isConversationalGreeting(greeting)
            )
            assertFalse(
                "Expected shouldSearchWeb('$greeting') == false",
                WebSearchContextBuilder.shouldSearchWeb(greeting)
            )
        }

        // Date-anchored conversational greeting must also skip web search
        val dateAnchoredHi = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "hi",
            currentDateFull = "Sunday, December 13, 2026"
        )
        assertEquals("Current Date: Sunday, December 13, 2026\nUser Question: hi", dateAnchoredHi)
        assertFalse(
            "Date-anchored greeting must return shouldSearchWeb == false",
            WebSearchContextBuilder.shouldSearchWeb(dateAnchoredHi)
        )

        val dateAnchoredHello = "Current Date: Sunday, December 13, 2026\nUser Question: Hello!"
        assertFalse(
            "Date-anchored 'Hello!' must return shouldSearchWeb == false",
            WebSearchContextBuilder.shouldSearchWeb(dateAnchoredHello)
        )

        // Real web queries must still trigger web search
        val webQueries = listOf(
            "what day is today",
            "latest Snapdragon 8s Gen 4 specs"
        )
        for (query in webQueries) {
            assertFalse(
                "Expected '$query' NOT to be classified as a greeting",
                WebSearchContextBuilder.isConversationalGreeting(query)
            )
            assertTrue(
                "Expected shouldSearchWeb('$query') == true",
                WebSearchContextBuilder.shouldSearchWeb(query)
            )
            val anchoredQuery = WebSearchContextBuilder.buildDateAnchoredPrompt(
                userPrompt = query,
                currentDateFull = "Sunday, December 13, 2026"
            )
            assertTrue(
                "Expected date-anchored shouldSearchWeb('$query') == true",
                WebSearchContextBuilder.shouldSearchWeb(anchoredQuery)
            )
        }
    }

    @Test
    fun v289_geminiPromptBuilder_fastThinkingLevelAndPayloadGenerationConfig() {
        assertEquals("MINIMAL", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.5-flash-lite"))
        assertEquals("MINIMAL", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.6-flash"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.8-flash"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-4-hydrogen"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-4-neon"))
        assertNull(GeminiPromptBuilder.fastThinkingLevelForModel("gemini-2.5-flash"))

        val withMinimalRaw = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Quick Note",
            noteBody = "Body",
            userPrompt = "hi",
            enableGoogleSearch = false,
            thinkingLevel = "MINIMAL"
        )
        val withMinimal = JSONObject(withMinimalRaw)
        assertTrue("Expected generationConfig when thinkingLevel is provided", withMinimal.has("generationConfig"))
        val thinkingConfig = withMinimal.getJSONObject("generationConfig").optJSONObject("thinkingConfig")
        assertNotNull("Expected generationConfig.thinkingConfig", thinkingConfig)
        assertEquals("MINIMAL", thinkingConfig!!.getString("thinkingLevel"))

        val withNullRaw = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Quick Note",
            noteBody = "Body",
            userPrompt = "hi",
            enableGoogleSearch = false,
            thinkingLevel = null
        )
        val withNull = JSONObject(withNullRaw)
        assertFalse("generationConfig must be omitted when thinkingLevel is null", withNull.has("generationConfig"))
    }

    @Test
    fun v289_geminiClient_greetingSkipsGoogleSearchAndSendsMinimalThinkingOnFlashLite() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                200 to geminiSuccessJson("Hello! How can I help with your note?")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { true }
        )

        val result = client.askAboutNote("Title", "Body", "hi")
        assertTrue("Expected greeting fast-path to succeed, got $result", result.isSuccess)
        assertEquals("Hello! How can I help with your note?", result.getOrThrow())
        assertEquals("Greeting must complete in 1 single HTTP call", 1, calls.size)

        assertTrue(calls[0].url.contains("/models/gemini-3.5-flash-lite:generateContent?key=test-gemini-key"))
        val payload = JSONObject(calls[0].body)
        assertFalse("Greeting 'hi' must NOT attach tools / google_search", payload.has("tools"))
        assertEquals(
            "MINIMAL",
            payload.getJSONObject("generationConfig")
                .getJSONObject("thinkingConfig")
                .getString("thinkingLevel")
        )
    }

    @Test
    fun v289_geminiClient_retriesSameModelWithoutThinkingConfigOnHttp400UnsupportedThinking() = runTest {
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                400 to """{"error":{"message":"Invalid value at 'generation_config.thinking_config': thinking level is unsupported"}}""",
                200 to geminiSuccessJson("Succeeded without thinkingConfig")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { false }
        )

        val result = client.askAboutNote("Title", "Body", "Summarize this")
        assertTrue("Expected retry without thinkingConfig to succeed, got $result", result.isSuccess)
        assertEquals("Succeeded without thinkingConfig", result.getOrThrow())
        assertEquals(2, calls.size)

        assertTrue(calls[0].url.contains("/models/gemini-3.5-flash-lite:generateContent?key=test-gemini-key"))
        val firstPayload = JSONObject(calls[0].body)
        assertEquals(
            "MINIMAL",
            firstPayload.getJSONObject("generationConfig")
                .getJSONObject("thinkingConfig")
                .getString("thinkingLevel")
        )

        assertTrue(calls[1].url.contains("/models/gemini-3.5-flash-lite:generateContent?key=test-gemini-key"))
        val secondPayload = JSONObject(calls[1].body)
        assertFalse(
            "Retry after thinking 400 must omit generationConfig / thinkingConfig",
            secondPayload.has("generationConfig")
        )
    }

    @Test
    fun v289_geminiClient_skipsThrottledModelDuring10MinCooldownAndRetriesAfterExpiry() = runTest {
        var nowMs = 1_000_000L
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                // Call 1 at t0: primary gemini-3.8-flash 429s -> fallback gemini-3.5-flash-lite succeeds
                429 to """{"error":{"message":"gemini-3.8-flash quota exceeded"}}""",
                200 to geminiSuccessJson("Fallback answer #1"),
                // Call 2 within 10 minutes: must hit gemini-3.5-flash-lite directly in 1 call
                200 to geminiSuccessJson("Direct flash-lite answer #2"),
                // Call 3 after 10 minutes + 1 ms: must retry gemini-3.8-flash again
                200 to geminiSuccessJson("Primary 3.8-flash recovered #3")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { false },
            clockMillisProvider = { nowMs }
        )

        // Request 1 at t0
        val r1 = client.askAboutNote("Title", "Body", "Explain this")
        assertTrue(r1.isSuccess)
        assertEquals("Fallback answer #1", r1.getOrThrow())
        assertEquals(2, calls.size)
        assertTrue(calls[0].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(calls[1].url.contains("/models/gemini-3.5-flash-lite:generateContent"))

        // Request 2 within 10-minute cooldown (e.g., 5 minutes later)
        nowMs += 5L * 60L * 1000L
        val r2 = client.askAboutNote("Title", "Body", "Explain more")
        assertTrue(r2.isSuccess)
        assertEquals("Direct flash-lite answer #2", r2.getOrThrow())
        assertEquals("Second call during cooldown must make only 1 HTTP call", 3, calls.size)
        assertTrue(
            "Second call must skip gemini-3.8-flash and hit gemini-3.5-flash-lite directly",
            calls[2].url.contains("/models/gemini-3.5-flash-lite:generateContent")
        )

        // Request 3 after 10 minutes + 1 ms from t0
        nowMs = 1_000_000L + GeminiAssistantClient.MODEL_COOLDOWN_MS + 1L
        val r3 = client.askAboutNote("Title", "Body", "Explain again")
        assertTrue(r3.isSuccess)
        assertEquals("Primary 3.8-flash recovered #3", r3.getOrThrow())
        assertEquals(4, calls.size)
        assertTrue(
            "After 10 min + 1 ms cooldown expiry, gemini-3.8-flash must be retried",
            calls[3].url.contains("/models/gemini-3.8-flash:generateContent")
        )
    }

    @Test
    fun v289_geminiClient_skipsWastedGroundedAttemptDuring10MinCooldownAndRetriesAfterExpiry() = runTest {
        var nowMs = 2_000_000L
        val calls = mutableListOf<RecordedHttpCall>()
        val responses = ArrayDeque(
            listOf(
                // Request 1: grounded 429 -> non-grounded retry succeeds
                429 to """{"error":{"message":"Quota exceeded for search grounding"}}""",
                200 to geminiSuccessJson("Non-grounded answer #1"),
                // Request 2 within 10 min: skips grounded attempt and succeeds in 1 non-grounded call
                200 to geminiSuccessJson("Direct non-grounded answer #2"),
                // Request 3 after 10 min + 1 ms: tries grounded search again
                200 to geminiSuccessJson("Grounded answer #3")
            )
        )
        val client = GeminiAssistantClient(
            apiKeyProvider = { "test-gemini-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = buildMockGeminiHttpClient(responses, calls),
            webSearchEnabledProvider = { true },
            clockMillisProvider = { nowMs }
        )

        // Request 1 at t0
        val r1 = client.askAboutNote("Title", "Body", "what day is today")
        assertTrue(r1.isSuccess)
        assertEquals("Non-grounded answer #1", r1.getOrThrow())
        assertEquals(2, calls.size)
        assertTrue("Call 1 must attempt google_search", JSONObject(calls[0].body).has("tools"))
        assertFalse("Call 2 must retry without google_search", JSONObject(calls[1].body).has("tools"))

        // Request 2 within 10-minute grounding cooldown
        nowMs += 3L * 60L * 1000L
        val r2 = client.askAboutNote("Title", "Body", "latest Snapdragon 8s Gen 4 specs")
        assertTrue(r2.isSuccess)
        assertEquals("Direct non-grounded answer #2", r2.getOrThrow())
        assertEquals("Subsequent web question during grounding cooldown must make 1 HTTP call", 3, calls.size)
        assertFalse("Call 3 must skip google_search during cooldown", JSONObject(calls[2].body).has("tools"))

        // Request 3 after 10 minutes + 1 ms from t0
        nowMs = 2_000_000L + GeminiAssistantClient.GROUNDING_COOLDOWN_MS + 1L
        val r3 = client.askAboutNote("Title", "Body", "what day is today")
        assertTrue(r3.isSuccess)
        assertEquals("Grounded answer #3", r3.getOrThrow())
        assertEquals(4, calls.size)
        assertTrue("After grounding cooldown expiry, google_search must be attempted again", JSONObject(calls[3].body).has("tools"))
    }
}

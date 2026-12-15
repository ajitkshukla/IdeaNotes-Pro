package com.ideanotes.pro

import com.ideanotes.pro.ui.AiPanelLayoutPolicy
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Story09AiPanelFeatureTest {

    private fun resolveAppUiFile(fileName: String): File {
        val relativePath = "java/com/ideanotes/pro/ui/$fileName"
        val candidates = listOf(
            File("src/main/$relativePath"),
            File("app/src/main/$relativePath"),
            File("../app/src/main/$relativePath")
        )
        candidates.firstOrNull { it.isFile }?.let { return it }

        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            val fromModule = File(dir, "src/main/$relativePath")
            if (fromModule.isFile) return fromModule
            val fromRoot = File(dir, "app/src/main/$relativePath")
            if (fromRoot.isFile) return fromRoot
            dir = dir.parentFile
        }

        throw AssertionError(
            "Could not locate app/src/main/$relativePath from working dir ${System.getProperty("user.dir")}"
        )
    }

    private fun extractFunctionSignature(source: String, functionName: String): String {
        val start = source.indexOf("fun $functionName(")
        assertTrue("Expected declaration 'fun $functionName('", start >= 0)
        val openParen = source.indexOf('(', start)
        var depth = 0
        for (i in openParen until source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(start, i + 1)
                    }
                }
            }
        }
        throw AssertionError("Unclosed parameter list for fun $functionName")
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(Regex("\\s+"), " ")

    @Test
    fun aiAssistantPanel_declaresErrorAndCancellationParametersWithBackwardCompatibleDefaults() {
        val source = resolveAppUiFile("AiAssistantPanel.kt").readText()
        val signature = extractFunctionSignature(source, "AiAssistantPanel")

        assertTrue(
            "AiAssistantPanel must declare aiError: String? = null",
            signature.contains("aiError: String? = null")
        )
        assertTrue(
            "AiAssistantPanel must declare onCancelRequest: () -> Unit = {}",
            signature.contains("onCancelRequest: () -> Unit = {}")
        )
        assertTrue(
            "AiAssistantPanel must declare onRetryRequest: () -> Unit = {}",
            signature.contains("onRetryRequest: () -> Unit = {}")
        )
        assertTrue(
            "AiAssistantPanel must declare onDismissError: () -> Unit = {}",
            signature.contains("onDismissError: () -> Unit = {}")
        )
    }

    @Test
    fun aiAssistantPanel_loadingStateRendersCancelButtonAndStreamsNonBlankResponse() {
        val source = resolveAppUiFile("AiAssistantPanel.kt").readText()
        val loadingBranchStart = source.indexOf("isLoading -> {")
        assertTrue("Expected 'isLoading -> {' branch in AiAssistantPanel.kt", loadingBranchStart >= 0)

        val nextBranchStart = source.indexOf("response.isBlank() && aiError.isNullOrBlank() -> {", loadingBranchStart)
        assertTrue("Expected empty-state branch after isLoading branch", nextBranchStart > loadingBranchStart)

        val loadingBranch = source.substring(loadingBranchStart, nextBranchStart)
        val normalizedLoading = normalizeWhitespace(loadingBranch)

        val cancelButtonRegex = Regex(
            """TextButton\([^)]*onClick\s*=\s*onCancelRequest[\s\S]{0,400}?text\s*=\s*"Cancel""""
        )
        assertTrue(
            "Loading state must render a Cancel TextButton wired to onCancelRequest",
            cancelButtonRegex.containsMatchIn(normalizedLoading)
        )

        val streamingResponseRegex = Regex(
            """if\s*\(response\.isNotBlank\(\)\)\s*\{[\s\S]{0,160}?MarkdownPreviewView\([\s\S]{0,120}?markdown\s*=\s*response"""
        )
        assertTrue(
            "Loading state must still render non-blank streamed response via MarkdownPreviewView",
            streamingResponseRegex.containsMatchIn(normalizedLoading)
        )
    }

    @Test
    fun aiAssistantPanel_errorStateRendersM3ErrorContainerBannerWithRetryAndDismiss() {
        val source = resolveAppUiFile("AiAssistantPanel.kt").readText()
        val errorBlockStart = source.indexOf("if (!aiError.isNullOrBlank()) {")
        assertTrue("Expected 'if (!aiError.isNullOrBlank()) {' error banner block", errorBlockStart >= 0)

        val whenStart = source.indexOf("when {", errorBlockStart)
        assertTrue("Expected response when block after error banner", whenStart > errorBlockStart)

        val errorBlock = source.substring(errorBlockStart, whenStart)
        val normalizedError = normalizeWhitespace(errorBlock)

        assertTrue(
            "Error banner must use MaterialTheme.colorScheme.errorContainer",
            errorBlock.contains("MaterialTheme.colorScheme.errorContainer")
        )
        assertTrue(
            "Error banner must use MaterialTheme.colorScheme.onErrorContainer",
            errorBlock.contains("MaterialTheme.colorScheme.onErrorContainer")
        )
        assertTrue(
            "Error banner must wire dismiss action to onDismissError",
            errorBlock.contains("onClick = onDismissError")
        )
        val retryButtonRegex = Regex(
            """TextButton\([\s\S]{0,200}?onClick\s*=\s*onRetryRequest[\s\S]{0,500}?text\s*=\s*"Retry""""
        )
        assertTrue(
            "Error banner must render a Retry TextButton wired to onRetryRequest",
            retryButtonRegex.containsMatchIn(normalizedError)
        )
    }

    @Test
    fun aiPanelLayoutPolicy_gatesInsertIntoNoteOnBlankAiErrorAndNonLoadingState() {
        // Backward-compatible 3-argument call (default aiError = null)
        assertTrue(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Key takeaways from note.",
                isLoading = false,
                isKeyboardVisible = false
            )
        )

        // Non-blank aiError must hide insert/append action even when response is present
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Partial streamed output",
                isLoading = false,
                isKeyboardVisible = false,
                aiError = "Request timed out"
            )
        )

        // Whitespace-only aiError is treated as blank and allows insert
        assertTrue(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Final answer",
                isLoading = false,
                isKeyboardVisible = false,
                aiError = "   "
            )
        )

        // Loading, keyboard visible, or blank response must hide insert action
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Streaming...",
                isLoading = true,
                isKeyboardVisible = false,
                aiError = null
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Final answer",
                isLoading = false,
                isKeyboardVisible = true,
                aiError = null
            )
        )
        assertFalse(
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "   ",
                isLoading = false,
                isKeyboardVisible = false,
                aiError = null
            )
        )

        // Verify AiAssistantPanel gates onInsertIntoNote(response) via shouldShowAppendButton(..., aiError)
        val source = resolveAppUiFile("AiAssistantPanel.kt").readText()
        val insertGateRegex = Regex(
            """if\s*\(AiPanelLayoutPolicy\.shouldShowAppendButton\(response,\s*isLoading,\s*isKeyboardVisible,\s*aiError\)\)[\s\S]{0,200}?onInsertIntoNote\(response\)"""
        )
        assertTrue(
            "AiAssistantPanel must gate onInsertIntoNote on shouldShowAppendButton(..., aiError)",
            insertGateRegex.containsMatchIn(source)
        )
    }

    @Test
    fun ideaNotesScreen_wiresAiErrorCancelRetryAndDismissToAiAssistantPanel() {
        val source = resolveAppUiFile("IdeaNotesScreen.kt").readText()
        val callStart = source.indexOf("AiAssistantPanel(")
        assertTrue("IdeaNotesScreen.kt must invoke AiAssistantPanel(", callStart >= 0)

        val callWindow = source.substring(callStart, minOf(source.length, callStart + 1_200))

        assertTrue(
            "IdeaNotesScreen must pass aiError = state.aiError to AiAssistantPanel",
            callWindow.contains("aiError = state.aiError")
        )
        assertTrue(
            "IdeaNotesScreen must wire onCancelRequest to viewModel.cancelAiRequest()",
            callWindow.contains("onCancelRequest = { viewModel.cancelAiRequest() }")
        )
        assertTrue(
            "IdeaNotesScreen must wire onRetryRequest to viewModel.retryLastAiRequest()",
            callWindow.contains("onRetryRequest = { viewModel.retryLastAiRequest() }")
        )
        assertTrue(
            "IdeaNotesScreen must wire onDismissError to viewModel.dismissAiError()",
            callWindow.contains("onDismissError = { viewModel.dismissAiError() }")
        )
    }

    @Test
    fun aiAssistantPanel_suppressesEmptyReadyPlaceholderWhenErrorBannerIsShown() {
        val source = resolveAppUiFile("AiAssistantPanel.kt").readText()
        assertTrue(
            "Empty ready placeholder must require both response.isBlank() and aiError.isNullOrBlank()",
            source.contains("response.isBlank() && aiError.isNullOrBlank() -> {")
        )
    }
}

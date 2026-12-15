package com.ideanotes.pro.ai

enum class WebAiService(
    val displayName: String,
    val url: String,
    val shortLabel: String,
) {
    GEMINI("Google Gemini", "https://gemini.google.com/app", "Gemini"),
    CHATGPT("ChatGPT", "https://chatgpt.com/", "ChatGPT"),
    CLAUDE("Claude", "https://claude.ai/new", "Claude"),
    PERPLEXITY("Perplexity", "https://www.perplexity.ai/", "Perplexity");

    companion object {
        fun fromName(name: String?): WebAiService {
            val normalized = name?.trim()?.takeIf { it.isNotEmpty() } ?: return GEMINI
            return entries.firstOrNull { service ->
                service.name.equals(normalized, ignoreCase = true) ||
                    service.shortLabel.equals(normalized, ignoreCase = true) ||
                    service.displayName.equals(normalized, ignoreCase = true)
            } ?: GEMINI
        }
    }
}

object WebAiSideSheetPolicy {
    const val EXTRA_SESSION = "android.support.customtabs.extra.SESSION"
    const val EXTRA_INITIAL_ACTIVITY_WIDTH_PX =
        "androidx.browser.customtabs.extra.INITIAL_ACTIVITY_WIDTH_PX"
    const val EXTRA_SIDE_SHEET_BREAKPOINT_DP =
        "androidx.browser.customtabs.extra.ACTIVITY_SIDE_SHEET_BREAKPOINT_DP"
    const val EXTRA_SIDE_SHEET_ENABLE_MAXIMIZATION =
        "androidx.browser.customtabs.extra.ACTIVITY_SIDE_SHEET_ENABLE_MAXIMIZATION"
    const val EXTRA_SIDE_SHEET_DECORATION_TYPE =
        "androidx.browser.customtabs.extra.ACTIVITY_SIDE_SHEET_DECORATION_TYPE"
    const val EXTRA_SIDE_SHEET_POSITION =
        "androidx.browser.customtabs.extra.ACTIVITY_SIDE_SHEET_POSITION"
    const val EXTRA_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
    const val EXTRA_SHOW_TITLE = "android.support.customtabs.extra.TITLE_VISIBILITY"
    const val EXTRA_CLOSE_BUTTON_POSITION =
        "androidx.browser.customtabs.extra.CLOSE_BUTTON_POSITION"

    const val SIDE_SHEET_POSITION_END = 2
    const val SIDE_SHEET_DECORATION_DIVIDER = 3
    const val SIDE_SHEET_BREAKPOINT_DP = 600

    private const val DEFAULT_FALLBACK_WIDTH_PX = 540
    private const val MIN_SIDE_SHEET_WIDTH_PX = 360
    private const val MIN_WIDTH_FRACTION = 0.33f
    private const val MAX_WIDTH_FRACTION = 0.70f
    private const val TRUNCATION_SUFFIX = "\n...[truncated]"

    fun computeSideSheetWidthPx(screenWidthPx: Int, fraction: Float = 0.45f): Int {
        if (screenWidthPx <= 0) return DEFAULT_FALLBACK_WIDTH_PX
        val clampedFraction = fraction.coerceIn(MIN_WIDTH_FRACTION, MAX_WIDTH_FRACTION)
        val rawWidth = (screenWidthPx * clampedFraction).toInt()
        return minOf(screenWidthPx, maxOf(MIN_SIDE_SHEET_WIDTH_PX, rawWidth))
    }

    fun buildPdfPromptClipboardPayload(
        pdfName: String,
        pageNumber: Int,
        pageText: String,
        maxChars: Int = 12_000,
    ): String {
        val trimmed = pageText.trim()
        if (trimmed.isEmpty()) return ""
        val boundedText = truncateCleanly(trimmed, maxChars)
        return "From PDF \"$pdfName\" (Page $pageNumber):\n\n$boundedText\n\nPlease explain the key points and answer my questions about this page."
    }

    fun buildNotePromptClipboardPayload(
        noteTitle: String,
        noteBody: String,
        maxChars: Int = 12_000,
    ): String {
        val safeTitle = noteTitle.trim().ifBlank { "Untitled" }
        val trimmedBody = noteBody.trim()
        val boundedBody = truncateCleanly(trimmedBody, maxChars)
        return "From note \"$safeTitle\":\n\n$boundedBody"
    }

    private fun truncateCleanly(text: String, maxChars: Int): String {
        val limit = maxChars.coerceAtLeast(0)
        return if (text.length > limit) {
            text.take(limit).trimEnd() + TRUNCATION_SUFFIX
        } else {
            text
        }
    }
}

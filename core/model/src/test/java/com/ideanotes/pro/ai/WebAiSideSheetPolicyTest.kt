package com.ideanotes.pro.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAiSideSheetPolicyTest {

    // -------------------------------------------------------------------------
    // WebAiService.fromName & URL verification
    // -------------------------------------------------------------------------

    @Test
    fun fromName_resolvesAllServicesCaseInsensitively() {
        // Exact uppercase enum names
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("GEMINI"))
        assertEquals(WebAiService.CHATGPT, WebAiService.fromName("CHATGPT"))
        assertEquals(WebAiService.CLAUDE, WebAiService.fromName("CLAUDE"))
        assertEquals(WebAiService.PERPLEXITY, WebAiService.fromName("PERPLEXITY"))

        // Lowercase and mixed-case variants with surrounding whitespace
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("gemini"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("  GeMiNi  "))
        assertEquals(WebAiService.CHATGPT, WebAiService.fromName("chatgpt"))
        assertEquals(WebAiService.CHATGPT, WebAiService.fromName("ChatGPT"))
        assertEquals(WebAiService.CLAUDE, WebAiService.fromName("claude"))
        assertEquals(WebAiService.CLAUDE, WebAiService.fromName("  ClAuDe\t"))
        assertEquals(WebAiService.PERPLEXITY, WebAiService.fromName("perplexity"))
        assertEquals(WebAiService.PERPLEXITY, WebAiService.fromName("Perplexity"))

        // Display name matching
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("Google Gemini"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("google gemini"))
    }

    @Test
    fun fromName_fallsBackToGeminiOnNullBlankOrUnknown() {
        assertEquals(WebAiService.GEMINI, WebAiService.fromName(null))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName(""))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("   "))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("\n\t "))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("unknown"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("bing-copilot"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("gpt-4o"))
    }

    @Test
    fun services_haveVerifiedHttpsUrls() {
        assertEquals(4, WebAiService.entries.size)
        for (service in WebAiService.entries) {
            assertTrue(
                "${service.name} URL must use HTTPS: ${service.url}",
                service.url.startsWith("https://")
            )
            assertFalse(
                "${service.name} URL must not contain whitespace",
                service.url.any { it.isWhitespace() }
            )
        }

        assertEquals("https://gemini.google.com/app", WebAiService.GEMINI.url)
        assertEquals("https://chatgpt.com/", WebAiService.CHATGPT.url)
        assertEquals("https://claude.ai/new", WebAiService.CLAUDE.url)
        assertEquals("https://www.perplexity.ai/", WebAiService.PERPLEXITY.url)
    }

    // -------------------------------------------------------------------------
    // WebAiSideSheetPolicy.computeSideSheetWidthPx
    // -------------------------------------------------------------------------

    @Test
    fun computeSideSheetWidthPx_handles35KTabletWidths() {
        // Default fraction = 0.45f
        assertEquals((2944 * 0.45f).toInt(), WebAiSideSheetPolicy.computeSideSheetWidthPx(2944))
        assertEquals(1324, WebAiSideSheetPolicy.computeSideSheetWidthPx(2944))

        assertEquals((3200 * 0.45f).toInt(), WebAiSideSheetPolicy.computeSideSheetWidthPx(3200))
        assertEquals(1440, WebAiSideSheetPolicy.computeSideSheetWidthPx(3200))

        // Mid-range custom fraction within [0.33f, 0.70f]
        assertEquals((2944 * 0.50f).toInt(), WebAiSideSheetPolicy.computeSideSheetWidthPx(2944, 0.50f))
        assertEquals((3200 * 0.60f).toInt(), WebAiSideSheetPolicy.computeSideSheetWidthPx(3200, 0.60f))
    }

    @Test
    fun computeSideSheetWidthPx_clampsFractionToMin033AndMax070() {
        // Below minimum fraction (0.10f -> 0.33f)
        assertEquals(
            (2944 * 0.33f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(2944, 0.10f)
        )
        assertEquals(
            (3200 * 0.33f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(3200, 0.10f)
        )
        assertEquals(
            (3200 * 0.33f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(3200, -0.50f)
        )

        // Above maximum fraction (0.95f -> 0.70f)
        assertEquals(
            (2944 * 0.70f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(2944, 0.95f)
        )
        assertEquals(
            (3200 * 0.70f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(3200, 0.95f)
        )
        assertEquals(
            (3200 * 0.70f).toInt(),
            WebAiSideSheetPolicy.computeSideSheetWidthPx(3200, 1.50f)
        )
    }

    @Test
    fun computeSideSheetWidthPx_enforces360PxFloorOnSmallScreens() {
        // 600 * 0.45 = 270 -> raised to 360px floor
        assertEquals(360, WebAiSideSheetPolicy.computeSideSheetWidthPx(600, 0.45f))
        // 500 * 0.33 = 165 -> raised to 360px floor
        assertEquals(360, WebAiSideSheetPolicy.computeSideSheetWidthPx(500, 0.10f))
        // 720 * 0.45 = 324 -> raised to 360px floor
        assertEquals(360, WebAiSideSheetPolicy.computeSideSheetWidthPx(720))
        // Exactly 360px screen -> 360px
        assertEquals(360, WebAiSideSheetPolicy.computeSideSheetWidthPx(360, 0.45f))
    }

    @Test
    fun computeSideSheetWidthPx_capsAtScreenWidthPxWhenScreenNarrowerThan360() {
        assertEquals(300, WebAiSideSheetPolicy.computeSideSheetWidthPx(300, 0.45f))
        assertEquals(240, WebAiSideSheetPolicy.computeSideSheetWidthPx(240, 0.70f))
        assertEquals(1, WebAiSideSheetPolicy.computeSideSheetWidthPx(1, 0.45f))

        // Invariant: for any positive screenWidthPx, result is always <= screenWidthPx
        for (width in listOf(1, 100, 320, 359, 360, 600, 1080, 2944, 3200)) {
            val computed = WebAiSideSheetPolicy.computeSideSheetWidthPx(width, 0.95f)
            assertTrue(
                "Computed width $computed exceeded screenWidthPx $width",
                computed <= width
            )
        }
    }

    @Test
    fun computeSideSheetWidthPx_returns540FallbackOnZeroOrNegativeWidth() {
        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(0))
        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(-1))
        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(-2944, 0.70f))
        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(Int.MIN_VALUE, 0.10f))
    }

    // -------------------------------------------------------------------------
    // WebAiSideSheetPolicy.buildPdfPromptClipboardPayload
    // -------------------------------------------------------------------------

    @Test
    fun buildPdfPromptClipboardPayload_formatsNormalPdfNameAndPageNumber() {
        val payload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload(
            pdfName = "Quantum_Mechanics_Ch4.pdf",
            pageNumber = 17,
            pageText = "  The wave function evolves according to the Schrödinger equation.  "
        )

        val expected = "From PDF \"Quantum_Mechanics_Ch4.pdf\" (Page 17):\n\n" +
            "The wave function evolves according to the Schrödinger equation.\n\n" +
            "Please explain the key points and answer my questions about this page."
        assertEquals(expected, payload)
    }

    @Test
    fun buildPdfPromptClipboardPayload_returnsEmptyStringOnBlankText() {
        assertEquals(
            "",
            WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Lecture.pdf", 1, "")
        )
        assertEquals(
            "",
            WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Lecture.pdf", 2, "     ")
        )
        assertEquals(
            "",
            WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Lecture.pdf", 3, "\n\t  \r\n")
        )
    }

    @Test
    fun buildPdfPromptClipboardPayload_truncatesWithSuffixWhenExceedingMaxChars() {
        val exactText = "A".repeat(50)
        val exactPayload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload(
            pdfName = "Notes.pdf",
            pageNumber = 4,
            pageText = exactText,
            maxChars = 50
        )
        assertFalse(exactPayload.contains("...[truncated]"))
        assertTrue(exactPayload.contains(exactText))

        val longText = "Hello world   " + "B".repeat(100)
        val truncatedPayload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload(
            pdfName = "Notes.pdf",
            pageNumber = 4,
            pageText = longText,
            maxChars = 14
        )
        val expected = "From PDF \"Notes.pdf\" (Page 4):\n\n" +
            "Hello world\n...[truncated]\n\n" +
            "Please explain the key points and answer my questions about this page."
        assertEquals(expected, truncatedPayload)
    }

    // -------------------------------------------------------------------------
    // WebAiSideSheetPolicy.buildNotePromptClipboardPayload
    // -------------------------------------------------------------------------

    @Test
    fun buildNotePromptClipboardPayload_defaultsBlankTitleToUntitled() {
        assertEquals(
            "From note \"Untitled\":\n\nReview Q4 architecture decisions.",
            WebAiSideSheetPolicy.buildNotePromptClipboardPayload(
                noteTitle = "",
                noteBody = "Review Q4 architecture decisions."
            )
        )
        assertEquals(
            "From note \"Untitled\":\n\nBody text",
            WebAiSideSheetPolicy.buildNotePromptClipboardPayload(
                noteTitle = "   \t\n ",
                noteBody = "  Body text  "
            )
        )
    }

    @Test
    fun buildNotePromptClipboardPayload_formatsNormalNote() {
        val payload = WebAiSideSheetPolicy.buildNotePromptClipboardPayload(
            noteTitle = "  System Design Prep  ",
            noteBody = "  Compare consistent hashing with rendezvous hashing.  "
        )
        assertEquals(
            "From note \"System Design Prep\":\n\nCompare consistent hashing with rendezvous hashing.",
            payload
        )
    }

    @Test
    fun buildNotePromptClipboardPayload_truncatesWhenExceedingMaxChars() {
        val exactBody = "X".repeat(30)
        val exactPayload = WebAiSideSheetPolicy.buildNotePromptClipboardPayload(
            noteTitle = "Short",
            noteBody = exactBody,
            maxChars = 30
        )
        assertEquals("From note \"Short\":\n\n$exactBody", exactPayload)
        assertFalse(exactPayload.contains("...[truncated]"))

        val longBody = "Alpha beta   " + "Z".repeat(80)
        val truncatedPayload = WebAiSideSheetPolicy.buildNotePromptClipboardPayload(
            noteTitle = "Long Note",
            noteBody = longBody,
            maxChars = 13
        )
        assertEquals(
            "From note \"Long Note\":\n\nAlpha beta\n...[truncated]",
            truncatedPayload
        )
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.buildGraph
import com.ideanotes.pro.knowledge.countWordsAndChars
import com.ideanotes.pro.knowledge.extractTags
import com.ideanotes.pro.knowledge.extractWikiLinks
import com.ideanotes.pro.markdown.MarkdownBlock
import com.ideanotes.pro.markdown.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeAndMarkdownTest {

    @Test
    fun extractWikiLinks_trimsDeduplicatesAndIgnoresEmpty() {
        val text = "Review [[ Project Roadmap ]] with [[Design Spec]], duplicate [[Project Roadmap]], empty [[   ]] and [[]]."
        val links = extractWikiLinks(text)
        assertEquals(listOf("Project Roadmap", "Design Spec"), links)
    }

    @Test
    fun extractWikiLinks_handlesEmptyAndNoLinks() {
        assertEquals(emptyList<String>(), extractWikiLinks(""))
        assertEquals(emptyList<String>(), extractWikiLinks("Plain note without links [single]."))
    }

    @Test
    fun extractTags_extractsLowercaseDistinctTagsAndIgnoresHeadings() {
        val text = """
            # Main Heading
            ## Sub Heading
            Working on #Kotlin, #android-dev, #kotlin, and #AI_2026!
            Ignore inline word#notatag and #123numeric.
        """.trimIndent()

        val tags = extractTags(text)
        assertEquals(listOf("#kotlin", "#android-dev", "#ai_2026"), tags)
    }

    @Test
    fun buildGraph_matchesCaseInsensitivelyExcludesSelfLoopsAndComputesBacklinks() {
        val note1 = NoteEntity(
            id = 1L,
            title = "Home",
            body = "Jump to [[project alpha]], [[PROJECT ALPHA]], self [[Home]], and [[Missing Note]]."
        )
        val note2 = NoteEntity(
            id = 2L,
            title = "Project Alpha",
            body = "Back to [[home]] and see [[Research Notes]]."
        )
        val note3 = NoteEntity(
            id = 3L,
            title = "Research Notes",
            body = "Standalone findings."
        )
        val note4 = NoteEntity(
            id = 4L,
            title = "Isolated",
            body = "No connections here."
        )

        val graph = buildGraph(listOf(note1, note2, note3, note4))

        assertEquals(
            listOf(
                GraphEdge(fromNoteId = 1L, toNoteId = 2L),
                GraphEdge(fromNoteId = 2L, toNoteId = 1L),
                GraphEdge(fromNoteId = 2L, toNoteId = 3L)
            ),
            graph.edges
        )

        assertEquals(listOf(note2), graph.backlinks[1L])
        assertEquals(listOf(note1), graph.backlinks[2L])
        assertEquals(listOf(note2), graph.backlinks[3L])
        assertTrue(graph.backlinks[4L].orEmpty().isEmpty())

        val degreesById = graph.nodes.associate { it.noteId to it.linkCount }
        assertEquals(2, degreesById[1L]) // 1 out + 1 in
        assertEquals(3, degreesById[2L]) // 2 out + 1 in
        assertEquals(1, degreesById[3L]) // 0 out + 1 in
        assertEquals(0, degreesById[4L]) // isolated
    }

    @Test
    fun countWordsAndChars_handlesEmptyWhitespaceAndMultilineText() {
        assertEquals(0 to 0, countWordsAndChars(""))
        assertEquals(0 to 5, countWordsAndChars("  \n\t "))
        assertEquals(3 to 16, countWordsAndChars("Hello   world\nok"))
        assertEquals(3 to 21, countWordsAndChars("  IdeaNotes Pro v2.0 "))
    }

    @Test
    fun parseMarkdownBlocks_parsesAllSupportedBlockTypes() {
        val markdown = """
            # Release Plan
            ### Checklist
            - [x] Build graph engine
            - [ ] Wire preview screen
            - Bullet point with **bold** and [[Home]]
            1. First step
            2. Second step
            ```kotlin
            val x = 42
            println(x)
            ```
            Final paragraph line 1
            Final paragraph line 2 with #release
        """.trimIndent()

        val blocks = parseMarkdownBlocks(markdown)

        assertEquals(
            listOf(
                MarkdownBlock.Heading(1, "Release Plan"),
                MarkdownBlock.Heading(3, "Checklist"),
                MarkdownBlock.Checklist(true, "Build graph engine"),
                MarkdownBlock.Checklist(false, "Wire preview screen"),
                MarkdownBlock.Bullet("Bullet point with **bold** and [[Home]]"),
                MarkdownBlock.Numbered(1, "First step"),
                MarkdownBlock.Numbered(2, "Second step"),
                MarkdownBlock.CodeBlock("val x = 42\nprintln(x)"),
                MarkdownBlock.Paragraph("Final paragraph line 1\nFinal paragraph line 2 with #release")
            ),
            blocks
        )
    }

    @Test
    fun parseMarkdownBlocks_doesNotTreatHashtagAsHeading() {
        val blocks = parseMarkdownBlocks("#kotlin is great")
        assertEquals(listOf(MarkdownBlock.Paragraph("#kotlin is great")), blocks)
    }

    @Test
    fun parseMarkdownBlocks_handlesEmptyInputAndUnclosedCodeBlock() {
        assertEquals(emptyList<MarkdownBlock>(), parseMarkdownBlocks("   \n  "))

        val unclosed = parseMarkdownBlocks("```\nval a = 1")
        assertEquals(listOf(MarkdownBlock.CodeBlock("val a = 1")), unclosed)
    }
}

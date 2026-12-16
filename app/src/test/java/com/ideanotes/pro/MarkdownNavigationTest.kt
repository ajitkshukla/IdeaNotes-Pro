package com.ideanotes.pro.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownNavigationTest {
    @Test fun duplicateHeadingsKeepDistinctBlockTargetsAndLevels() {
        val entries = previewDestinations(parseMarkdownBlocks("# Plan\ntext\n## Plan\n- bullet\n###### Details"))
        assertEquals(listOf(0, 2, 4), entries.map { it.index })
        assertEquals(listOf(1, 2, 6), entries.map { it.level })
        assertEquals(listOf(0, 2), filterDestinations(entries, " pLAN ", false).map { it.index })
    }

    @Test fun taskSearchIncludesBlankTasksAndCanLimitToIncomplete() {
        val entries = previewDestinations(parseMarkdownBlocks("# Plan\n- [X] Plan sprint\n* [ ] Plan review\n+ [ ]"))
        assertEquals(listOf(null, true, false, false), entries.map { it.checked })
        assertEquals(listOf("Plan review", "Untitled task"), filterDestinations(entries, "", true).map { it.title })
        assertEquals(2, filterDestinations(entries, "PLAN", true).single().index)
    }

    @Test fun fencedSamplesNeverBecomeDestinations() {
        val blocks = parseMarkdownBlocks("~~~~md\r\n~~~\r\n# Inside\r\n```\r\n- [ ] Hidden\r\n~~~~~\r\n# Outside")
        assertEquals(MarkdownBlock.CodeBlock("~~~\n# Inside\n```\n- [ ] Hidden"), blocks.first())
        assertEquals(PreviewDestination(1, "Outside", 1), previewDestinations(blocks).single())
    }

    @Test fun shortOrAnnotatedClosersRemainCodeUntilValidClose() {
        val blocks = parseMarkdownBlocks("````md\n```\n# Inside\n````lang\n- [x] Hidden")
        assertEquals(MarkdownBlock.CodeBlock("```\n# Inside\n````lang\n- [x] Hidden"), blocks.single())
        assertTrue(previewDestinations(blocks).isEmpty())
    }
}

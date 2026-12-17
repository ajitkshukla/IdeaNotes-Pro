package com.ideanotes.pro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.buildGraph
import com.ideanotes.pro.knowledge.extractWikiLinks
import com.ideanotes.pro.knowledge.wikiLinksIn
import com.ideanotes.pro.markdown.buildInlineMarkdownAnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAliasTest {
    private fun preview(text: String, open: (String) -> Unit = {}) =
        buildInlineMarkdownAnnotatedString(text, Color.Gray, Color.Black, Color.Blue, Color.Green, open)

    @Test fun labelsNeverBecomeGraphTargetsOrCreateDuplicateBacklinks() {
        val body = "[[ Project | Home ]] [[Project|Other]] [[Project]] [[ |invalid]]"
        val source = NoteEntity(id = 1, title = "Index", body = body)
        val project = NoteEntity(id = 2, title = "project")
        val home = NoteEntity(id = 3, title = "Home")
        val graph = buildGraph(listOf(source, project, home))
        assertEquals(listOf("Project"), extractWikiLinks(body))
        assertEquals(listOf("Home", "Other", "Project"), wikiLinksIn(body).map { it.label }.toList())
        assertEquals(listOf(GraphEdge(1, 2)), graph.edges)
        assertEquals(listOf(source), graph.backlinks[2L])
        assertTrue(graph.backlinks[3L].orEmpty().isEmpty())
    }

    @Test fun aliasClickOpensCanonicalTitleEvenInsideEmphasis() {
        val clicks = mutableListOf<String>()
        val result = preview("**[[ Alpha | Read me ]]** and [[ Beta | ]]") { clicks.add(it) }
        assertEquals("Read me and Beta", result.text)
        for (range in result.getLinkAnnotations(0, result.length)) {
            val link = range.item as LinkAnnotation.Clickable
            link.linkInteractionListener!!.onClick(link)
        }
        assertEquals(listOf("Alpha", "Beta"), clicks)
    }

    @Test fun escapedAliasesStayLiteralInPlainAndEmphasizedText() {
        for (marker in listOf("", "**", "*", "~~", "==")) {
            val source = marker + """\[[River|example]]""" + marker
            val result = preview(source)
            assertTrue(source, result.text.contains("[[River|example]]"))
            assertTrue(source, result.getLinkAnnotations(0, result.length).isEmpty())
        }
    }

    @Test fun escapedExamplesDoNotDisableNeighboringRealLinks() {
        val clicks = mutableListOf<String>()
        val source = """\[[Old|sample]] [[New|Open]] **\[[Old|sample]] and [[Lake|Map]]**"""
        val result = preview(source) { clicks.add(it) }
        val links = result.getLinkAnnotations(0, result.length)
        assertEquals(listOf("Open", "Map"), links.map { result.text.substring(it.start, it.end) })
        for (range in links) {
            val link = range.item as LinkAnnotation.Clickable
            link.linkInteractionListener!!.onClick(link)
        }
        assertEquals(listOf("New", "Lake"), clicks)
    }

    @Test fun inlineCodeAndMalformedTargetsAreLiteral() {
        val result = preview("`[[A|B]]` [[ |broken]] ~~old~~ ==new==")
        assertEquals("[[A|B]] [[ |broken]] old new", result.text)
        assertTrue(result.getLinkAnnotations(0, result.length).isEmpty())
        assertTrue(result.spanStyles.any { it.item.textDecoration == TextDecoration.LineThrough })
        assertTrue(result.spanStyles.any { it.item.background == Color.Green.copy(alpha = 0.2f) })
    }
}

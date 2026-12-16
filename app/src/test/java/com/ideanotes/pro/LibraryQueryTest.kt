package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NoteSearch
import com.ideanotes.pro.ui.unlinkedMention
import org.junit.Assert.*
import org.junit.Test

class LibraryQueryTest {
    private val note = NoteEntity(title = "Field notes", folder = "Field trips", isPinned = true,
        body = "A blue sky #rain\n- [ ] Book [[Train tickets|travel]]\nPrice -42", inkStrokesJson = StrokeJsonCodec.encode(
            listOf(InkStroke(1L, 3f, points = listOf(InkPoint(1f, 2f, 3L))))
        ))
    private fun hit(s: String) = NoteSearch(s, "All", null).matches(note)

    @Test fun combinesFiltersAndPhrases() {
        assertTrue(hit("title:field folder:\"field trips\" tag:Rain body:\"blue sky\" is:pinned has:ink"))
        assertTrue(hit("-draft -tag:snow \"Field notes\" -42"))
        assertFalse(hit("-folder:\"field trips\""))
        assertFalse(hit("body:\"sky blue\""))
        assertFalse(hit("title:sky"))
    }

    @Test fun linksCheckCanonicalTitleAndTasksCheckOpenBoxes() {
        assertTrue(hit("has:task link:\"Train tickets\""))
        assertFalse(hit("link:travel"))
        assertFalse(NoteSearch("has:task", "All", null).matches(note.copy(body = "- [x] done")))
        assertFalse(NoteSearch("has:ink", "All", null).matches(note.copy(inkStrokesJson = "[]")))
    }

    @Test fun inkRequiresActualPointsRatherThanAnEmptyContainer() {
        val query = NoteSearch("has:ink", "All", null)
        assertTrue(query.matches(note))
        for (json in listOf(StrokeJsonCodec.encode(emptyList()), "[]", "[{}]", "invalid")) {
            assertFalse(query.matches(note.copy(inkStrokesJson = json)))
        }
    }

    @Test fun skipLinkedAliasesAndPartialWords() {
        val body = "[[River]] [[Other|River]] rivers, then RIVER."
        assertEquals(body.lastIndexOf("RIVER"), unlinkedMention(body, "River"))
        assertEquals(-1, unlinkedMention("Riverbed [[River]]", "river"))
        assertEquals(-1, unlinkedMention(body, " "))
        assertEquals(0, unlinkedMention("New York City", "New York"))
    }
}

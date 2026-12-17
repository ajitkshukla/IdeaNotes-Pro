package com.ideanotes.pro

import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.buildGraph
import com.ideanotes.pro.knowledge.extractWikiLinks
import com.ideanotes.pro.knowledge.filterGraph
import com.ideanotes.pro.knowledge.repairWikiTargets
import com.ideanotes.pro.ui.LibraryQuery
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class KnowledgeUpgradeTest {
    private val target = NoteEntity(id = 1L, title = "River", body = "See [[River]]")
    private val source = NoteEntity(id = 2L, title = "Field notes", folder = "Work/Trips",
        body = "[[river|Route]] and [[River]] #trail -42", isPinned = true,
        inkStrokesJson = "[{\"preserve\":true}]", paperTemplate = "DOTS", isPaged = true)
    private val other = NoteEntity(id = 3L, title = "Unrelated", body = "Riverbank")

    @Test fun ambiguousTargetsNeverDependOnSortOrder() {
        val duplicate = other.copy(title = " RIVER ")
        for (order in listOf(listOf(target, duplicate, source), listOf(duplicate, target, source))) {
            val graph = buildGraph(order)
            assertTrue(graph.edges.isEmpty())
            assertTrue(graph.backlinks.values.all { it.isEmpty() })
            assertTrue(graph.nodes.all { it.linkCount == 0 })
        }
    }

    @Test fun filteredDegreesAndBacklinksOnlyIncludeVisibleEdges() {
        val graph = buildGraph(listOf(target, source.copy(title = "River guide"),
            other.copy(body = "[[River]]")))
        val filtered = filterGraph(graph, "river")
        assertEquals(listOf(GraphEdge(2L, 1L)), filtered.edges)
        assertEquals(listOf(2L), filtered.backlinks[1L]?.map { it.id })
        assertEquals(listOf(1, 1), filtered.nodes.map { it.linkCount })
        assertEquals(0, filterGraph(graph, "guide").nodes.single().linkCount)
    }

    @Test fun repairSkipsCodeAndEscapesAndPreservesAliasSpacing() {
        val literals = "\\[[River]] `[[River]]`\n```md\n[[River]]\n```\n~~~\n[[River]]\n~~~\n"
        assertTrue(extractWikiLinks(literals).isEmpty())
        val suffix = " [[Other|River]] [[Riverbank]] River"
        assertEquals(literals + "[[ Delta | River map ]]" + suffix,
            repairWikiTargets(literals + "[[ rIvEr | River map ]]" + suffix, "River", "Delta"))
    }

    @Test fun queryCombinesPresenceFiltersAndQuotedExclusions() {
        assertTrue(LibraryQuery("has:link has:tag -\"old draft\" -42").matches(source))
        assertFalse(LibraryQuery("-\"field notes\"").matches(source))
        assertFalse(LibraryQuery("-has:tag").matches(source))
        assertFalse(LibraryQuery("has:link").matches(other))
        assertFalse(LibraryQuery("-42").matches(other))
        for (title in listOf("", "  ", "Untitled")) {
            assertTrue(LibraryQuery("is:untitled").matches(other.copy(title = title)))
        }
        assertFalse(LibraryQuery("is:untitled").matches(source))
    }

    @Test fun subtreeFiltersRespectFolderBoundaries() {
        val subtree = LibraryQuery("folder:work/*")
        assertTrue(subtree.matches(source))
        assertTrue(subtree.matches(source.copy(folder = "Work")))
        assertTrue(subtree.matches(source.copy(folder = "Work/Trips/July")))
        assertFalse(subtree.matches(source.copy(folder = "Workshop/Trips")))
        assertFalse(LibraryQuery("folder:Work").matches(source))
        assertFalse(LibraryQuery("-folder:Work/*").matches(source))
    }

    @Test fun fencedExamplesAreNeitherTasksNorLinks() {
        val example = other.copy(body = "```md\n- [ ] [[River]]\n```")
        assertFalse(LibraryQuery("has:task").matches(example))
        assertFalse(LibraryQuery("has:link").matches(example))
        assertTrue(LibraryQuery("has:task").matches(example.copy(body = example.body + "\n- [ ] Read")))
    }

    @Test fun renameRepairsEachSourceOnceAndPreservesNonTextFields() = runTest {
        val repo = InMemoryNoteRepository(listOf(target, source, other))
        assertEquals(2, repo.renameWithLinks(1L, "River", "Delta"))
        val renamed = requireNotNull(repo.getNoteById(1L))
        val linked = requireNotNull(repo.getNoteById(2L))
        assertEquals(target.copy(title = "Delta", body = "See [[Delta]]", updatedAt = renamed.updatedAt), renamed)
        assertEquals(source.copy(body = "[[Delta|Route]] and [[Delta]] #trail -42", updatedAt = linked.updatedAt), linked)
        assertEquals(other, repo.getNoteById(3L))
        assertEquals(listOf(GraphEdge(2L, 1L)), buildGraph(repo.getAllNotesSnapshot()).edges)
    }

    @Test fun staleAmbiguousOrUnsafeRenameLeavesEveryNoteUnchanged() = runTest {
        suspend fun reject(old: String, new: String, third: NoteEntity = other) {
            val repo = InMemoryNoteRepository(listOf(target, source, third))
            val before = repo.getBackupSnapshot()
            try {
                repo.renameWithLinks(1L, old, new)
                fail("Unexpected rename from $old to $new")
            } catch (_: IllegalArgumentException) {
                assertEquals(before, repo.getBackupSnapshot())
            }
        }
        reject("Prior", "Delta")
        reject("River", "Delta", other.copy(title = " river "))
        reject("River", "FIELD NOTES")
        for (invalid in listOf("  ", "A[B", "A]B", "A|B", "A\nB")) reject("River", invalid)
    }
}

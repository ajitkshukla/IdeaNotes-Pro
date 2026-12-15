package com.ideanotes.pro

import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.PaperTemplate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteOrganizationTest {

    @Test
    fun inMemoryNoteRepository_ordersPinnedNotesFirstThenByUpdatedAtDesc() = runTest {
        val repo = InMemoryNoteRepository(
            initialNotes = listOf(
                NoteEntity(id = 1L, title = "Newest Unpinned", updatedAt = 5000L, isPinned = false),
                NoteEntity(id = 2L, title = "Older Pinned", updatedAt = 1000L, isPinned = true),
                NoteEntity(id = 3L, title = "Newer Pinned", updatedAt = 3000L, isPinned = true),
                NoteEntity(id = 4L, title = "Oldest Unpinned", updatedAt = 2000L, isPinned = false)
            )
        )

        val expectedOrder = listOf(3L, 2L, 1L, 4L)
        assertEquals(expectedOrder, repo.getAllNotesSnapshot().map { it.id })
        assertEquals(expectedOrder, repo.observeAllNotes().first().map { it.id })

        // Pinning an unpinned note moves it ahead of older pinned notes
        val unpinnedNewest = repo.getNoteById(1L)!!
        repo.updateNote(unpinnedNewest.copy(isPinned = true))
        assertEquals(listOf(1L, 3L, 2L, 4L), repo.getAllNotesSnapshot().map { it.id })

        // Unpinning returns it to updatedAt-sorted unpinned section
        repo.updateNote(unpinnedNewest.copy(isPinned = false))
        assertEquals(expectedOrder, repo.observeAllNotes().first().map { it.id })
    }

    @Test
    fun paperTemplate_fromNameResolvesKnownValuesAndFallsBackToRuled() {
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName("RULED"))
        assertEquals(PaperTemplate.GRID, PaperTemplate.fromName("GRID"))
        assertEquals(PaperTemplate.DOTS, PaperTemplate.fromName("DOTS"))
        assertEquals(PaperTemplate.BLANK, PaperTemplate.fromName("BLANK"))
        assertEquals(PaperTemplate.CORNELL, PaperTemplate.fromName("CORNELL"))
        assertEquals(PaperTemplate.DARK, PaperTemplate.fromName("DARK"))

        // Case-insensitive and trimmed matching
        assertEquals(PaperTemplate.CORNELL, PaperTemplate.fromName("  cornell "))
        assertEquals(PaperTemplate.DOTS, PaperTemplate.fromName("dots"))

        // Unknown or blank values safely fall back to RULED
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName("UNKNOWN_STYLE"))
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName(""))
        assertEquals(PaperTemplate.RULED, PaperTemplate.fromName("   "))

        // Verify human-readable labels
        assertEquals("Ruled", PaperTemplate.RULED.label)
        assertEquals("Grid", PaperTemplate.GRID.label)
        assertEquals("Dot Grid", PaperTemplate.DOTS.label)
        assertEquals("Blank", PaperTemplate.BLANK.label)
        assertEquals("Cornell", PaperTemplate.CORNELL.label)
        assertEquals("Dark", PaperTemplate.DARK.label)
    }

    @Test
    fun backupCodec_roundTripsFolderIsPinnedAndPaperTemplate() {
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Sprint Planning",
                body = "Pin key milestones.",
                inkStrokesJson = "[]",
                updatedAt = 1700000100000L,
                folder = "Work",
                isPinned = true,
                paperTemplate = PaperTemplate.CORNELL.name
            ),
            NoteEntity(
                id = 2L,
                title = "Night Sketch",
                body = "Dark canvas diagram.",
                inkStrokesJson = "[]",
                updatedAt = 1700000200000L,
                folder = "Design",
                isPinned = false,
                paperTemplate = PaperTemplate.DARK.name
            )
        )

        val encoded = BackupCodec.encode(notes, emptyList(), exportedAt = 1700000300000L)
        val decoded = BackupCodec.decode(encoded)

        assertEquals(notes, decoded.notes)
        assertEquals("Work", decoded.notes[0].folder)
        assertTrue(decoded.notes[0].isPinned)
        assertEquals(PaperTemplate.CORNELL.name, decoded.notes[0].paperTemplate)
        assertEquals("Design", decoded.notes[1].folder)
        assertFalse(decoded.notes[1].isPinned)
        assertEquals(PaperTemplate.DARK.name, decoded.notes[1].paperTemplate)
    }

    @Test
    fun backupCodec_restoresLegacyV1JsonWithOrganizationDefaultsAndValidChecksum() {
        val legacyNote = NoteEntity(
            id = 7L,
            title = "Legacy v1 Note",
            body = "Created before schema v3.",
            inkStrokesJson = "[]",
            updatedAt = 1700000007000L
        )
        val legacyChecksum = BackupCodec.computeChecksum(listOf(legacyNote), emptyList())

        val legacyJson = JSONObject().apply {
            put("app", BackupCodec.APP_IDENTIFIER)
            put("schemaVersion", 1)
            put("exportedAt", 1700000008000L)
            put("noteCount", 1)
            put("attachmentCount", 0)
            put("checksum", legacyChecksum)
            put(
                "notes",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", legacyNote.id)
                        put("title", legacyNote.title)
                        put("body", legacyNote.body)
                        put("inkStrokesJson", legacyNote.inkStrokesJson)
                        put("updatedAt", legacyNote.updatedAt)
                    }
                )
            )
            put("attachments", JSONArray())
        }.toString(2)

        val decoded = BackupCodec.decode(legacyJson)
        assertEquals(1, decoded.notes.size)
        val restored = decoded.notes.single()
        assertEquals(legacyNote.id, restored.id)
        assertEquals(legacyNote.title, restored.title)
        assertEquals(legacyNote.body, restored.body)
        assertEquals("General", restored.folder)
        assertFalse(restored.isPinned)
        assertEquals(PaperTemplate.RULED.name, restored.paperTemplate)
    }
}

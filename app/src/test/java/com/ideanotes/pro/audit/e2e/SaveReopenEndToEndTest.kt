package com.ideanotes.pro.audit.e2e

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveReopenEndToEndTest {
    private val a = NoteEntity(
        id = 1L, title = "First", body = "Saved", folder = "Work",
        inkStrokesJson = StrokeJsonCodec.encode(emptyList()),
        isPinned = true, paperTemplate = "GRID", isPaged = true
    )
    private val b = NoteEntity(id = 2L, title = "Second", body = "Leave this alone")
    private val store = InMemoryNoteRepository(listOf(a, b))

    private fun TestScope.editor(repository: NoteRepository) = NotesCoordinator(
        repository = repository,
        recognizer = object : HandwritingRecognitionService {
            override val languageTag = "en-US"
            override suspend fun ensureModelDownloaded() = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>) = Result.success("")
        },
        aiService = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String, noteBody: String, userPrompt: String
            ) = Result.success("")
        },
        computeDispatcher = StandardTestDispatcher(testScheduler)
    )

    private fun assertActive(editor: NotesCoordinator, expected: NoteEntity) {
        val state = editor.uiState.value
        assertEquals(expected.id, state.activeNoteId)
        assertEquals(expected.title, state.title)
        assertEquals(expected.body, state.body)
        assertEquals(expected.folder, state.folder)
        assertEquals(expected.isPinned, state.isPinned)
        assertEquals(expected.paperTemplate, state.paperTemplate.name)
        assertEquals(expected.isPaged, state.isPaged)
        assertFalse(editor.hasPendingAutosave)
    }

    private suspend fun TestScope.verifyReopened(expectedA: NoteEntity, vararg others: NoteEntity) {
        // Use the original store directly. A coordinator's in-memory UI cannot mask a missed save.
        val reopened = editor(store)
        val savedA = requireNotNull(store.getNoteById(a.id))
        val expected = listOf(expectedA.copy(updatedAt = savedA.updatedAt), *others)
        assertEquals(expected.size, store.getAllNotesSnapshot().size)
        for (note in expected) {
            assertEquals(note, reopened.selectNoteByIdAsync(note.id))
            assertActive(reopened, note)
        }
    }

    @Test
    fun switchingNotes_keepsEditsMadeDuringTheOutgoingFlushAfterReopen() = runTest {
        val writing = CompletableDeferred<NoteEntity>()
        val resume = CompletableDeferred<Unit>()
        val repository = object : NoteRepository by store {
            override suspend fun updateNote(note: NoteEntity) {
                writing.complete(note)
                resume.await()
                store.updateNote(note)
            }
        }
        val current = editor(repository)
        current.selectNoteByIdAsync(a.id)
        current.updateBodyInMemory("Draft")
        val switching = async {
            current.flushPendingAutosave()
            current.selectNoteByIdAsync(b.id)
        }
        assertEquals("Draft", writing.await().body)
        val latest = a.copy(title = "Final", body = "Draft\nLast line")
        current.updateTitleInMemory(latest.title)
        current.updateBodyInMemory(latest.body)
        assertTrue(current.hasPendingAutosave)
        resume.complete(Unit)

        assertEquals(b, switching.await())
        assertActive(current, b)
        verifyReopened(latest, b)
    }

    @Test
    fun creatingNote_keepsLateEditsOnThePreviousNoteAfterReopen() = runTest {
        val inserting = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val repository = object : NoteRepository by store {
            override suspend fun insertNote(note: NoteEntity): Long {
                inserting.complete(Unit)
                resume.await()
                return store.insertNote(note)
            }
        }
        val current = editor(repository)
        current.selectNoteByIdAsync(a.id)
        val creating = async { current.createNewNote("Third", "Separate content") }
        inserting.await()
        val latest = a.copy(body = "Typed while waiting for insert")
        current.updateBodyInMemory(latest.body)
        assertTrue(current.hasPendingAutosave)
        resume.complete(Unit)

        val created = creating.await()
        assertEquals("Third", created.title)
        assertEquals("Separate content", created.body)
        assertActive(current, created)
        verifyReopened(latest, b, created)
    }
}

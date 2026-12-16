package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.data.NoteSummary
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ui.MarkdownArchive
import com.ideanotes.pro.ui.NotesCoordinator
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MarkdownArchiveTest {
    private fun entries(archive: MarkdownArchive): Map<String, String> {
        val output = ByteArrayOutputStream()
        archive.writeTo(output)
        return ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes().decodeToString())
                }
            }
        }
    }

    @Test fun portableUniquePathsPreserveTextAndSurviveLaterEdits() {
        val titles = listOf("A", "a", "A (2)", "..", "nul", "COM1.foo", "a/b", "a\\b",
            "é", "e\u0301", "👋".repeat(60), "👋".repeat(60), "Hello")
        val notes = titles.mapIndexed { i, title ->
            NoteSummary.fromEntity(NoteEntity(id = i.toLong(), title = title,
                folder = if (i == 12) "Study" else "../bad", body = "こんにちは $i\r\n "))
        }.toMutableList()
        val archive = MarkdownArchive(notes)
        notes.clear()
        val files = entries(archive)
        assertEquals(titles.size, files.keys.map { it.uppercase() }.toSet().size)
        assertTrue(files.keys.all { path ->
            path.count { it == '/' } == 1 && !path.startsWith(".") && !path.contains('\\') &&
                path.endsWith(".md") && path.substringAfter('/').toByteArray().size <= 255
        })
        assertTrue(files.keys.any { it.endsWith("/_nul.md") })
        assertTrue(files.keys.any { it.endsWith("/_COM1.foo.md") })
        assertEquals("# Hello\n\nこんにちは 12\r\n ", files["Study/Hello.md"])
    }

    @Test fun writingFailureCannotBeReportedAsSuccess() {
        val archive = MarkdownArchive(listOf(NoteSummary.fromEntity(NoteEntity())))
        assertThrows(IOException::class.java) {
            archive.writeTo(object : OutputStream() {
                override fun write(b: Int) { throw IOException("No space") }
            })
        }
    }

    @Test fun failedFlushPreservesDraftAndSuccessfulSnapshotContainsAllFolders() = runTest {
        val first = NoteEntity(1, "One", "old")
        val db = InMemoryNoteRepository(listOf(first, NoteEntity(2, "Two", "two", folder = "Work")))
        var fail = true
        val source = object : NoteRepository by db {
            override suspend fun updateNote(note: NoteEntity) {
                if (fail) throw IOException("Unavailable")
                db.updateNote(note)
            }
        }
        val editor = NotesCoordinator(
            repository = source,
            recognizer = object : HandwritingRecognitionService {
                override val languageTag = "en-US"
                override suspend fun ensureModelDownloaded() = Result.success(Unit)
                override suspend fun recognize(strokes: List<InkStroke>) = Result.success("")
            },
            aiService = object : AiAssistantService {
                override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String) =
                    Result.success("")
            },
            computeDispatcher = StandardTestDispatcher(testScheduler)
        )
        editor.selectNote(first)
        editor.updateBodyInMemory("unsaved")
        assertTrue(runCatching { editor.markdownSnapshot() }.exceptionOrNull() is IOException)
        assertTrue(editor.hasPendingAutosave)
        fail = false
        val archive = MarkdownArchive(editor.markdownSnapshot())
        editor.updateBody("later edit")
        val files = entries(archive)
        assertEquals("# One\n\nunsaved", files["General/One.md"])
        assertEquals("# Two\n\ntwo", files["Work/Two.md"])
        assertEquals("later edit", db.getNoteById(1)?.body)
    }
}

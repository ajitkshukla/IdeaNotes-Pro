package com.ideanotes.pro.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class RoomRestoreTest {
    private val note = NoteEntity(id = 1, title = "Local")
    private val memo = AttachmentEntity(10, 1, "AUDIO", "content://memo", "Memo")

    private fun withDatabase(check: suspend (NoteDao) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            db.openHelper.writableDatabase.query("PRAGMA foreign_keys").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            runBlocking {
                val dao = db.noteDao()
                dao.insertNote(note)
                dao.insertAttachment(memo)
                check(dao)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun folderCopyRejectsExistingIdsAndRollsBackEarlierRows() = withDatabase { dao ->
        val repo = RoomNoteRepository(dao)
        val error = runCatching {
            repo.insertFolderCopies { listOf(NoteEntity(title = "new"), note.copy(title = "overwrite")) }
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(listOf(note), dao.getAllNotesSnapshot())
        assertEquals(listOf(memo), dao.getAllAttachmentsSnapshot())
        assertEquals(2, repo.insertFolderCopies { listOf(NoteEntity(title = "one"), NoteEntity(title = "two")) })
        assertEquals(3, dao.getAllNotesSnapshot().size)
        assertEquals(note, dao.getNoteById(note.id))
        assertEquals(listOf(memo), dao.getAllAttachmentsSnapshot())
    }

    @Test
    fun roomRejectsRecognitionOnMovedOrAlreadyEditedTable() = withDatabase { dao ->
        val repo = RoomNoteRepository(dao)
        val original = CanvasTableData.create(2, 2)
        val id = repo.addCanvasTable(note.id, original, 1.5f, 2f, 300f, 180f)
        suspend fun table() = repo.getAttachmentsForNote(note.id).single { it.id == id }
        val before = table()
        repo.updateAttachmentGeometry(id, 20.5f, 2f, 300f, 180f)
        val moved = table()
        val recognized = original.withCellText(0, 0, "accepted")
        assertEquals(false, repo.commitTableRecognition(before, recognized))
        assertEquals(moved, table())
        assertTrue(repo.commitTableRecognition(moved, recognized))
        assertEquals(false, repo.commitTableRecognition(moved, original))
        assertEquals(recognized, CanvasTableData.decode(table().uriOrUrl))
    }

    @Test
    fun concurrentExportsObserveMatchingNoteAndMemoVersions() = withDatabase { dao ->
        val repo = RoomNoteRepository(dao)
        suspend fun publish(version: Int) {
            repo.restoreSnapshot(
                listOf(note.copy(title = "Version $version")),
                listOf(memo.copy(label = "Version $version"))
            )
        }
        publish(0)
        coroutineScope {
            launch { for (version in 1..20) publish(version) }
            repeat(20) {
                val snapshot = repo.getBackupSnapshot()
                assertEquals(snapshot.notes.single().title, snapshot.attachments.single().label)
            }
        }
        val final = repo.getBackupSnapshot()
        assertEquals("Version 20", final.notes.single().title)
        assertEquals("Version 20", final.attachments.single().label)
    }

    @Test
    fun olderBackupPreservesNewMemo() = withDatabase { dao ->
        val restored = note.copy(title = "Restored")
        dao.restoreSnapshotAtomic(listOf(restored), emptyList())
        assertEquals(restored, dao.getNoteById(1))
        assertEquals(listOf(memo), dao.getAllAttachmentsSnapshot())
    }

    @Test
    fun wrongOwnerRollsBackAllChanges() = withDatabase { dao ->
        val error = runCatching {
            dao.restoreSnapshotAtomic(
                listOf(note.copy(title = "Changed"), NoteEntity(id = 2)),
                listOf(memo.copy(id = 11), memo.copy(noteId = 2))
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(listOf(note), dao.getAllNotesSnapshot())
        assertEquals(listOf(memo), dao.getAllAttachmentsSnapshot())
    }

    @Test
    fun orphanRollsBackAllChanges() = withDatabase { dao ->
        val error = runCatching {
            dao.restoreSnapshotAtomic(
                listOf(note.copy(title = "Changed")),
                listOf(memo.copy(label = "Updated"), memo.copy(id = 11, noteId = 99))
            )
        }.exceptionOrNull()
        assertTrue(error is SQLiteConstraintException)
        assertEquals(listOf(note), dao.getAllNotesSnapshot())
        assertEquals(listOf(memo), dao.getAllAttachmentsSnapshot())
    }
}

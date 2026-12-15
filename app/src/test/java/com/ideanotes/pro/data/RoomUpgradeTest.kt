package com.ideanotes.pro.data

import android.content.Context
import androidx.room.Room
import com.ideanotes.pro.ink.StrokeJsonCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class RoomUpgradeTest {
    @Test fun upgradeFromV1() = checkUpgrade(1)
    @Test fun upgradeFromV2() = checkUpgrade(2)
    @Test fun upgradeFromV3() = checkUpgrade(3)

    // Reconstructed fixtures. Historical Room schema exports are unavailable.
    // Never use the migrations under test to prepare the starting database.
    private fun checkUpgrade(version: Int) {
        val context = RuntimeEnvironment.getApplication()
        val name = "fixture-v$version.db"
        val ink = """{"v":1,"strokes":[{"c":4278190080,"w":3,"h":false,"pts":[{"x":1,"y":2,"t":3,"p":0.5},{"x":4,"y":5,"t":6,"p":1}]}]}"""
        val note = NoteEntity(
            id = 41, title = "Plan Ω", body = "Owner's draft\n第二行", updatedAt = 1234,
            inkStrokesJson = ink, folder = if (version >= 3) "Work" else "General",
            isPinned = version >= 3, paperTemplate = if (version >= 3) "GRID" else "RULED"
        )
        val image = AttachmentEntity(57, note.id, "IMAGE", "content://fixture/image", "Sketch", 1235)
        val expectedImage = if (version == 1) image else image.copy(
            posX = 2.5f, posY = 3f, widthDp = 400f, heightDp = 256f,
            cropLeft = 0.125f, cropTop = 0.25f, cropRight = 0.75f, cropBottom = 0.875f
        )
        val organization = if (version < 3) "" else """
            , folder TEXT NOT NULL DEFAULT 'General', isPinned INTEGER NOT NULL DEFAULT 0,
            paperTemplate TEXT NOT NULL DEFAULT 'RULED'
        """
        val geometry = if (version < 2) "" else """
            , posX REAL NOT NULL DEFAULT -1, posY REAL NOT NULL DEFAULT -1,
            widthDp REAL NOT NULL DEFAULT 320, heightDp REAL NOT NULL DEFAULT 240,
            cropLeft REAL NOT NULL DEFAULT 0, cropTop REAL NOT NULL DEFAULT 0,
            cropRight REAL NOT NULL DEFAULT 1, cropBottom REAL NOT NULL DEFAULT 1
        """
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("""
                CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL, body TEXT NOT NULL, inkStrokesJson TEXT NOT NULL,
                updatedAt INTEGER NOT NULL $organization)
            """)
            db.execSQL("""
                CREATE TABLE attachments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                noteId INTEGER NOT NULL, type TEXT NOT NULL, uriOrUrl TEXT NOT NULL,
                label TEXT NOT NULL, createdAt INTEGER NOT NULL $geometry,
                FOREIGN KEY(noteId) REFERENCES notes(id) ON DELETE CASCADE)
            """)
            db.execSQL("CREATE INDEX index_attachments_noteId ON attachments(noteId)")
            db.execSQL(
                "INSERT INTO notes(id,title,body,inkStrokesJson,updatedAt) VALUES (41,?,?,?,1234)",
                arrayOf(note.title, note.body, ink)
            )
            db.execSQL("""
                INSERT INTO attachments(id,noteId,type,uriOrUrl,label,createdAt)
                VALUES (57,41,'IMAGE','content://fixture/image','Sketch',1235)
            """)
            if (version >= 2) db.execSQL("""
                UPDATE attachments SET posX=2.5, posY=3, widthDp=400, heightDp=256,
                cropLeft=0.125, cropTop=0.25, cropRight=0.75, cropBottom=0.875
            """)
            if (version >= 3) db.execSQL("UPDATE notes SET folder='Work', isPinned=1, paperTemplate='GRID'")
            db.version = version
        }

        try {
            // A second open verifies the committed database, including Room's identity hash.
            repeat(2) {
                val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
                    .build()
                try {
                    val sqlite = room.openHelper.writableDatabase
                    assertEquals(4, sqlite.version)
                    sqlite.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
                    sqlite.query("PRAGMA integrity_check").use {
                        assertTrue(it.moveToFirst())
                        assertEquals("ok", it.getString(0))
                    }
                    runBlocking {
                        val dao = room.noteDao()
                        val stored = dao.getAllNotesSnapshot().single()
                        assertEquals(note, stored)
                        assertEquals(2, StrokeJsonCodec.decode(stored.inkStrokesJson).single().points.size)
                        assertEquals(listOf(expectedImage), dao.getAllAttachmentsSnapshot())
                    }
                } finally {
                    room.close()
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}

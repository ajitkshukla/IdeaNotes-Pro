package com.ideanotes.pro.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [NoteEntity::class, AttachmentEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE attachments ADD COLUMN posX REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN posY REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN widthDp REAL NOT NULL DEFAULT 320.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN heightDp REAL NOT NULL DEFAULT 240.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN cropLeft REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN cropTop REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN cropRight REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE attachments ADD COLUMN cropBottom REAL NOT NULL DEFAULT 1.0")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN folder TEXT NOT NULL DEFAULT 'General'")
                db.execSQL("ALTER TABLE notes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN paperTemplate TEXT NOT NULL DEFAULT 'RULED'")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isPaged INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "idea_notes_pro.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

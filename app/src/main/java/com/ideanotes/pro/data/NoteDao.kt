package com.ideanotes.pro.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNotesSnapshot(): List<NoteEntity>

    @Query("SELECT id, title, body, updatedAt, folder, isPinned, paperTemplate, isPaged FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeNoteSummaries(): Flow<List<NoteSummary>>

    @Query("SELECT id, title, body, updatedAt, folder, isPinned, paperTemplate, isPaged FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNoteSummariesSnapshot(): List<NoteSummary>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getNoteById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeAttachments(noteId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY createdAt DESC")
    suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments ORDER BY createdAt DESC")
    suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: AttachmentEntity): Long

    @Update
    suspend fun updateAttachment(attachment: AttachmentEntity)

    @Query("UPDATE attachments SET posX = :posX, posY = :posY, widthDp = :widthDp, heightDp = :heightDp WHERE id = :id")
    suspend fun updateAttachmentGeometry(id: Long, posX: Float, posY: Float, widthDp: Float, heightDp: Float)

    @Query("UPDATE attachments SET uriOrUrl = :uriOrUrl, label = :label WHERE id = :id")
    suspend fun updateAttachmentContent(id: Long, uriOrUrl: String, label: String)

    @Query("""
        UPDATE attachments SET uriOrUrl = :replacement
        WHERE id = :id AND noteId = :noteId AND type = 'TABLE'
          AND createdAt = :createdAt AND uriOrUrl = :original
          AND posX = :x AND posY = :y AND widthDp = :width AND heightDp = :height
    """)
    suspend fun commitTableRecognition(
        id: Long, noteId: Long, createdAt: Long, original: String, replacement: String,
        x: Float, y: Float, width: Float, height: Float
    ): Int

    @Delete
    suspend fun deleteAttachment(attachment: AttachmentEntity)

    // A concurrent cascade delete must not split a note from its attachments during export.
    @Transaction
    suspend fun getBackupSnapshot(): BackupSnapshot =
        BackupSnapshot(getAllNotesSnapshot(), getAllAttachmentsSnapshot())

    // REPLACE deletes the existing parent and cascades to its newer attachments.
    @Upsert
    suspend fun mergeRestoredNotes(notes: List<NoteEntity>)

    @Query("SELECT noteId FROM attachments WHERE id = :id")
    suspend fun attachmentOwner(id: Long): Long?

    @Transaction
    suspend fun restoreSnapshotAtomic(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ) {
        mergeRestoredNotes(notes)
        for (attachment in attachments) {
            requireSameOwner(attachmentOwner(attachment.id), attachment)
            insertAttachment(attachment)
        }
    }
}

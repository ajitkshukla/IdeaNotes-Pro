package com.ideanotes.pro.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AttachmentType {
    IMAGE, VIDEO, AUDIO, LINK, TEXT_BOX, TABLE, PDF_DOCUMENT
}

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("noteId")]
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val noteId: Long,
    val type: String,
    val uriOrUrl: String,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
    val posX: Float = -1f,
    val posY: Float = -1f,
    val widthDp: Float = 320f,
    val heightDp: Float = 240f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f
)

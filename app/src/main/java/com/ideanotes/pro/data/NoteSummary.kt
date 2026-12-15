package com.ideanotes.pro.data

data class NoteSummary(
    val id: Long,
    val title: String,
    val body: String,
    val updatedAt: Long,
    val folder: String,
    val isPinned: Boolean,
    val paperTemplate: String,
    val isPaged: Boolean
) {
    companion object {
        fun fromEntity(note: NoteEntity): NoteSummary = NoteSummary(
            id = note.id,
            title = note.title,
            body = note.body,
            updatedAt = note.updatedAt,
            folder = note.folder,
            isPinned = note.isPinned,
            paperTemplate = note.paperTemplate,
            isPaged = note.isPaged
        )
    }
}

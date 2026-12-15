package com.ideanotes.pro.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PaperTemplate(val label: String) {
    RULED("Ruled"),
    GRID("Grid"),
    DOTS("Dot Grid"),
    BLANK("Blank"),
    CORNELL("Cornell"),
    DARK("Dark");

    companion object {
        fun fromName(name: String): PaperTemplate =
            values().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: RULED
    }
}

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val body: String = "",
    val inkStrokesJson: String = "[]",
    val updatedAt: Long = System.currentTimeMillis(),
    val folder: String = "General",
    val isPinned: Boolean = false,
    val paperTemplate: String = PaperTemplate.RULED.name,
    val isPaged: Boolean = false
)

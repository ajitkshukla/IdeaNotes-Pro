package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ui.NoteSearch
import org.junit.Assert.*
import org.junit.Test

class NoteSearchTest {
    private val note = NoteEntity(title = "Field notes", body = "Walk by the river #Travel", folder = "Trips")

    @Test fun termsMaySpanTitleAndBody() {
        assertTrue(NoteSearch("  RIVER   field ", "All", null).matches(note))
        assertFalse(NoteSearch("river sea", "All", null).matches(note))
    }

    @Test fun textFolderAndTagMustAllMatch() {
        assertTrue(NoteSearch("walk", "trips", "#travel").matches(note))
        assertFalse(NoteSearch("walk", "Home", "#travel").matches(note))
        assertFalse(NoteSearch("walk", "Trips", "#work").matches(note))
        assertTrue(NoteSearch("  ", "All", null).matches(note))
    }

    @Test fun bodyMatchIsVisibleEvenInLongNotes() {
        val body = "intro ".repeat(1000) + "\n\nriver\nwalk"
        val preview = NoteSearch("river", "All", null).preview(body)
        assertTrue(preview.startsWith("…"))
        assertTrue(preview.endsWith("river walk"))
        assertTrue(preview.length <= 145)
    }

    @Test fun previewDoesNotSplitEmojiAtTheBoundary() {
        val body = "x".repeat(143) + "🌱"
        assertEquals("x".repeat(143), NoteSearch("", "All", null).preview(body))
    }
}

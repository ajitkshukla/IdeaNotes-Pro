package com.ideanotes.pro.ui

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferencePreviewTest {
    @Test
    fun switchingNotesCannotShowAttachmentsFromThePreviousSelection() {
        val old = AttachmentEntity(1, 10, "IMAGE", "content://old", "Old")
        val current = old.copy(id = 2, noteId = 11, type = "image", uriOrUrl = "content://new")
        val text = current.copy(id = 3, type = "TEXT_BOX", uriOrUrl = "Draft")
        val items = listOf(old, current, text, current.copy(id = 4, uriOrUrl = " "))
        assertTrue(items.forPreview(null, AttachmentType.IMAGE).isEmpty())
        assertTrue(items.forPreview(12, AttachmentType.IMAGE).isEmpty())
        assertEquals(listOf(current), items.forPreview(11, AttachmentType.IMAGE))
        assertEquals(listOf(text), items.forPreview(11, AttachmentType.TEXT_BOX))
    }
}

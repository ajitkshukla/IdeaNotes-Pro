package com.ideanotes.pro.ui

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType

internal fun List<AttachmentEntity>.forPreview(noteId: Long?, type: AttachmentType) =
    filter { it.noteId == noteId && it.type.equals(type.name, ignoreCase = true) && it.uriOrUrl.isNotBlank() }

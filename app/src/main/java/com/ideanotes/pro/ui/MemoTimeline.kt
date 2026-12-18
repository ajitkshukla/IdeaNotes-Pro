package com.ideanotes.pro.ui

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.ink.InkStroke
import java.io.File

internal data class MemoTimeline(val attachment: AttachmentEntity, val strokes: List<InkStroke>)

// Resolve only known attachments. A cue or restored JSON cannot supply a playback URI.
internal fun memoTimelines(
    filesDir: File, owner: Long, attachments: List<AttachmentEntity>, strokes: List<InkStroke>
): List<MemoTimeline> {
    val byName = strokes.filter { it.memoCue?.isValid == true && it.points.isNotEmpty() }
        .groupBy { it.memoCue!!.fileName }
    if (byName.isEmpty()) return emptyList()
    val directory = File(filesDir, "audio_notes")
    return attachments.asSequence()
        .filter { it.noteId == owner && it.type == AttachmentType.AUDIO.name }
        .distinctBy { it.uriOrUrl }
        .mapNotNull { audio ->
            val file = File(audio.uriOrUrl)
            val matches = byName[file.name] ?: return@mapNotNull null
            if (audio.uriOrUrl != File(directory, file.name).absolutePath) return@mapNotNull null
            val readable = runCatching {
                file.canonicalFile == File(filesDir.canonicalFile, "audio_notes/${file.name}") &&
                    file.isFile && file.canRead() && file.length() > 0L
            }.getOrDefault(false)
            if (readable) MemoTimeline(audio, matches.sortedBy { it.memoCue!!.offsetMs }) else null
        }.sortedByDescending { it.attachment.createdAt }.toList()
}

internal fun memoTime(ms: Int): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

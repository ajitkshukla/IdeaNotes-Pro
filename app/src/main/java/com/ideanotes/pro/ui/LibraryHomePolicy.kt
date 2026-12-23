package com.ideanotes.pro.ui

import com.ideanotes.pro.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class LibrarySortMode(val label: String) {
    RECENT("Recent"),
    TITLE("Title A–Z")
}

/**
 * Pure formatting, metadata, and sorting helpers for the IdeaNotes Pro Library Home view.
 */
object LibraryHomePolicy {

    private val openTaskRegex = Regex("""(?m)^\s*[-*]\s*\[\s]""")

    fun greetingForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    fun formatHeaderDate(nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat("EEEE, MMM d", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(nowMillis))
    }

    fun formatRelativeTimestamp(
        updatedAtMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (updatedAtMillis <= 0L) return ""
        val deltaMs = (nowMillis - updatedAtMillis).coerceAtLeast(0L)
        val deltaMinutes = deltaMs / 60_000L
        if (deltaMinutes < 1L) return "Just now"
        if (deltaMinutes < 60L) return "${deltaMinutes}m ago"

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val noteCal = Calendar.getInstance(timeZone).apply { timeInMillis = updatedAtMillis }

        val sameYear = nowCal.get(Calendar.YEAR) == noteCal.get(Calendar.YEAR)
        val sameDay = sameYear && nowCal.get(Calendar.DAY_OF_YEAR) == noteCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) {
            val timeFmt = SimpleDateFormat("h:mm a", Locale.US).apply { this.timeZone = timeZone }
            return "Today · ${timeFmt.format(Date(updatedAtMillis))}"
        }

        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val isYesterday = yesterdayCal.get(Calendar.YEAR) == noteCal.get(Calendar.YEAR) &&
            yesterdayCal.get(Calendar.DAY_OF_YEAR) == noteCal.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return "Yesterday"

        val datePattern = if (sameYear) "MMM d" else "MMM d, yyyy"
        val dateFmt = SimpleDateFormat(datePattern, Locale.US).apply { this.timeZone = timeZone }
        return dateFmt.format(Date(updatedAtMillis))
    }

    fun hasHandwriting(inkStrokesJson: String): Boolean {
        val trimmed = inkStrokesJson.trim()
        return trimmed.length > 2 && trimmed != "[]"
    }

    fun countOpenTasks(body: String): Int {
        if (body.isBlank() || !body.contains('[')) return 0
        return openTaskRegex.findAll(body).count()
    }

    fun sortAndPartition(
        notes: List<NoteEntity>,
        sortMode: LibrarySortMode
    ): Pair<List<NoteEntity>, List<NoteEntity>> {
        val comparator = when (sortMode) {
            LibrarySortMode.RECENT -> compareByDescending<NoteEntity> { it.updatedAt }
                .thenBy { it.id }
            LibrarySortMode.TITLE -> compareBy<NoteEntity> {
                it.title.trim().ifBlank { "Untitled Note" }.lowercase(Locale.ROOT)
            }.thenByDescending { it.updatedAt }
                .thenBy { it.id }
        }
        val pinned = notes.filter { it.isPinned }.sortedWith(comparator)
        val unpinned = notes.filterNot { it.isPinned }.sortedWith(comparator)
        return pinned to unpinned
    }

    internal fun buildCardSnippet(note: NoteEntity, search: NoteSearch): String = when {
        note.body.isNotBlank() -> search.preview(note.body)
        hasHandwriting(note.inkStrokesJson) -> "Handwriting or sketch"
        else -> "Empty note — tap to write"
    }
}

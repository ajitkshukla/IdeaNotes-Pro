package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ui.DisplayLabelPolicy
import com.ideanotes.pro.ui.LibraryHomePolicy
import com.ideanotes.pro.ui.LibrarySortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class V3911PolishTest {

    @Test
    fun formatCount_handlesZeroSingularAndPlural() {
        assertEquals("0 notes", DisplayLabelPolicy.formatCount(0, "note"))
        assertEquals("1 note", DisplayLabelPolicy.formatCount(1, "note"))
        assertEquals("5 notes", DisplayLabelPolicy.formatCount(5, "note"))
        assertEquals("1 page", DisplayLabelPolicy.formatCount(1, "page"))
        assertEquals("520 pages", DisplayLabelPolicy.formatCount(520, "page"))
    }

    @Test
    fun formatLibrarySummary_usesSingularAndClampsFolders() {
        assertEquals("1 note · 1 folder", DisplayLabelPolicy.formatLibrarySummary(1, 0))
        assertEquals("1 note · 5 folders", DisplayLabelPolicy.formatLibrarySummary(1, 5))
        assertEquals("5 notes · 1 folder", DisplayLabelPolicy.formatLibrarySummary(5, 1))
        assertEquals("5 notes · 4 folders", DisplayLabelPolicy.formatLibrarySummary(5, 4))
    }

    @Test
    fun formatPdfLabel_andGraphSummary_pluralizeAccurately() {
        assertEquals("qa_sample.pdf (1 page)", DisplayLabelPolicy.formatPdfLabel("qa_sample.pdf", 1))
        assertEquals("Textbook.pdf (520 pages)", DisplayLabelPolicy.formatPdfLabel("Textbook.pdf", 520))
        assertEquals("1 note · 1 link", DisplayLabelPolicy.formatGraphSummary(1, 1))
        assertEquals("6 notes · 0 links", DisplayLabelPolicy.formatGraphSummary(6, 0))
    }

    @Test
    fun libraryHomePolicy_greetingAndRelativeTimestamps() {
        assertEquals("Good morning", LibraryHomePolicy.greetingForHour(8))
        assertEquals("Good afternoon", LibraryHomePolicy.greetingForHour(14))
        assertEquals("Good evening", LibraryHomePolicy.greetingForHour(21))

        val tz = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 22, 15, 30, 0) }.timeInMillis
        val sameDay = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 22, 9, 5, 0) }.timeInMillis
        val yesterday = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 21, 18, 0, 0) }.timeInMillis
        val earlierYear = Calendar.getInstance(tz).apply { set(2025, Calendar.MARCH, 4, 12, 0, 0) }.timeInMillis

        assertEquals("Just now", LibraryHomePolicy.formatRelativeTimestamp(now - 20_000L, now, tz))
        assertEquals("12m ago", LibraryHomePolicy.formatRelativeTimestamp(now - 12 * 60_000L, now, tz))
        assertEquals("Today · 9:05 AM", LibraryHomePolicy.formatRelativeTimestamp(sameDay, now, tz))
        assertEquals("Yesterday", LibraryHomePolicy.formatRelativeTimestamp(yesterday, now, tz))
        assertEquals("Mar 4, 2025", LibraryHomePolicy.formatRelativeTimestamp(earlierYear, now, tz))
    }

    @Test
    fun libraryHomePolicy_metadataAndPartitionSorting() {
        assertFalse(LibraryHomePolicy.hasHandwriting(""))
        assertFalse(LibraryHomePolicy.hasHandwriting("[]"))
        assertTrue(LibraryHomePolicy.hasHandwriting("[{\"points\":[]}]"))

        val body = "- [ ] Buy milk\n- [x] Done\n* [ ] Study chapter 2\nplain text"
        assertEquals(2, LibraryHomePolicy.countOpenTasks(body))

        val notes = listOf(
            NoteEntity(id = 1L, title = "Zeta", updatedAt = 100L, isPinned = false),
            NoteEntity(id = 2L, title = "Alpha", updatedAt = 300L, isPinned = false),
            NoteEntity(id = 3L, title = "Beta", updatedAt = 200L, isPinned = true),
            NoteEntity(id = 4L, title = "Aardvark", updatedAt = 50L, isPinned = true)
        )

        val (recentPinned, recentOther) = LibraryHomePolicy.sortAndPartition(notes, LibrarySortMode.RECENT)
        assertEquals(listOf(3L, 4L), recentPinned.map { it.id })
        assertEquals(listOf(2L, 1L), recentOther.map { it.id })

        val (alphaPinned, alphaOther) = LibraryHomePolicy.sortAndPartition(notes, LibrarySortMode.TITLE)
        assertEquals(listOf(4L, 3L), alphaPinned.map { it.id })
        assertEquals(listOf(2L, 1L), alphaOther.map { it.id })
    }
}

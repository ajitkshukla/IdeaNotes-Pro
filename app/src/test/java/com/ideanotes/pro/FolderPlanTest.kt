package com.ideanotes.pro

import com.ideanotes.pro.data.NoteSummary
import com.ideanotes.pro.ui.FolderFile
import com.ideanotes.pro.ui.FolderPlan
import com.ideanotes.pro.ui.planFolder
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class FolderPlanTest {
    private val source = FolderFile("Trip/Day 1", "Café", "# Café\r\n\r\n[[Plan]]  \r\n")

    private fun notes(files: List<FolderFile>) = files.mapIndexed { id, file ->
        NoteSummary(id.toLong(), file.title, file.body, 0, file.folder, false, "RULED", false)
    }

    @Test fun exactTextIsRequiredEvenAfterCaseAndCanonicalNormalization() {
        val previous = source.copy(folder = " trip/day 1 ", title = "CAFE\u0301")
        val changed = source.copy(body = source.body.trimEnd())
        val result = planFolder(listOf(source, changed), notes(listOf(previous)))
        assertEquals(1, result.duplicates)
        assertTrue(result.additions.isEmpty())
        assertEquals(listOf(changed.copy(title = "Café (import 2)")), result.copies)
        assertTrue(source.body.endsWith("  \r\n"))
    }

    @Test fun repeatedImportSkipsNumberedCopiesEvenWhenSuffixSequenceHasGaps() {
        val prior = listOf(source.copy(body = "edited"), source.copy(title = "CAFÉ (IMPORT 2)", body = "old"))
        val result = planFolder(listOf(source, source), notes(prior))
        assertEquals(1, result.duplicates)
        assertEquals(listOf(source.copy(title = "Café (import 3)")), result.copies)
        val again = planFolder(listOf(source), notes(prior.take(1) + result.copies))
        assertEquals(FolderPlan(emptyList(), emptyList(), 1), again)
        val edited = result.copies.single().copy(body = "local change")
        assertEquals("Café (import 4)", planFolder(listOf(source), notes(prior + edited)).copies.single().title)
    }

    @Test fun incomingTitlesAreReservedAndCopiesCanBeSkippedWithoutLosingAdditions() {
        val natural = source.copy(title = "Café (import 2)")
        val previous = source.copy(body = "existing")
        val preview = planFolder(listOf(source, natural), notes(listOf(previous)))
        assertEquals(listOf(natural), preview.additions)
        assertEquals(listOf(source.copy(title = "Café (import 3)")), preview.copies)
        val afterSkip = planFolder(listOf(natural, source), notes(listOf(previous, natural)))
        assertEquals(1, afterSkip.duplicates)
        assertEquals(preview.copies, afterSkip.copies)
    }

    @Test fun nestedFilesKeepTheirOwnTextAndHaveUniqueWikiTitlesInAnyOrder() {
        val files = listOf(source, source.copy(folder = "Trip/Day 2"), source.copy(body = "new"))
        val result = planFolder(files, emptyList())
        assertEquals(result, planFolder(files.reversed(), emptyList()))
        assertEquals(0, result.duplicates)
        val all = result.additions + result.copies
        assertEquals(3, all.map { it.title.lowercase(Locale.ROOT) }.distinct().size)
        assertEquals(files.map { it.folder to it.body }.toSet(), all.map { it.folder to it.body }.toSet())
        assertEquals(FolderPlan(emptyList(), emptyList(), 3), planFolder(files, notes(all)))
    }

    @Test fun foldingCoversExpansionAndDoesNotChangeSourceStrings() {
        val file = source.copy(title = "Straße")
        val existing = notes(listOf(source.copy(title = "STRASSE", body = "other")))
        assertEquals(file.copy(title = "Straße (import 2)"), planFolder(listOf(file), existing).copies.single())
        assertEquals(FolderPlan(emptyList(), emptyList(), 0), planFolder(emptyList(), existing))
    }
}

package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2ProgressCodec
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.knowledge.ForceGraphLayoutEngine
import com.ideanotes.pro.knowledge.GraphNode
import com.ideanotes.pro.knowledge.KnowledgeGraph
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for STORY-10 extensions and knowledge graph engines:
 * [Sm2ProgressCodec], [FlashcardEngine], [TemplateEngine], [ForceGraphLayoutEngine],
 * and [KnowledgeGraphEngine.filterGraph].
 */
class Story10ExtensionsAndGraphUnitTest {

    // --- Sm2ProgressCodec ---

    @Test
    fun sm2ProgressCodec_roundTrip_preservesMultipleCardsAndSpecialCharacterKeys() {
        val specialKey = "note/42:\"quoted\"\\slash\nline\ttab"
        val original = linkedMapOf(
            "1_0" to Sm2State(
                repetitions = 3,
                intervalDays = 14,
                easeFactor = 2.6,
                nextReviewAtMillis = 1_700_500_000_000L
            ),
            specialKey to Sm2State(
                repetitions = 1,
                intervalDays = 6,
                easeFactor = 2.36,
                nextReviewAtMillis = 1_700_900_000_000L
            )
        )

        val encoded = Sm2ProgressCodec.encode(original)
        val decoded = Sm2ProgressCodec.decode(encoded)

        assertEquals(original.size, decoded.size)
        for ((key, expected) in original) {
            val actual = decoded[key]
            assertNotNull("Missing decoded entry for key=$key", actual)
            assertEquals(expected.repetitions, actual!!.repetitions)
            assertEquals(expected.intervalDays, actual.intervalDays)
            assertEquals(expected.easeFactor, actual.easeFactor, 1e-6)
            assertEquals(expected.nextReviewAtMillis, actual.nextReviewAtMillis)
        }
    }

    @Test
    fun sm2ProgressCodec_decodeAndEncode_handleMalformedJsonAndClampInvalidValues() {
        assertTrue(Sm2ProgressCodec.decode("").isEmpty())
        assertTrue(Sm2ProgressCodec.decode("   ").isEmpty())
        assertTrue(Sm2ProgressCodec.decode("not-valid-json").isEmpty())
        assertTrue(Sm2ProgressCodec.decode("{\"card1\":{\"repetitions\":1").isEmpty())
        assertTrue(Sm2ProgressCodec.decode("[1, 2, 3]").isEmpty())

        // Decode clamps negative reps, non-positive interval, low easeFactor, and negative timestamp
        val rawWithInvalidNumbers = """
            {
              "bad_card": {"repetitions": -4, "intervalDays": -2, "easeFactor": 0.4, "nextReviewAtMillis": -500},
              "skip_me": {"repetitions": "oops", "intervalDays": 1, "easeFactor": 2.5}
            }
        """.trimIndent()
        val decoded = Sm2ProgressCodec.decode(rawWithInvalidNumbers)
        assertEquals(1, decoded.size)
        val clamped = decoded["bad_card"]
        assertNotNull(clamped)
        assertEquals(0, clamped!!.repetitions)
        assertEquals(1, clamped.intervalDays)
        assertEquals(1.3, clamped.easeFactor, 1e-6)
        assertEquals(0L, clamped.nextReviewAtMillis)

        // Encode also sanitizes invalid values before serializing
        val encodedSanitized = Sm2ProgressCodec.encode(
            mapOf(
                "dirty" to Sm2State(
                    repetitions = -3,
                    intervalDays = 0,
                    easeFactor = Double.NaN,
                    nextReviewAtMillis = -10L
                )
            )
        )
        val roundTripped = Sm2ProgressCodec.decode(encodedSanitized)["dirty"]
        assertNotNull(roundTripped)
        assertEquals(0, roundTripped!!.repetitions)
        assertEquals(1, roundTripped.intervalDays)
        assertEquals(2.5, roundTripped.easeFactor, 1e-6)
        assertEquals(0L, roundTripped.nextReviewAtMillis)
    }

    // --- FlashcardEngine.review ---

    @Test
    fun flashcardEngine_review_computesNextReviewAtMillisForAllRatings() {
        val millisPerDay = 86_400_000L
        val now = 1_700_000_000_000L

        // First review from fresh state
        val fresh = Sm2State(repetitions = 0, intervalDays = 1, easeFactor = 2.5, nextReviewAtMillis = 0L)

        val again1 = FlashcardEngine.review(fresh, RecallRating.AGAIN, now)
        assertEquals(0, again1.repetitions)
        assertEquals(1, again1.intervalDays)
        assertEquals(now + 1L * millisPerDay, again1.nextReviewAtMillis)

        val hard1 = FlashcardEngine.review(fresh, RecallRating.HARD, now)
        assertEquals(1, hard1.repetitions)
        assertEquals(1, hard1.intervalDays)
        assertEquals(now + 1L * millisPerDay, hard1.nextReviewAtMillis)

        val good1 = FlashcardEngine.review(fresh, RecallRating.GOOD, now)
        assertEquals(1, good1.repetitions)
        assertEquals(1, good1.intervalDays)
        assertEquals(now + 1L * millisPerDay, good1.nextReviewAtMillis)

        val easy1 = FlashcardEngine.review(fresh, RecallRating.EASY, now)
        assertEquals(1, easy1.repetitions)
        assertEquals(4, easy1.intervalDays)
        assertEquals(now + 4L * millisPerDay, easy1.nextReviewAtMillis)

        // Second review (repetitions = 1) differentiates HARD / GOOD / EASY intervals
        val secondBase = Sm2State(repetitions = 1, intervalDays = 1, easeFactor = 2.5, nextReviewAtMillis = now)

        val again2 = FlashcardEngine.review(secondBase, RecallRating.AGAIN, now)
        assertEquals(0, again2.repetitions)
        assertEquals(now + 1L * millisPerDay, again2.nextReviewAtMillis)

        val hard2 = FlashcardEngine.review(secondBase, RecallRating.HARD, now)
        assertEquals(2, hard2.repetitions)
        assertEquals(5, hard2.intervalDays)
        assertEquals(now + 5L * millisPerDay, hard2.nextReviewAtMillis)

        val good2 = FlashcardEngine.review(secondBase, RecallRating.GOOD, now)
        assertEquals(2, good2.repetitions)
        assertEquals(6, good2.intervalDays)
        assertEquals(now + 6L * millisPerDay, good2.nextReviewAtMillis)

        val easy2 = FlashcardEngine.review(secondBase, RecallRating.EASY, now)
        assertEquals(2, easy2.repetitions)
        assertEquals(8, easy2.intervalDays)
        assertEquals(now + 8L * millisPerDay, easy2.nextReviewAtMillis)
    }

    // --- TemplateEngine.expandSlashCommandAtCursor ---

    @Test
    fun templateEngine_expandSlashCommandAtCursor_expandsMidDocumentAndPreservesTrailingText() {
        val templates = listOf(
            CustomTemplateExtension(
                id = "meet",
                name = "Meeting",
                slashCommand = "/meet",
                body = "# {{title}} ({{date}} {{time}}) [{{folder}}]"
            )
        )
        val prefixWithCmd = "Intro line\n/meet"
        val trailing = "\nTrailing notes remain intact"
        val body = prefixWithCmd + trailing

        val result = TemplateEngine.expandSlashCommandAtCursor(
            body = body,
            cursorIndex = prefixWithCmd.length,
            templates = templates,
            noteTitle = "Sprint Sync",
            folder = "Work",
            dateStr = "2026-12-13",
            timeStr = "20:45"
        )

        assertNotNull(result)
        val (updatedBody, newCursor) = result!!
        val expectedRendered = "# Sprint Sync (2026-12-13 20:45) [Work]"
        assertEquals("Intro line\n$expectedRendered$trailing", updatedBody)
        assertEquals("Intro line\n".length + expectedRendered.length, newCursor)
        assertEquals(trailing, updatedBody.substring(newCursor))
    }

    @Test
    fun templateEngine_expandSlashCommandAtCursor_respectsWhitespaceBoundaries() {
        val templates = listOf(
            CustomTemplateExtension(
                id = "meet",
                name = "Meeting",
                slashCommand = "/meet",
                body = "MEETING_BODY"
            )
        )

        // Embedded inside a URL without leading whitespace must NOT expand
        val urlBody = "See https://example.com/meet for details"
        val urlCursor = "See https://example.com/meet".length
        assertNull(
            TemplateEngine.expandSlashCommandAtCursor(
                body = urlBody,
                cursorIndex = urlCursor,
                templates = templates,
                noteTitle = "Links",
                folder = "General",
                dateStr = "2026-12-13",
                timeStr = "20:45"
            )
        )

        // Start of document (index 0 boundary) expands cleanly
        val startResult = TemplateEngine.expandSlashCommandAtCursor(
            body = "/meet after",
            cursorIndex = 5,
            templates = templates,
            noteTitle = "Links",
            folder = "General",
            dateStr = "2026-12-13",
            timeStr = "20:45"
        )
        assertNotNull(startResult)
        assertEquals("MEETING_BODY after", startResult!!.first)
        assertEquals("MEETING_BODY".length, startResult.second)

        // Cursor at index 0 returns null
        assertNull(
            TemplateEngine.expandSlashCommandAtCursor(
                body = "/meet",
                cursorIndex = 0,
                templates = templates,
                noteTitle = "Links",
                folder = "General",
                dateStr = "2026-12-13",
                timeStr = "20:45"
            )
        )
    }

    // --- ForceGraphLayoutEngine.computeLayout ---

    @Test
    fun forceGraphLayoutEngine_computeLayout_handlesEmptySingleAndInvalidViewport() {
        val emptyGraph = KnowledgeGraph(nodes = emptyList(), edges = emptyList(), backlinks = emptyMap())
        assertTrue(ForceGraphLayoutEngine.computeLayout(emptyGraph, width = 800f, height = 600f).isEmpty())

        val singleNodeGraph = KnowledgeGraph(
            nodes = listOf(GraphNode(noteId = 7L, title = "Solo", linkCount = 0)),
            edges = emptyList(),
            backlinks = mapOf(7L to emptyList())
        )
        val singleLayout = ForceGraphLayoutEngine.computeLayout(singleNodeGraph, width = 800f, height = 600f)
        assertEquals(1, singleLayout.size)
        val soloPos = singleLayout[7L]
        assertNotNull(soloPos)
        assertEquals(400f, soloPos!!.x, 1e-4f)
        assertEquals(300f, soloPos.y, 1e-4f)

        // Non-positive and non-finite viewport dimensions return emptyMap
        assertTrue(ForceGraphLayoutEngine.computeLayout(singleNodeGraph, width = 0f, height = 600f).isEmpty())
        assertTrue(ForceGraphLayoutEngine.computeLayout(singleNodeGraph, width = 800f, height = -10f).isEmpty())
        assertTrue(ForceGraphLayoutEngine.computeLayout(singleNodeGraph, width = Float.NaN, height = 600f).isEmpty())
        assertTrue(
            ForceGraphLayoutEngine.computeLayout(singleNodeGraph, width = 800f, height = Float.POSITIVE_INFINITY)
                .isEmpty()
        )
    }

    @Test
    fun forceGraphLayoutEngine_computeLayout_isDeterministicFiniteAndWithinPaddedBoundsForMultiNodeGraph() {
        val notes = listOf(
            NoteEntity(id = 1L, title = "Alpha", body = "Links to [[Beta]] and [[Gamma]]"),
            NoteEntity(id = 2L, title = "Beta", body = "Links to [[Delta]]"),
            NoteEntity(id = 3L, title = "Gamma", body = "Links to [[Alpha]]"),
            NoteEntity(id = 4L, title = "Delta", body = "Links to [[Gamma]]")
        )
        val graph = KnowledgeGraphEngine.buildGraph(notes)

        val width = 800f
        val height = 600f
        val padding = 48f

        val layoutA = ForceGraphLayoutEngine.computeLayout(
            graph = graph,
            width = width,
            height = height,
            iterations = 60,
            padding = padding
        )
        val layoutB = ForceGraphLayoutEngine.computeLayout(
            graph = graph,
            width = width,
            height = height,
            iterations = 60,
            padding = padding
        )

        assertEquals(notes.size, layoutA.size)
        assertEquals("Layout must be deterministic across identical runs", layoutA, layoutB)

        for (note in notes) {
            val pos = layoutA[note.id]
            assertNotNull("Expected layout position for noteId=${note.id}", pos)
            assertTrue(pos!!.x.isFinite() && pos.y.isFinite())
            assertTrue("x=${pos.x} must be within [$padding..${width - padding}]", pos.x in padding..(width - padding))
            assertTrue(
                "y=${pos.y} must be within [$padding..${height - padding}]",
                pos.y in padding..(height - padding)
            )
        }
    }

    // --- KnowledgeGraphEngine.filterGraph ---

    @Test
    fun knowledgeGraphEngine_filterGraph_handlesBlankQueryCaseInsensitiveMatchAndEdgeBacklinkPruning() {
        val note1 = NoteEntity(id = 1L, title = "Kotlin Coroutines", body = "See [[Kotlin Flow]] and [[SwiftUI Guide]]")
        val note2 = NoteEntity(id = 2L, title = "Kotlin Flow", body = "Reactive streams")
        val note3 = NoteEntity(id = 3L, title = "SwiftUI Guide", body = "Compare with [[Kotlin Flow]]")
        val graph = KnowledgeGraphEngine.buildGraph(listOf(note1, note2, note3))

        // Blank / whitespace query returns graph unchanged
        assertEquals(graph, KnowledgeGraphEngine.filterGraph(graph, ""))
        assertEquals(graph, KnowledgeGraphEngine.filterGraph(graph, "   "))

        // Case-insensitive query keeps only matching nodes, edges, and backlinks
        val filtered = KnowledgeGraphEngine.filterGraph(graph, "kOtLiN")
        assertEquals(setOf(1L, 2L), filtered.nodes.map { it.noteId }.toSet())
        assertEquals(1, filtered.edges.size)
        assertEquals(1L, filtered.edges[0].fromNoteId)
        assertEquals(2L, filtered.edges[0].toNoteId)

        // Excluded note (id=3) is removed from backlinks keys and from retained node backlink lists
        assertFalse(filtered.backlinks.containsKey(3L))
        assertEquals(listOf(1L), filtered.backlinks[2L]?.map { it.id })

        // Non-matching query yields empty graph
        val noMatch = KnowledgeGraphEngine.filterGraph(graph, "Rust")
        assertTrue(noMatch.nodes.isEmpty())
        assertTrue(noMatch.edges.isEmpty())
        assertTrue(noMatch.backlinks.isEmpty())
    }
}

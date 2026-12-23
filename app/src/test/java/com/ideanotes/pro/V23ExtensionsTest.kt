package com.ideanotes.pro

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomAiActionExtension
import com.ideanotes.pro.extensions.CustomExtensionPack
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.DailyNoteHelper
import com.ideanotes.pro.extensions.DataviewEngine
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V23ExtensionsTest {

    // -------------------------------------------------------------------------
    // ExtensionPackCodec & Built-in Packs/Templates
    // -------------------------------------------------------------------------

    @Test
    fun extensionPackCodec_roundTripSingleAndMultiplePacks() {
        val original = CustomExtensionPack(
            id = "pack_bio",
            name = "Biology Lab Pack",
            description = "Lab templates and study prompts",
            version = "2.1",
            enabled = false,
            templates = listOf(
                CustomTemplateExtension(
                    id = "tpl_lab",
                    name = "Lab Report",
                    slashCommand = "/lab",
                    body = "# Lab {{title}}\nDate: {{date}}"
                )
            ),
            aiActions = listOf(
                CustomAiActionExtension(
                    id = "ai_hyp",
                    label = "Critique Hypothesis",
                    prompt = "Evaluate the hypothesis and controls."
                )
            )
        )

        val encoded = ExtensionPackCodec.encodePack(original)
        val decodedResult = ExtensionPackCodec.decodePack(encoded)
        assertTrue(decodedResult.isSuccess)
        assertEquals(original, decodedResult.getOrThrow())

        val packs = listOf(original, ExtensionPackCodec.starterStudyPack())
        val encodedList = ExtensionPackCodec.encodePacks(packs)
        val decodedList = ExtensionPackCodec.decodePacks(encodedList)
        assertEquals(2, decodedList.size)
        assertEquals(original, decodedList[0])
        assertEquals(ExtensionPackCodec.starterStudyPack(), decodedList[1])
    }

    @Test
    fun extensionPackCodec_invalidJsonAndBlankNameFailCleanly() {
        assertTrue(ExtensionPackCodec.decodePack("").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("{not valid json").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("""{"id":"p1","name":"   "}""").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("""{"description":"missing name"}""").isFailure)
        assertTrue(ExtensionPackCodec.decodePacks("not-a-json-array").isEmpty())
    }

    @Test
    fun extensionPackCodec_sanitizesDefaultsOnMinimalJson() {
        val minimalJson = """
            {
              "name": "Quick Pack",
              "templates": [
                {"name": "Standup", "slashCommand": "standup", "body": "Yesterday / Today"}
              ],
              "aiActions": [
                {"label": "Summarize", "prompt": "Summarize in 3 bullets"}
              ]
            }
        """.trimIndent()

        val decoded = ExtensionPackCodec.decodePack(minimalJson).getOrThrow()
        assertEquals("pack_quick_pack", decoded.id)
        assertEquals("Quick Pack", decoded.name)
        assertEquals("1.0", decoded.version)
        assertTrue(decoded.enabled)
        assertEquals(1, decoded.templates.size)
        assertEquals("/standup", decoded.templates[0].slashCommand)
        assertEquals(1, decoded.aiActions.size)
        assertEquals("Summarize", decoded.aiActions[0].label)
    }

    @Test
    fun starterStudyPack_andBuiltInTemplates_matchSpecification() {
        val starter = ExtensionPackCodec.starterStudyPack()
        assertEquals("Study Power Pack", starter.name)
        assertEquals(2, starter.templates.size)
        assertEquals(listOf("/exam-review", "/research"), starter.templates.map { it.slashCommand })
        assertEquals(
            listOf("Exam Review Sheet", "Research Paper Notes"),
            starter.templates.map { it.name }
        )
        assertEquals(3, starter.aiActions.size)
        assertEquals(
            listOf("Quiz Me (5 MCQs)", "Explain Simply (Feynman)", "Extract Key Formulas"),
            starter.aiActions.map { it.label }
        )

        val builtIns = ExtensionPackCodec.builtInTemplates()
        assertEquals(6, builtIns.size)
        assertEquals(
            listOf("/cornell", "/lecture", "/meeting", "/study", "/idea", "/project"),
            builtIns.map { it.slashCommand }
        )
        assertEquals(6, CoreExtensionId.values().size)
        val defaults = CoreExtensionId.defaultEnabledIds()
        assertTrue(CoreExtensionId.STYLUS_PRO.id in defaults)
    }

    // -------------------------------------------------------------------------
    // TemplateEngine
    // -------------------------------------------------------------------------

    @Test
    fun templateEngine_renderReplacesAllVariables() {
        val template = "Title: {{title}} | Folder: {{folder}} | On {{date}} at {{time}} ({{title}})"
        val rendered = TemplateEngine.render(
            templateBody = template,
            noteTitle = "Cell Biology",
            folder = "Science",
            dateStr = "2026-12-12",
            timeStr = "09:30"
        )
        assertEquals(
            "Title: Cell Biology | Folder: Science | On 2026-12-12 at 09:30 (Cell Biology)",
            rendered
        )
    }

    @Test
    fun templateEngine_expandTrailingSlashCommand_matchesAndIgnoresInvalidBoundaries() {
        val templates = listOf(
            CustomTemplateExtension(
                id = "t1",
                name = "Meeting",
                slashCommand = "/meeting",
                body = "Meeting: {{title}} ({{date}})"
            )
        )

        // Start of body, case-insensitive
        val expandedStart = TemplateEngine.expandTrailingSlashCommand(
            body = "/MEETING",
            templates = templates,
            noteTitle = "Sync",
            folder = "Work",
            dateStr = "2026-12-12",
            timeStr = "10:00"
        )
        assertEquals("Meeting: Sync (2026-12-12)", expandedStart)

        // After newline
        val expandedAfterNewline = TemplateEngine.expandTrailingSlashCommand(
            body = "Intro line\n/meeting",
            templates = templates,
            noteTitle = "Sync",
            folder = "Work",
            dateStr = "2026-12-12",
            timeStr = "10:00"
        )
        assertEquals("Intro line\nMeeting: Sync (2026-12-12)", expandedAfterNewline)

        // No match when attached to non-whitespace (e.g. URL path)
        assertNull(
            TemplateEngine.expandTrailingSlashCommand(
                body = "https://example.com/meeting",
                templates = templates,
                noteTitle = "Sync",
                folder = "Work",
                dateStr = "2026-12-12",
                timeStr = "10:00"
            )
        )

        // No match when command is not trailing or unknown
        assertNull(
            TemplateEngine.expandTrailingSlashCommand(
                body = "/meeting extra text",
                templates = templates,
                noteTitle = "Sync",
                folder = "Work",
                dateStr = "2026-12-12",
                timeStr = "10:00"
            )
        )
        assertNull(
            TemplateEngine.expandTrailingSlashCommand(
                body = "/unknown",
                templates = templates,
                noteTitle = "Sync",
                folder = "Work",
                dateStr = "2026-12-12",
                timeStr = "10:00"
            )
        )
    }

    // -------------------------------------------------------------------------
    // FlashcardEngine & SM-2
    // -------------------------------------------------------------------------

    @Test
    fun flashcardEngine_extractCardsParsesFormatsAndSkipsBlankSides() {
        val note1 = NoteEntity(
            id = 10L,
            title = "Biochemistry",
            body = """
                What is ATP? :: Primary energy carrier in cells
                - Mitochondria :: Powerhouse of the cell
                - [ ] Osmosis :: Diffusion of water across a semipermeable membrane
                Q: What is DNA? :: A: Molecule carrying genetic instructions
                :: Missing front should be skipped
                Missing back ::   
                Regular line without separator
            """.trimIndent()
        )
        val note2 = NoteEntity(
            id = 11L,
            title = "",
            body = "☐ Gravity :: Attractive force between masses"
        )

        val cards = FlashcardEngine.extractCards(listOf(note1, note2))
        assertEquals(5, cards.size)

        assertEquals("What is ATP?", cards[0].front)
        assertEquals("Primary energy carrier in cells", cards[0].back)
        assertEquals(10L, cards[0].sourceNoteId)
        assertEquals("Biochemistry", cards[0].sourceNoteTitle)

        assertEquals("Mitochondria", cards[1].front)
        assertEquals("Powerhouse of the cell", cards[1].back)

        assertEquals("Osmosis", cards[2].front)
        assertEquals("Diffusion of water across a semipermeable membrane", cards[2].back)

        assertEquals("What is DNA?", cards[3].front)
        assertEquals("Molecule carrying genetic instructions", cards[3].back)

        assertEquals("Gravity", cards[4].front)
        assertEquals("Attractive force between masses", cards[4].back)
        assertEquals("Untitled", cards[4].sourceNoteTitle)
    }

    @Test
    fun flashcardEngine_sm2ProgressionAndFloor() {
        val initial = Sm2State()

        // GOOD progression: 1 -> 6 -> 15 days
        val good1 = FlashcardEngine.review(initial, RecallRating.GOOD)
        assertEquals(1, good1.repetitions)
        assertEquals(1, good1.intervalDays)
        assertEquals(2.5, good1.easeFactor, 0.001)

        val good2 = FlashcardEngine.review(good1, RecallRating.GOOD)
        assertEquals(2, good2.repetitions)
        assertEquals(6, good2.intervalDays)

        val good3 = FlashcardEngine.review(good2, RecallRating.GOOD)
        assertEquals(3, good3.repetitions)
        assertEquals(15, good3.intervalDays)

        // EASY increases easeFactor and yields a longer interval than GOOD
        val easy1 = FlashcardEngine.review(initial, RecallRating.EASY)
        assertEquals(1, easy1.repetitions)
        assertTrue(easy1.intervalDays > good1.intervalDays)
        assertTrue(easy1.easeFactor > initial.easeFactor)

        // AGAIN resets repetitions to 0 and interval to 1
        val lapsed = FlashcardEngine.review(good3, RecallRating.AGAIN)
        assertEquals(0, lapsed.repetitions)
        assertEquals(1, lapsed.intervalDays)
        assertTrue(lapsed.easeFactor >= 1.3)

        // Repeated AGAIN / HARD never drops easeFactor below 1.3
        var state = initial
        repeat(20) {
            state = FlashcardEngine.review(state, RecallRating.AGAIN)
        }
        assertTrue(state.easeFactor >= 1.3)
    }

    // -------------------------------------------------------------------------
    // DataviewEngine
    // -------------------------------------------------------------------------

    @Test
    fun dataviewEngine_buildSummaryAggregatesTasksFoldersTagsAndWords() {
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Sprint Plan",
                folder = "Work",
                isPinned = true,
                body = """
                    # Sprint Goals
                    - [ ] Finalize API schema #backend #q4
                    - [x] Kickoff meeting
                    ☐ Prepare demo slides
                """.trimIndent()
            ),
            NoteEntity(
                id = 2L,
                title = "Exam Prep",
                folder = "Study",
                isPinned = false,
                body = """
                    ☑ Read chapter 4 #study
                    - [X] Complete worksheet #backend
                    - [ ] Practice flashcards
                """.trimIndent()
            ),
            NoteEntity(
                id = 3L,
                title = "Quick Idea",
                folder = "Work",
                isPinned = true,
                body = "Just three words"
            )
        )

        val summary = DataviewEngine.buildSummary(notes)

        assertEquals(3, summary.totalNotes)
        assertEquals(2, summary.pinnedNotes)
        assertTrue(summary.totalWords > 20)

        // 3 open tasks: 2 from note 1, 1 from note 2
        assertEquals(3, summary.openTasks.size)
        assertEquals("Finalize API schema #backend #q4", summary.openTasks[0].text)
        assertEquals(1L, summary.openTasks[0].noteId)
        assertEquals(1, summary.openTasks[0].lineIndex)
        assertFalse(summary.openTasks[0].isCompleted)

        assertEquals("Prepare demo slides", summary.openTasks[1].text)
        assertEquals("Practice flashcards", summary.openTasks[2].text)
        assertEquals(2L, summary.openTasks[2].noteId)

        // 3 completed tasks: "- [x] Kickoff meeting", "☑ Read chapter 4 #study", "- [X] Complete worksheet #backend"
        assertEquals(3, summary.completedTasksCount)

        // Folder counts
        assertEquals(2, summary.notesByFolder["Work"])
        assertEquals(1, summary.notesByFolder["Study"])

        // Tag counts
        assertEquals(2, summary.tagCounts["#backend"])
        assertEquals(1, summary.tagCounts["#q4"])
        assertEquals(1, summary.tagCounts["#study"])
    }

    // -------------------------------------------------------------------------
    // DailyNoteHelper
    // -------------------------------------------------------------------------

    @Test
    fun dailyNoteHelper_formatsDateAndBuildsDailyBody() {
        val dateStr = DailyNoteHelper.formatDateTitle(0L)
        assertNotNull(dateStr)
        assertTrue(Regex("""\d{4}-\d{2}-\d{2}""").matches(dateStr))

        val body = DailyNoteHelper.buildDailyNoteBody("2026-12-12")
        assertTrue(body.contains("2026-12-12"))
        assertTrue(body.contains("Top Priorities"))
        assertTrue(body.contains("- [ ]"))
        assertTrue(body.contains("Notes & Highlights"))
        assertTrue(body.contains("End-of-Day Reflection"))
    }
}

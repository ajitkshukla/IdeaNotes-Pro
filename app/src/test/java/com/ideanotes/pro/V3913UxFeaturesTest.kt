package com.ideanotes.pro

import com.ideanotes.pro.ai.NotesAgentAction
import com.ideanotes.pro.ai.NotesAgentPolicy
import com.ideanotes.pro.pdf.PdfMarkupTool
import com.ideanotes.pro.ui.PomodoroStateMachine
import com.ideanotes.pro.ui.PomodoroUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V3913UxFeaturesTest {

    @Test
    fun notesAgentPolicy_parsesActionsAndStripsFencedBlock() {
        val raw = """
            I organized that for you.
            ```ideanotes-actions
            [
              {"type":"rename_note","title":"Study Plan"},
              {"type":"move_folder","folder":"Study"},
              {"type":"add_tasks","items":["Read ch 3","Do practice quiz"]},
              {"type":"create_note","title":"Quiz","body":"Q1","folder":"Study"},
              {"type":"set_pinned","pinned":true},
              {"type":"delete_note","title":"Old Draft"}
            ]
            ```
        """.trimIndent()

        val parsed = NotesAgentPolicy.parseResponse(raw)
        assertEquals("I organized that for you.", parsed.displayText)
        assertEquals(6, parsed.actions.size)
        assertEquals(NotesAgentAction.RenameNote("Study Plan"), parsed.actions[0])
        assertEquals(NotesAgentAction.MoveFolder("Study"), parsed.actions[1])
        assertEquals(NotesAgentAction.AddTasks(listOf("Read ch 3", "Do practice quiz")), parsed.actions[2])
        assertEquals(NotesAgentAction.CreateNote("Quiz", "Q1", "Study"), parsed.actions[3])
        assertEquals(NotesAgentAction.SetPinned(true), parsed.actions[4])
        assertEquals(NotesAgentAction.DeleteNote("Old Draft"), parsed.actions[5])
    }

    @Test
    fun notesAgentPolicy_ignoresMalformedJsonSafely() {
        val raw = "Hello\n```ideanotes-actions\n{not-valid-json\n```"
        val parsed = NotesAgentPolicy.parseResponse(raw)
        assertEquals("Hello", parsed.displayText)
        assertTrue(parsed.actions.isEmpty())
    }

    @Test
    fun pomodoroStateMachine_supportsAnyCustomMinutesAndBreakCycle() {
        var state = PomodoroStateMachine.setCustomMinutes(PomodoroUiState(), focusMinutes = 17, breakMinutes = 3)
        assertEquals(17, state.effectiveFocusMinutes)
        assertEquals(3, state.effectiveBreakMinutes)
        assertEquals(17 * 60, state.remainingSeconds)
        assertEquals("17/3", state.modeLabel)

        state = state.copy(isRunning = true, remainingSeconds = 1)
        val (toBreak, msg1) = PomodoroStateMachine.tickOneSecond(state)
        assertTrue(toBreak.isBreakPhase)
        assertEquals(3 * 60, toBreak.remainingSeconds)
        assertTrue(msg1!!.contains("3m break"))

        val reset = PomodoroStateMachine.reset(toBreak)
        assertEquals(17 * 60, reset.remainingSeconds)
        assertEquals("17/3", reset.modeLabel)
    }

    @Test
    fun pdfMarkupTool_includesDirectTextSelect() {
        assertTrue(PdfMarkupTool.entries.contains(PdfMarkupTool.TEXT_SELECT))
    }

    @Test
    fun notesAgentPolicy_gatesAgentInstructionsAndStripsStreamingFence() {
        assertTrue(NotesAgentPolicy.shouldAttachAgentInstruction("Create a new note called Exam Plan"))
        assertTrue(NotesAgentPolicy.shouldAttachAgentInstruction("Rename this note to Week 4"))
        assertTrue(NotesAgentPolicy.shouldAttachAgentInstruction("Move this note to Study"))
        assertTrue(NotesAgentPolicy.shouldAttachAgentInstruction("Add tasks for chapter 5"))
        assertTrue(!NotesAgentPolicy.shouldAttachAgentInstruction("Summarize"))
        assertTrue(!NotesAgentPolicy.shouldAttachAgentInstruction("Extract action items"))
        assertTrue(!NotesAgentPolicy.shouldAttachAgentInstruction("hi"))
        assertTrue(!NotesAgentPolicy.shouldAttachAgentInstruction("what day is today"))

        val partial = "Done!\n```ideanotes-actions\n[{\"type\":\"pin"
        assertEquals("Done!", NotesAgentPolicy.stripStreamingActionBlock(partial))
    }

    @Test
    fun pdfDarkModeColorMatrix_mapsWhiteToCharcoalBlackToOffWhiteAndPreservesAlpha() {
        val m = com.ideanotes.pro.ui.pdfDarkModeColorMatrix()
        assertEquals(20, m.size)
        // White (255,255,255,255) -> matte charcoal (~26,27,30,255)
        assertEquals(26f, m[0] * 255f + m[4], 1f)
        assertEquals(27f, m[6] * 255f + m[9], 1f)
        assertEquals(30f, m[12] * 255f + m[14], 1f)
        assertEquals(255f, m[18] * 255f + m[19], 0.01f)
        // Black (0,0,0,255) -> soft off-white (228,230,235,255)
        assertEquals(228f, m[4], 0.01f)
        assertEquals(230f, m[9], 0.01f)
        assertEquals(235f, m[14], 0.01f)
    }

    @Test
    fun isFreeformTextDrop_detectsOpenSpacePastLineEndOrOutsideBlock() {
        // Middle of a short line ("Humse sara" ends at lineRight=260px inside 3450px canvas)
        assertTrue(
            com.ideanotes.pro.ui.isFreeformTextDrop(
                docX = 1400f, docY = 480f,
                textPadStartPx = 54f, textOriginYPx = 200f,
                textContentHeightPx = 400f, lineRightPx = 260f
            )
        )
        // Middle of a blank line (lineRight=0px)
        assertTrue(
            com.ideanotes.pro.ui.isFreeformTextDrop(
                docX = 600f, docY = 400f,
                textPadStartPx = 54f, textOriginYPx = 200f,
                textContentHeightPx = 400f, lineRightPx = 0f
            )
        )
        // Below text block
        assertTrue(
            com.ideanotes.pro.ui.isFreeformTextDrop(
                docX = 120f, docY = 700f,
                textPadStartPx = 54f, textOriginYPx = 200f,
                textContentHeightPx = 400f, lineRightPx = 2600f
            )
        )
        // Above text block
        assertTrue(
            com.ideanotes.pro.ui.isFreeformTextDrop(
                docX = 120f, docY = 100f,
                textPadStartPx = 54f, textOriginYPx = 200f,
                textContentHeightPx = 400f, lineRightPx = 2600f
            )
        )
        // Inside existing words on a long line -> inline reorder, not detach
        assertTrue(
            !com.ideanotes.pro.ui.isFreeformTextDrop(
                docX = 900f, docY = 260f,
                textPadStartPx = 54f, textOriginYPx = 200f,
                textContentHeightPx = 400f, lineRightPx = 2600f
            )
        )
    }

    @Test
    fun removeTextRangeCleanly_collapsesSpacesAndBlankLines() {
        assertEquals("First line\nSecond" to 10, com.ideanotes.pro.ui.removeTextRangeCleanly("First line gamma\nSecond", 11, 16))
        assertEquals("A\nhi" to 2, com.ideanotes.pro.ui.removeTextRangeCleanly("A\nHumse sara\nhi", 2, 12))
        assertEquals("one three" to 4, com.ideanotes.pro.ui.removeTextRangeCleanly("one two three", 4, 7))
        assertEquals("hello" to 5, com.ideanotes.pro.ui.removeTextRangeCleanly("hello world", 6, 11))
    }
}

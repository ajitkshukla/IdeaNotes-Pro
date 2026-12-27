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
}

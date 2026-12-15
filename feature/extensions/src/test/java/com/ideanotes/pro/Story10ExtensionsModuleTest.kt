package com.ideanotes.pro

import com.ideanotes.pro.extensions.ExtensionPreferencesStore
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.PomodoroStateMachine
import com.ideanotes.pro.ui.PomodoroUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

class Story10ExtensionsModuleTest {

    @Test
    fun pomodoroStateMachine_toggleRunning_flipsIsRunningWithoutAlteringRemainingSeconds() {
        val initial = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = false,
            remainingSeconds = 987,
            completedSessions = 2
        )

        val started = PomodoroStateMachine.toggleRunning(initial)
        assertTrue(started.isRunning)
        assertEquals(987, started.remainingSeconds)
        assertEquals(PomodoroMode.CLASSIC, started.mode)
        assertFalse(started.isBreakPhase)
        assertEquals(2, started.completedSessions)

        val paused = PomodoroStateMachine.toggleRunning(started)
        assertFalse(paused.isRunning)
        assertEquals(987, paused.remainingSeconds)
        assertEquals(2, paused.completedSessions)
    }

    @Test
    fun pomodoroStateMachine_toggleMode_switchesWhenPausedAndIsNoOpWhileRunning() {
        // Paused in focus phase: CLASSIC <-> DEEP updates focus duration
        val classicFocus = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = false,
            remainingSeconds = 500
        )
        val deepFocus = PomodoroStateMachine.toggleMode(classicFocus)
        assertEquals(PomodoroMode.DEEP, deepFocus.mode)
        assertEquals(PomodoroMode.DEEP.focusMinutes * 60, deepFocus.remainingSeconds)

        val backToClassic = PomodoroStateMachine.toggleMode(deepFocus)
        assertEquals(PomodoroMode.CLASSIC, backToClassic.mode)
        assertEquals(PomodoroMode.CLASSIC.focusMinutes * 60, backToClassic.remainingSeconds)

        // Paused in break phase: CLASSIC <-> DEEP updates break duration
        val classicBreak = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = true,
            isRunning = false,
            remainingSeconds = 120
        )
        val deepBreak = PomodoroStateMachine.toggleMode(classicBreak)
        assertEquals(PomodoroMode.DEEP, deepBreak.mode)
        assertEquals(PomodoroMode.DEEP.breakMinutes * 60, deepBreak.remainingSeconds)

        // Running: toggleMode must be a no-op
        val runningState = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = true,
            remainingSeconds = 1234,
            completedSessions = 1
        )
        val unchanged = PomodoroStateMachine.toggleMode(runningState)
        assertEquals(runningState, unchanged)
    }

    @Test
    fun pomodoroStateMachine_reset_stopsTimerResetsFocusDurationAndPreservesCompletedSessions() {
        val deepBreakRunning = PomodoroUiState(
            mode = PomodoroMode.DEEP,
            isBreakPhase = true,
            isRunning = true,
            remainingSeconds = 120,
            completedSessions = 4
        )

        val resetDeep = PomodoroStateMachine.reset(deepBreakRunning)
        assertFalse(resetDeep.isRunning)
        assertFalse(resetDeep.isBreakPhase)
        assertEquals(PomodoroMode.DEEP, resetDeep.mode)
        assertEquals(PomodoroMode.DEEP.focusMinutes * 60, resetDeep.remainingSeconds)
        assertEquals(4, resetDeep.completedSessions)

        val classicRunning = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = true,
            remainingSeconds = 42,
            completedSessions = 3
        )
        val resetClassic = PomodoroStateMachine.reset(classicRunning)
        assertFalse(resetClassic.isRunning)
        assertFalse(resetClassic.isBreakPhase)
        assertEquals(PomodoroMode.CLASSIC.focusMinutes * 60, resetClassic.remainingSeconds)
        assertEquals(3, resetClassic.completedSessions)
    }

    @Test
    fun pomodoroStateMachine_tickOneSecond_handlesPausedDecrementFocusToBreakAndBreakToFocus() {
        // Paused -> no-op with null message
        val paused = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = false,
            remainingSeconds = 100,
            completedSessions = 1
        )
        val (afterPausedTick, pausedMsg) = PomodoroStateMachine.tickOneSecond(paused)
        assertEquals(paused, afterPausedTick)
        assertNull(pausedMsg)

        // Running mid-phase -> decrements remainingSeconds and emits null message
        val runningMid = paused.copy(isRunning = true)
        val (afterMidTick, midMsg) = PomodoroStateMachine.tickOneSecond(runningMid)
        assertEquals(99, afterMidTick.remainingSeconds)
        assertFalse(afterMidTick.isBreakPhase)
        assertEquals(1, afterMidTick.completedSessions)
        assertNull(midMsg)

        // Focus -> Break transition increments completedSessions and returns break message
        val focusEnding = PomodoroUiState(
            mode = PomodoroMode.CLASSIC,
            isBreakPhase = false,
            isRunning = true,
            remainingSeconds = 1,
            completedSessions = 1
        )
        val (enteredBreak, breakMsg) = PomodoroStateMachine.tickOneSecond(focusEnding)
        assertTrue(enteredBreak.isBreakPhase)
        assertTrue(enteredBreak.isRunning)
        assertEquals(PomodoroMode.CLASSIC.breakMinutes * 60, enteredBreak.remainingSeconds)
        assertEquals(2, enteredBreak.completedSessions)
        assertNotNull(breakMsg)
        assertTrue("Break transition message should mention break duration", breakMsg!!.contains("5m break"))

        // Break -> Focus transition resets to focus duration and returns focus message without incrementing sessions
        val breakEnding = PomodoroUiState(
            mode = PomodoroMode.DEEP,
            isBreakPhase = true,
            isRunning = true,
            remainingSeconds = 1,
            completedSessions = 3
        )
        val (enteredFocus, focusMsg) = PomodoroStateMachine.tickOneSecond(breakEnding)
        assertFalse(enteredFocus.isBreakPhase)
        assertTrue(enteredFocus.isRunning)
        assertEquals(PomodoroMode.DEEP.focusMinutes * 60, enteredFocus.remainingSeconds)
        assertEquals(3, enteredFocus.completedSessions)
        assertNotNull(focusMsg)
        assertTrue("Focus transition message should mention focus duration", focusMsg!!.contains("50m focus"))
    }

    @Test
    fun pomodoroTimerPill_sourceContract_exposesBackwardCompatibleHoistedStateParameters() {
        val source = locateExtensionsFile("src/main/java/com/ideanotes/pro/ui/PomodoroTimerPill.kt").readText()
        val pillStart = source.indexOf("fun PomodoroTimerPill(")
        assertTrue("PomodoroTimerPill composable must exist", pillStart >= 0)
        val signatureEnd = source.indexOf(") {", pillStart)
        assertTrue("Expected signature body start", signatureEnd > pillStart)

        val signature = source.substring(pillStart, signatureEnd)
        assertTrue("Expected optional hoisted state param", signature.contains("state: PomodoroUiState? = null"))
        assertTrue("Expected optional onToggleRunning callback", signature.contains("onToggleRunning: (() -> Unit)? = null"))
        assertTrue("Expected optional onToggleMode callback", signature.contains("onToggleMode: (() -> Unit)? = null"))
        assertTrue("Expected optional onReset callback", signature.contains("onReset: (() -> Unit)? = null"))

        assertTrue("PomodoroTimerPill must distinguish controlled vs local state", source.contains("val isControlled = state != null"))
        assertTrue("PomodoroTimerPill must fall back to localState when uncontrolled", source.contains("val activeState = state ?: localState"))
    }

    @Test
    fun extensionPreferencesStore_exposesFlashcardProgressPersistenceContract() {
        val storeClass = ExtensionPreferencesStore::class.java

        val loadMethod = storeClass.getMethod("loadFlashcardProgressJson")
        assertEquals(String::class.java, loadMethod.returnType)
        assertTrue(Modifier.isPublic(loadMethod.modifiers))

        val saveMethod = storeClass.getMethod("saveFlashcardProgressJson", String::class.java)
        assertEquals(Void.TYPE, saveMethod.returnType)
        assertTrue(Modifier.isPublic(saveMethod.modifiers))

        val source = locateExtensionsFile("src/main/java/com/ideanotes/pro/extensions/ExtensionPreferencesStore.kt").readText()
        assertTrue(
            "loadFlashcardProgressJson must default to empty JSON object",
            source.contains("prefs.getString(KEY_FLASHCARD_SM2_JSON, null) ?: \"{}\"")
        )
        assertTrue(
            "saveFlashcardProgressJson must persist JSON under KEY_FLASHCARD_SM2_JSON",
            source.contains("putString(KEY_FLASHCARD_SM2_JSON, json)")
        )
    }

    private fun locateExtensionsFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("feature/extensions/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
    }
}

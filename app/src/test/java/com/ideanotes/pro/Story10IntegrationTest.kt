package com.ideanotes.pro

import android.content.ContextWrapper
import android.content.SharedPreferences
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.ExtensionPreferencesStore
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2ProgressCodec
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.knowledge.ForceGraphLayoutEngine
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.PomodoroStateMachine
import com.ideanotes.pro.ui.PomodoroUiState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-10 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies cross-module integration between `:feature:extensions`, `:core:model`, and `:app`:
 * - [PomodoroStateMachine] & [PomodoroUiState] with `NotesViewModel` timer lifecycle & `onCleared` cleanup
 * - [Sm2ProgressCodec] & [FlashcardEngine.review] with [ExtensionPreferencesStore] & `NotesViewModel`
 * - [TemplateEngine.expandSlashCommandAtCursor] with `NotesViewModel.onBodyChangedAtCursor` and `updateBody` compatibility
 * - [ForceGraphLayoutEngine] & [KnowledgeGraphEngine.filterGraph] on multi-note [KnowledgeGraphEngine.buildGraph] output
 */
class Story10IntegrationTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = EditorImpl()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (value == null) removals.add(key) else {
                        removals.remove(key)
                        pending[key] = value
                    }
                }
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (values == null) removals.add(key) else {
                        removals.remove(key)
                        pending[key] = values.toSet()
                    }
                }
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) { removals.remove(key); pending[key] = value }
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) { removals.remove(key); pending[key] = value }
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) { removals.remove(key); pending[key] = value }
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) { removals.remove(key); pending[key] = value }
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) { pending.remove(key); removals.add(key) }
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true; pending.clear(); removals.clear()
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                for (key in removals) data.remove(key)
                data.putAll(pending)
            }
        }
    }

    private fun resolveNotesViewModelFile(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt"),
            File("app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate NotesViewModel.kt from user.dir=${System.getProperty("user.dir")}"
            )
    }

    @Test
    fun pomodoroStateMachine_integratesWithNotesViewModelAndOnClearedCleanup() {
        // 1. Exercise PomodoroUiState + PomodoroStateMachine from :feature:extensions
        val initial = PomodoroUiState()
        assertEquals(PomodoroMode.CLASSIC, initial.mode)
        assertEquals(25 * 60, initial.remainingSeconds)
        assertFalse(initial.isRunning)
        assertFalse(initial.isBreakPhase)

        // Toggle mode CLASSIC -> DEEP while paused
        val deep = PomodoroStateMachine.toggleMode(initial)
        assertEquals(PomodoroMode.DEEP, deep.mode)
        assertEquals(50 * 60, deep.remainingSeconds)

        // Start timer and confirm mode toggle is locked while running
        val running = PomodoroStateMachine.toggleRunning(deep)
        assertTrue(running.isRunning)
        assertEquals(PomodoroMode.DEEP, PomodoroStateMachine.toggleMode(running).mode)

        // Tick final focus second -> transitions to break phase and increments completedSessions
        val (atBreak, focusMsg) = PomodoroStateMachine.tickOneSecond(running.copy(remainingSeconds = 1))
        assertTrue(atBreak.isBreakPhase)
        assertEquals(1, atBreak.completedSessions)
        assertEquals(PomodoroMode.DEEP.breakMinutes * 60, atBreak.remainingSeconds)
        assertNotNull(focusMsg)
        assertTrue(focusMsg!!.contains("break", ignoreCase = true))

        // Reset stops timer, leaves break phase, and restores focus duration
        val reset = PomodoroStateMachine.reset(atBreak)
        assertFalse(reset.isRunning)
        assertFalse(reset.isBreakPhase)
        assertEquals(PomodoroMode.DEEP.focusMinutes * 60, reset.remainingSeconds)

        // 2. Verify NotesViewModel wires Pomodoro state, actions, and onCleared() cancellation
        val vmSrc = resolveNotesViewModelFile().readText()
        assertTrue(
            "NotesViewModel must expose pomodoroState: StateFlow<PomodoroUiState>",
            vmSrc.contains("val pomodoroState: StateFlow<PomodoroUiState>")
        )
        assertTrue(
            "NotesViewModel must wire togglePomodoroRunning, togglePomodoroMode, and resetPomodoro",
            vmSrc.contains("fun togglePomodoroRunning()") &&
                vmSrc.contains("PomodoroStateMachine.toggleRunning(") &&
                vmSrc.contains("PomodoroStateMachine.tickOneSecond(") &&
                vmSrc.contains("fun togglePomodoroMode()") &&
                vmSrc.contains("PomodoroStateMachine.toggleMode(") &&
                vmSrc.contains("fun resetPomodoro()") &&
                vmSrc.contains("PomodoroStateMachine.reset(")
        )
        val onClearedBlock = Regex("""override fun onCleared\(\)\s*\{[\s\S]*?pomodoroJob\?\.cancel\(\)[\s\S]*?\}""")
        assertTrue(
            "NotesViewModel.onCleared() must cancel pomodoroJob",
            onClearedBlock.containsMatchIn(vmSrc)
        )
    }

    @Test
    fun sm2ProgressCodecAndFlashcardEngineReview_integrateWithExtensionPreferencesStoreAndNotesViewModel() {
        val prefs = InMemorySharedPreferences()
        val fakeContext = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        val store = ExtensionPreferencesStore(fakeContext)

        // Initial store returns valid empty JSON decoding to empty map
        assertTrue(Sm2ProgressCodec.decode(store.loadFlashcardProgressJson()).isEmpty())

        val t0 = 1_765_000_000_000L
        val cardA1 = FlashcardEngine.review(Sm2State(), RecallRating.GOOD, nowMillis = t0)
        val cardA2 = FlashcardEngine.review(cardA1, RecallRating.EASY, nowMillis = t0 + 86_400_000L)
        val cardB1 = FlashcardEngine.review(
            Sm2State(repetitions = 3, intervalDays = 10, easeFactor = 2.4),
            RecallRating.AGAIN,
            nowMillis = t0
        )

        val progressMap = mapOf("card_alpha" to cardA2, "card_beta" to cardB1)
        val encoded = Sm2ProgressCodec.encode(progressMap)
        store.saveFlashcardProgressJson(encoded)

        val reloaded = Sm2ProgressCodec.decode(store.loadFlashcardProgressJson())
        assertEquals(2, reloaded.size)
        assertEquals(cardA2.repetitions, reloaded["card_alpha"]!!.repetitions)
        assertEquals(cardA2.intervalDays, reloaded["card_alpha"]!!.intervalDays)
        assertEquals(cardA2.easeFactor, reloaded["card_alpha"]!!.easeFactor, 0.0001)
        assertEquals(cardA2.nextReviewAtMillis, reloaded["card_alpha"]!!.nextReviewAtMillis)
        assertEquals(0, reloaded["card_beta"]!!.repetitions)
        assertEquals(1, reloaded["card_beta"]!!.intervalDays)

        // Verify NotesViewModel integrates Sm2ProgressCodec, FlashcardEngine.review, and ExtensionPreferencesStore
        val vmSrc = resolveNotesViewModelFile().readText()
        assertTrue(
            "NotesViewModel must hydrate flashcardProgress from extensionStore.loadFlashcardProgressJson()",
            vmSrc.contains("Sm2ProgressCodec.decode(extensionStore.loadFlashcardProgressJson())") &&
                vmSrc.contains("val flashcardProgress: StateFlow<Map<String, Sm2State>>")
        )
        assertTrue(
            "NotesViewModel.recordFlashcardReview must compute FlashcardEngine.review and persist via saveFlashcardProgressJson",
            vmSrc.contains("fun recordFlashcardReview(") &&
                vmSrc.contains("FlashcardEngine.review(") &&
                vmSrc.contains("extensionStore.saveFlashcardProgressJson(Sm2ProgressCodec.encode(updated))")
        )
    }

    @Test
    fun templateEngineExpandSlashCommandAtCursor_integratesWithNotesViewModelCursorAndBodyCompatibility() {
        val builtInTemplates = ExtensionPackCodec.builtInTemplates()
        assertTrue("Built-in templates must include /cornell", builtInTemplates.any { it.slashCommand == "/cornell" })

        val prefix = "Opening remarks\n"
        val suffix = "\nClosing thoughts"
        val body = "${prefix}/cornell${suffix}"
        val cursorAfterSlash = prefix.length + "/cornell".length

        val expanded = TemplateEngine.expandSlashCommandAtCursor(
            body = body,
            cursorIndex = cursorAfterSlash,
            templates = builtInTemplates,
            noteTitle = "Systems Design",
            folder = "Engineering",
            dateStr = "2026-12-13",
            timeStr = "20:45"
        )
        assertNotNull("Mid-document /cornell at cursor must expand", expanded)
        val (newBody, newCursor) = expanded!!
        assertTrue(newBody.startsWith(prefix))
        assertTrue(newBody.endsWith(suffix))
        assertTrue(newBody.contains("# Systems Design"))
        assertTrue(newBody.contains("Date: 2026-12-13 20:45 | Folder: Engineering"))
        assertFalse(newBody.contains("/cornell"))
        assertEquals(newBody.length - suffix.length, newCursor)

        // Trailing slash command expansion remains backward compatible
        val trailing = TemplateEngine.expandTrailingSlashCommand(
            body = "Quick note\n/lecture",
            templates = builtInTemplates,
            noteTitle = "Distributed Systems",
            folder = "CS401",
            dateStr = "2026-12-13",
            timeStr = "20:45"
        )
        assertNotNull(trailing)
        assertTrue(trailing!!.contains("# Lecture: Distributed Systems"))

        // Verify NotesViewModel exposes onBodyChangedAtCursor and preserves updateBody compatibility
        val vmSrc = resolveNotesViewModelFile().readText()
        assertTrue(
            "NotesViewModel must wire onBodyChangedAtCursor to TemplateEngine.expandSlashCommandAtCursor",
            vmSrc.contains("fun onBodyChangedAtCursor(body: String, cursorIndex: Int): Pair<String, Int>?") &&
                vmSrc.contains("TemplateEngine.expandSlashCommandAtCursor(")
        )
        assertTrue(
            "NotesViewModel must preserve updateBody(body: String) compatibility and delegate fallback from onBodyChangedAtCursor",
            vmSrc.contains("fun updateBody(body: String)") &&
                vmSrc.contains("TemplateEngine.expandTrailingSlashCommand(") &&
                vmSrc.contains("updateBody(body)")
        )
    }

    @Test
    fun forceGraphLayoutEngine_andKnowledgeGraphFilterGraph_produceConsistentLayoutsOnMultiNoteBuildGraph() {
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Kotlin Coroutines",
                body = "Builds on [[Kotlin Flow]] and integrates with [[Compose Canvas]].",
                inkStrokesJson = "[]",
                updatedAt = 1000L
            ),
            NoteEntity(
                id = 2L,
                title = "Kotlin Flow",
                body = "Tested via [[Kotlin Testing]] and used in [[Kotlin Coroutines]].",
                inkStrokesJson = "[]",
                updatedAt = 2000L
            ),
            NoteEntity(
                id = 3L,
                title = "Kotlin Testing",
                body = "Validates [[Kotlin Coroutines]] and [[Android Architecture]].",
                inkStrokesJson = "[]",
                updatedAt = 3000L
            ),
            NoteEntity(
                id = 4L,
                title = "Compose Canvas",
                body = "Part of [[Android Architecture]].",
                inkStrokesJson = "[]",
                updatedAt = 4000L
            ),
            NoteEntity(
                id = 5L,
                title = "Android Architecture",
                body = "Connects [[Compose Canvas]] and [[Kotlin Coroutines]].",
                inkStrokesJson = "[]",
                updatedAt = 5000L
            )
        )

        val fullGraph = KnowledgeGraphEngine.buildGraph(notes)
        assertEquals(5, fullGraph.nodes.size)
        assertTrue("Multi-note graph must contain cross-note edges", fullGraph.edges.size >= 6)

        val width = 800f
        val height = 600f
        val padding = 48f
        val layout1 = ForceGraphLayoutEngine.computeLayout(fullGraph, width = width, height = height, padding = padding)
        val layout2 = ForceGraphLayoutEngine.computeLayout(fullGraph, width = width, height = height, padding = padding)

        assertEquals(fullGraph.nodes.map { it.noteId }.toSet(), layout1.keys)
        assertEquals("ForceGraphLayoutEngine must be deterministic", layout1, layout2)
        for (pos in layout1.values) {
            assertTrue(pos.x.isFinite() && pos.y.isFinite())
            assertTrue("x=${pos.x} outside padded width", pos.x in padding..(width - padding))
            assertTrue("y=${pos.y} outside padded height", pos.y in padding..(height - padding))
        }

        // Filter to "Kotlin" notes and verify filtered graph edges, backlinks, and layout consistency
        val filtered = KnowledgeGraphEngine.filterGraph(fullGraph, "kotlin")
        val filteredIds = filtered.nodes.map { it.noteId }.toSet()
        assertEquals(setOf(1L, 2L, 3L), filteredIds)
        assertTrue("Filtered graph must retain internal Kotlin edges", filtered.edges.isNotEmpty())
        assertTrue(
            "Every edge in filtered graph must connect only matched nodes",
            filtered.edges.all { it.fromNoteId in filteredIds && it.toNoteId in filteredIds }
        )
        assertTrue(
            "Every backlink in filtered graph must originate from matched nodes",
            filtered.backlinks.values.flatten().all { it.id in filteredIds }
        )

        val filteredLayout = ForceGraphLayoutEngine.computeLayout(
            filtered,
            width = width,
            height = height,
            padding = padding
        )
        assertEquals(filteredIds, filteredLayout.keys)
        for (pos in filteredLayout.values) {
            assertTrue(pos.x.isFinite() && pos.y.isFinite())
            assertTrue(pos.x in padding..(width - padding))
            assertTrue(pos.y in padding..(height - padding))
        }

        // Empty query returns unfiltered graph cleanly
        assertEquals(fullGraph, KnowledgeGraphEngine.filterGraph(fullGraph, "   "))
    }
}

package com.ideanotes.pro

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class Story10UiFeatureTest {

    private fun resolveAppMainFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/$relativePath"),
            File("app/src/main/$relativePath"),
            File("../app/src/main/$relativePath")
        )
        candidates.firstOrNull { it.isFile }?.let { return it }

        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            val fromModule = File(dir, "src/main/$relativePath")
            if (fromModule.isFile) return fromModule
            val fromRoot = File(dir, "app/src/main/$relativePath")
            if (fromRoot.isFile) return fromRoot
            dir = dir.parentFile
        }

        throw AssertionError(
            "Could not locate app/src/main/$relativePath from working dir ${System.getProperty("user.dir")}"
        )
    }

    private fun extractFunctionSignature(source: String, functionName: String): String {
        val start = source.indexOf("fun $functionName(")
        assertTrue("Expected declaration 'fun $functionName('", start >= 0)
        val openParen = source.indexOf('(', start)
        var depth = 0
        for (i in openParen until source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(start, i + 1)
                    }
                }
            }
        }
        throw AssertionError("Unclosed parameter list for fun $functionName")
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(Regex("\\s+"), " ")

    @Test
    fun flashcardsStudyDialog_declaresOptionalSm2StatesAndOnReviewCard() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/ui/ExtensionsHubDialogs.kt").readText()
        val signature = normalizeWhitespace(extractFunctionSignature(source, "FlashcardsStudyDialog"))

        assertTrue(
            "FlashcardsStudyDialog must declare optional sm2States: Map<String, Sm2State> = emptyMap()",
            signature.contains("sm2States: Map<String, Sm2State> = emptyMap()")
        )
        assertTrue(
            "FlashcardsStudyDialog must declare optional onReviewCard callback",
            signature.contains("onReviewCard: ((cardId: String, rating: RecallRating) -> Sm2State)? = null")
        )
    }

    @Test
    fun flashcardsStudyDialog_persistsRatingsViaOnReviewCardAndDisplaysMasteryMetadata() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/ui/ExtensionsHubDialogs.kt").readText()
        val dialogStart = source.indexOf("fun FlashcardsStudyDialog(")
        assertTrue("Expected FlashcardsStudyDialog in ExtensionsHubDialogs.kt", dialogStart >= 0)

        val dialogBody = source.substring(dialogStart)
        val normalizedBody = normalizeWhitespace(dialogBody)

        assertTrue(
            "FlashcardsStudyDialog must read SM-2 state from sm2States[card.id]",
            normalizedBody.contains("sm2States[card.id]")
        )
        assertTrue(
            "FlashcardsStudyDialog must persist ratings via onReviewCard(card.id, rating)",
            normalizedBody.contains("onReviewCard(card.id, rating)")
        )
        assertTrue(
            "FlashcardsStudyDialog must gate mastery metadata on currentSm2.repetitions > 0",
            normalizedBody.contains("if (currentSm2.repetitions > 0)")
        )
        assertTrue(
            "FlashcardsStudyDialog must display reps and interval metadata",
            dialogBody.contains("Reps: \${currentSm2.repetitions}") &&
                dialogBody.contains("Interval: \${currentSm2.intervalDays}d")
        )
    }

    @Test
    fun knowledgeGraphDialog_filtersGraphAndComputesForceLayoutOffMainThread() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/markdown/MarkdownPreviewView.kt").readText()
        val dialogStart = source.indexOf("fun KnowledgeGraphDialog(")
        assertTrue("Expected KnowledgeGraphDialog in MarkdownPreviewView.kt", dialogStart >= 0)

        val dialogBody = source.substring(dialogStart)
        val normalizedBody = normalizeWhitespace(dialogBody)

        assertTrue(
            "KnowledgeGraphDialog must filter graph via KnowledgeGraphEngine.filterGraph(graph, searchQuery)",
            normalizedBody.contains("KnowledgeGraphEngine.filterGraph(graph, searchQuery)")
        )
        assertTrue(
            "KnowledgeGraphDialog must compute ForceGraphLayoutEngine.computeLayout inside withContext(Dispatchers.Default)",
            normalizedBody.contains("withContext(Dispatchers.Default) { ForceGraphLayoutEngine.computeLayout(")
        )
    }

    @Test
    fun knowledgeGraphDialog_supportsPanZoomGesturesResetAndTransformedTapHitTesting() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/markdown/MarkdownPreviewView.kt").readText()
        val dialogStart = source.indexOf("fun KnowledgeGraphDialog(")
        assertTrue("Expected KnowledgeGraphDialog in MarkdownPreviewView.kt", dialogStart >= 0)

        val dialogBody = source.substring(dialogStart)
        val normalizedBody = normalizeWhitespace(dialogBody)

        assertTrue(
            "KnowledgeGraphDialog must support detectTransformGestures for pan and zoom",
            normalizedBody.contains("detectTransformGestures { _, pan, gestureZoom, _ ->") &&
                normalizedBody.contains("zoom = (zoom * gestureZoom).coerceIn(0.5f, 3.0f)") &&
                normalizedBody.contains("panOffset += pan")
        )
        assertTrue(
            "KnowledgeGraphDialog must provide a reset control resetting zoom = 1f and panOffset = Offset.Zero",
            normalizedBody.contains("zoom = 1f panOffset = Offset.Zero") &&
                dialogBody.contains("Reset graph view")
        )
        assertTrue(
            "KnowledgeGraphDialog tap hit-testing must transform node coordinates with zoom and panOffset",
            normalizedBody.contains("detectTapGestures { tapOffset ->") &&
                normalizedBody.contains("x = pos.x * zoom + panOffset.x, y = pos.y * zoom + panOffset.y")
        )
    }

    @Test
    fun ideaNotesScreen_collectsAndWiresFlashcardProgressToFlashcardsStudyDialog() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()

        assertTrue(
            "IdeaNotesScreen must collect viewModel.flashcardProgress.collectAsState()",
            source.contains("val flashcardProgress by viewModel.flashcardProgress.collectAsState()")
        )

        val callStart = source.indexOf("FlashcardsStudyDialog(")
        assertTrue("IdeaNotesScreen must invoke FlashcardsStudyDialog(", callStart >= 0)
        val callWindow = normalizeWhitespace(source.substring(callStart, minOf(source.length, callStart + 900)))

        assertTrue(
            "IdeaNotesScreen must pass sm2States = flashcardProgress to FlashcardsStudyDialog",
            callWindow.contains("sm2States = flashcardProgress")
        )
        assertTrue(
            "IdeaNotesScreen must wire onReviewCard to viewModel.recordFlashcardReview",
            callWindow.contains("onReviewCard = { cardId, rating -> viewModel.recordFlashcardReview(cardId, rating) }")
        )
    }

    @Test
    fun ideaNotesScreen_collectsAndWiresPomodoroStateToPomodoroTimerPill() {
        val source = resolveAppMainFile("java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()

        assertTrue(
            "IdeaNotesScreen must collect viewModel.pomodoroState.collectAsState()",
            source.contains("val pomodoroState by viewModel.pomodoroState.collectAsState()")
        )

        val callStart = source.indexOf("PomodoroTimerPill(")
        assertTrue("IdeaNotesScreen must invoke PomodoroTimerPill(", callStart >= 0)
        val callWindow = normalizeWhitespace(source.substring(callStart, minOf(source.length, callStart + 700)))

        assertTrue(
            "IdeaNotesScreen must pass state = pomodoroState to PomodoroTimerPill",
            callWindow.contains("state = pomodoroState")
        )
        assertTrue(
            "IdeaNotesScreen must wire Pomodoro controls to ViewModel",
            callWindow.contains("onToggleRunning = { viewModel.togglePomodoroRunning() }") &&
                callWindow.contains("onToggleMode = { viewModel.togglePomodoroMode() }") &&
                callWindow.contains("onReset = { viewModel.resetPomodoro() }")
        )
    }
}

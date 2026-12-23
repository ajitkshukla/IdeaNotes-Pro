package com.ideanotes.pro

import com.ideanotes.pro.ui.FloatingBoxPolicy
import com.ideanotes.pro.ui.FloatingBoxPolicy.Bounds
import com.ideanotes.pro.ui.MultiWindowLaunchPolicy
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V396AuditFixesTest {

    private fun rootDir(): File {
        val direct = File("settings.gradle.kts")
        if (direct.exists()) return File(".").canonicalFile
        return File("..").canonicalFile
    }

    @Test
    fun floatingBoxPolicy_staggersTableAwayFromTextBoxAndTopTextBand() {
        val viewport = Bounds(0f, 0f, 1200f, 900f)
        val topBand = Bounds(0f, 0f, 1200f, 60f)
        val boxPos = FloatingBoxPolicy.place(viewport, 1f, listOf(topBand), widthDp = 260f, heightDp = 120f)
        assertTrue("Text box must start below reserved top text band", boxPos.second >= topBand.bottom)

        val textBox = Bounds(boxPos.first, boxPos.second, boxPos.first + 260f, boxPos.second + 120f)
        val tablePos = FloatingBoxPolicy.place(viewport, 1f, listOf(topBand, textBox), widthDp = 360f, heightDp = 180f)
        val overlapsBox = tablePos.first < textBox.right && tablePos.first + 360f > textBox.left &&
            tablePos.second < textBox.bottom && tablePos.second + 180f > textBox.top
        assertTrue("Table must not overlap existing text box", !overlapsBox)
        assertTrue("Table must start below reserved top text band", tablePos.second >= topBand.bottom)
    }

    @Test
    fun manifestQueries_declaresChromiumBrowsersAndNativeGeminiApp() {
        val manifest = File(rootDir(), "app/src/main/AndroidManifest.xml").readText()
        val queries = Regex("""<queries>([\s\S]*?)</queries>""").find(manifest)?.groupValues?.get(1).orEmpty()
        for (pkg in listOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.google.android.apps.bard",
        )) {
            assertTrue("Missing <package android:name=\"$pkg\" /> in <queries>", queries.contains("""<package android:name="$pkg" />"""))
        }
    }

    @Test
    fun sourceContracts_guardTitleFocusGeminiLaunchAndUiFixes() {
        val root = rootDir()
        val screen = File(root, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(screen.contains("var titleFieldFocused by remember(state.activeNoteId)"))
        assertTrue(screen.contains("suppressBodyFocus = requestTitleFocus || titleFieldFocused"))
        assertTrue(screen.contains("modifier = Modifier.heightIn(max = 520.dp)"))
        assertTrue(screen.contains(".width(304.dp)"))
        assertTrue(screen.contains("onAddTableAt = { x, y -> viewModel.addCanvasTable(posX = x, posY = y) }"))
        assertTrue(screen.contains("Send Note to Gemini App"))

        val canvas = File(root, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(canvas.contains("suppressBodyFocus: Boolean = false"))
        assertTrue(canvas.contains("if (!latestSuppressBodyFocus)"))
        assertTrue(canvas.contains("addVisibleTable()"))
        assertTrue(canvas.contains("ShapeResizeHelper.effectivePadPx"))
        assertTrue(canvas.contains(".weight(1f, fill = false)"))

        val launcher = File(root, "app/src/main/java/com/ideanotes/pro/ai/WebAiSideSheetLauncher.kt").readText()
        assertTrue(launcher.contains("const val GEMINI_APP_PACKAGE = \"com.google.android.apps.bard\""))
        assertTrue(launcher.contains("Intent.ACTION_SEND"))
        assertTrue(launcher.contains("MultiWindowLaunchPolicy.buildAdjacentWindowFlags()"))
        assertEquals(
            MultiWindowLaunchPolicy.FLAG_NEW_TASK or
                MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK or
                MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT,
            MultiWindowLaunchPolicy.buildAdjacentWindowFlags()
        )

        val account = File(root, "app/src/main/java/com/ideanotes/pro/ui/AccountAssistant.kt").readText()
        assertTrue(account.contains("launchGeminiAppAdjacent"))
        assertTrue(account.contains("Send Note to Gemini App"))
        assertTrue(account.contains("val launchNativeGemini: () -> Unit"))
        assertTrue(account.contains("res.onSuccess { msg ->\n            onStatus(msg)\n            close()"))
        assertTrue(screen.contains("onStatus = { viewModel.showStatus(it) }"))
        assertTrue(screen.contains("BackHandler(enabled = state.isMarkdownPreview)"))
        assertTrue(screen.contains("tag.removePrefix(\"#\")"))
        assertTrue(screen.contains("contentDescription = \"Edit note\""))

        val preview = File(root, "app/src/main/java/com/ideanotes/pro/markdown/MarkdownPreviewView.kt").readText()
        assertTrue(preview.contains("val displayTag = tag.removePrefix(\"#\")"))

        val extDialogs = File(root, "app/src/main/java/com/ideanotes/pro/ui/ExtensionsHubDialogs.kt").readText()
        assertTrue(extDialogs.contains("\${tag.removePrefix(\"#\")} (\$count)"))
    }
}

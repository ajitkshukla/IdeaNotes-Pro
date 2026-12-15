package com.ideanotes.pro

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.ideanotes.pro.os.WidgetNoteSnapshotStore
import com.ideanotes.pro.ui.DisplayPreferencesStore
import com.ideanotes.pro.ui.DragAndDropPayloadPolicy
import com.ideanotes.pro.ui.DropAction
import com.ideanotes.pro.ui.IncomingOsPayloadPolicy
import com.ideanotes.pro.ui.IncomingPayloadKind
import com.ideanotes.pro.ui.LockScreenPrivacyPolicy
import com.ideanotes.pro.ui.MultiWindowLaunchPolicy
import com.ideanotes.pro.ui.isPointInTableExteriorResizeHandle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.1.0 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies cross-file wiring and runtime policy behavior for native Android tablet OS features:
 * - Dynamic Color preference persistence (`DisplayPreferencesStore` -> `MainActivity` -> `EInkTheme`)
 * - Lock-screen privacy isolation (`LockScreenPrivacyPolicy`, `IdeaNotesScreen`, `WidgetNoteSnapshotStore`)
 * - Drag-and-drop payload routing (`MainActivity` -> `IdeaNotesScreen` -> `UnifiedNoteCanvas` ->
 *   `DragAndDropPayloadPolicy`) without regressing `isPointInTableExteriorResizeHandle`
 * - Multi-window launch flags, `QuickNoteTileService` (API 34+ `PendingIntent`), and `IdeaNotesWidgetProvider`
 */
class NativeTabletOsIntegrationTest {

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

    private fun fakePrefsContext(prefs: SharedPreferences): Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    }

    private fun resolveRepoFile(relativeFromRepoRoot: String): File {
        val fromAppDir = relativeFromRepoRoot.removePrefix("app/")
        val candidates = listOf(
            File(relativeFromRepoRoot),
            File("../$relativeFromRepoRoot"),
            File(fromAppDir)
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate $relativeFromRepoRoot from user.dir=${System.getProperty("user.dir")}"
            )
    }

    @Test
    fun dynamicColorPreference_persistsInDisplayPreferencesStoreAndWiresIntoThemeAndScreen() {
        val prefs = InMemorySharedPreferences()
        val store = DisplayPreferencesStore(fakePrefsContext(prefs))

        // Default is enabled; toggling persists cleanly
        assertTrue("dynamicColor should default to true", store.isDynamicColorEnabled())
        store.setDynamicColorEnabled(false)
        assertFalse("dynamicColor should persist false", store.isDynamicColorEnabled())
        store.setDynamicColorEnabled(true)
        assertTrue("dynamicColor should persist true", store.isDynamicColorEnabled())

        // Cross-file wiring: DisplayPreferencesStore <-> MainActivity <-> EInkTheme <-> IdeaNotesScreen
        val mainActivitySrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val eInkThemeSrc = resolveRepoFile("core/designsystem/src/main/java/com/ideanotes/pro/ui/EInkTheme.kt").readText()
        val screenSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()

        assertTrue(
            "MainActivity must load and persist dynamicColor via DisplayPreferencesStore",
            mainActivitySrc.contains("dynamicColor = displayPrefs.isDynamicColorEnabled()") &&
                mainActivitySrc.contains("displayPrefs.setDynamicColorEnabled(dynamicColor)")
        )
        assertTrue(
            "MainActivity must pass dynamicColor into IdeaNotesTheme and IdeaNotesScreen",
            Regex("""IdeaNotesTheme\([\s\S]*?dynamicColor\s*=\s*dynamicColor""").containsMatchIn(mainActivitySrc) &&
                Regex("""IdeaNotesScreen\([\s\S]*?dynamicColor\s*=\s*dynamicColor""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "EInkTheme.kt IdeaNotesTheme must accept dynamicColor and gate Material You on SDK >= 31",
            eInkThemeSrc.contains("dynamicColor: Boolean = true") &&
                eInkThemeSrc.contains("dynamicColorEnabled = dynamicColor") &&
                eInkThemeSrc.contains("if (dynamicColorEnabled && sdkInt >= 31)")
        )
        assertTrue(
            "IdeaNotesScreen must accept dynamicColor: Boolean = true",
            screenSrc.contains("dynamicColor: Boolean = true")
        )
    }

    @Test
    fun lockScreenMode_isolatesSidebarAndAiVaultAndPreventsWidgetSnapshotWritesWhileLocked() {
        // 1. Policy verification
        val lockedDecision = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.CREATE_NOTE",
            isDeviceLocked = true,
            useStylusExtra = false
        )
        assertTrue(lockedDecision.isLockedLaunch)
        assertTrue(lockedDecision.isolateFromVault)
        assertTrue(lockedDecision.showUnlockForLibraryChip)
        assertTrue(lockedDecision.preferredStylusMode)

        val unlockedDecision = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.MAIN",
            isDeviceLocked = false,
            useStylusExtra = false
        )
        assertFalse(unlockedDecision.isLockedLaunch)
        assertFalse(unlockedDecision.isolateFromVault)
        assertFalse(unlockedDecision.showUnlockForLibraryChip)

        // 2. WidgetNoteSnapshotStore round-trip works cleanly when unlocked
        val widgetPrefs = InMemorySharedPreferences()
        val ctx = fakePrefsContext(widgetPrefs)
        assertEquals(-1L, WidgetNoteSnapshotStore.loadSnapshot(ctx).noteId)
        WidgetNoteSnapshotStore.saveLatestNote(ctx, noteId = 42L, title = "Unlocked Note", snippet = "Visible snippet")
        val saved = WidgetNoteSnapshotStore.loadSnapshot(ctx)
        assertEquals(42L, saved.noteId)
        assertEquals("Unlocked Note", saved.title)
        assertEquals("Visible snippet", saved.snippet)

        // 3. Cross-file wiring: MainActivity guards WidgetNoteSnapshotStore behind !isLockScreenMode
        //    and IdeaNotesScreen isolates sidebar drawer & AI vault while isLockScreenMode is true
        val mainActivitySrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val screenSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()

        assertTrue(
            "MainActivity must evaluate LockScreenPrivacyPolicy",
            mainActivitySrc.contains("isLockScreenMode = LockScreenPrivacyPolicy.evaluate(")
        )
        val guardedSnapshotPattern = Regex(
            """if\s*\(\s*!isLockScreenMode\s*\)\s*\{[\s\S]*?WidgetNoteSnapshotStore\.saveLatestNote\("""
        )
        assertTrue(
            "MainActivity must prevent WidgetNoteSnapshotStore.saveLatestNote while isLockScreenMode is true",
            guardedSnapshotPattern.containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must pass isLockScreenMode to IdeaNotesScreen",
            mainActivitySrc.contains("isLockScreenMode = isLockScreenMode")
        )
        assertTrue(
            "IdeaNotesScreen must isolate sidebar drawer when isLockScreenMode is true",
            (screenSrc.contains("visible = !isLockScreenMode && showSidebar && !state.isSplitView") || screenSrc.contains("visible = !isFullScreen && !isLockScreenMode && showSidebar && !state.isSplitView"))
        )
        assertTrue(
            "IdeaNotesScreen must isolate AI FAB and AI panel when isLockScreenMode is true",
            screenSrc.contains("if (!showAiPanel && !isLockScreenMode)") &&
                screenSrc.contains("visible = showAiPanel && !isLockScreenMode")
        )
    }

    @Test
    fun dragAndDropCallbacks_wireEndToEndWithoutBreakingTableExteriorResizeHandle() {
        // 1. DragAndDropPayloadPolicy classification
        assertEquals(
            DropAction.IMPORT_PDF,
            DragAndDropPayloadPolicy.classifyDrop(listOf("application/pdf"), hasText = false, hasUri = true)
        )
        assertEquals(
            DropAction.INSERT_IMAGE,
            DragAndDropPayloadPolicy.classifyDrop(listOf("image/png"), hasText = false, hasUri = true)
        )
        assertEquals(
            DropAction.INSERT_TEXT,
            DragAndDropPayloadPolicy.classifyDrop(listOf("text/plain"), hasText = true, hasUri = false)
        )
        assertEquals(
            DropAction.IGNORE,
            DragAndDropPayloadPolicy.classifyDrop(listOf("application/octet-stream"), hasText = false, hasUri = false)
        )

        // 2. Table exterior resize handle hit-testing remains intact
        assertTrue(
            "Point inside bottom-right exterior handle must hit",
            isPointInTableExteriorResizeHandle(
                docX = 412f,
                docY = 315f,
                tableRightPx = 400f,
                tableBottomPx = 300f,
                handleSizePx = 28f
            )
        )
        assertFalse(
            "Point inside table interior must NOT trigger exterior resize handle",
            isPointInTableExteriorResizeHandle(
                docX = 390f,
                docY = 290f,
                tableRightPx = 400f,
                tableBottomPx = 300f,
                handleSizePx = 28f
            )
        )
        assertFalse(
            "Point outside handle bounds must NOT trigger exterior resize handle",
            isPointInTableExteriorResizeHandle(
                docX = 440f,
                docY = 315f,
                tableRightPx = 400f,
                tableBottomPx = 300f,
                handleSizePx = 28f
            )
        )
        assertFalse(
            "Non-finite or non-positive inputs must return false",
            isPointInTableExteriorResizeHandle(Float.NaN, 310f, 400f, 300f, 28f)
        )

        // 3. Cross-file wiring: MainActivity -> IdeaNotesScreen -> UnifiedNoteCanvas -> Modifier.dragAndDropTarget
        val mainActivitySrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val screenSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val canvasSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()

        assertTrue(
            "MainActivity must wire onDropText, onDropImageUri, and onDropPdfUri into IdeaNotesScreen",
            mainActivitySrc.contains("onDropText =") &&
                mainActivitySrc.contains("onDropImageUri =") &&
                mainActivitySrc.contains("onDropPdfUri =")
        )
        assertTrue(
            "IdeaNotesScreen must forward onDropText, onDropImageUri, and onDropPdfUri into UnifiedNoteCanvas",
            screenSrc.contains("onDropText = onDropText") &&
                screenSrc.contains("onDropImageUri = onDropImageUri") &&
                screenSrc.contains("onDropPdfUri = onDropPdfUri")
        )
        assertTrue(
            "UnifiedNoteCanvas must wire Modifier.dragAndDropTarget with DragAndDropPayloadPolicy.classifyDrop",
            canvasSrc.contains(".dragAndDropTarget(") &&
                canvasSrc.contains("DragAndDropPayloadPolicy.classifyDrop(") &&
                canvasSrc.contains("latestOnDropText") &&
                canvasSrc.contains("latestOnDropImageUri") &&
                canvasSrc.contains("latestOnDropPdfUri")
        )
    }

    @Test
    fun multiWindowQuickTileAndWidget_wireIntentActionsFlagsAndApi34PendingIntentSupport() {
        // 1. MultiWindowLaunchPolicy & IncomingOsPayloadPolicy verification
        val expectedFlags = MultiWindowLaunchPolicy.FLAG_NEW_TASK or
            MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK or
            MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT
        assertEquals(expectedFlags, MultiWindowLaunchPolicy.buildAdjacentWindowFlags())
        assertEquals("com.ideanotes.pro.extra.OPEN_NOTE_ID", MultiWindowLaunchPolicy.EXTRA_OPEN_NOTE_ID)

        val openByIdRoute = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.MAIN",
            mimeType = null,
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = 77L,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.OPEN_NOTE_ID, openByIdRoute.kind)
        assertEquals(77L, openByIdRoute.noteId)

        val createRoute = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.CREATE_NOTE",
            mimeType = null,
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.CREATE_NOTE, createRoute.kind)

        // 2. Cross-file wiring across MainActivity, QuickNoteTileService, IdeaNotesWidgetProvider, and AndroidManifest
        val mainActivitySrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        val tileSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/os/QuickNoteTileService.kt").readText()
        val widgetSrc = resolveRepoFile("app/src/main/java/com/ideanotes/pro/os/IdeaNotesWidgetProvider.kt").readText()
        val manifestSrc = resolveRepoFile("app/src/main/AndroidManifest.xml").readText()

        assertTrue(
            "MainActivity must use MultiWindowLaunchPolicy.buildAdjacentWindowFlags() and EXTRA_OPEN_NOTE_ID",
            mainActivitySrc.contains("MultiWindowLaunchPolicy.buildAdjacentWindowFlags()") &&
                mainActivitySrc.contains("MultiWindowLaunchPolicy.EXTRA_OPEN_NOTE_ID")
        )
        assertTrue(
            "MainActivity and AndroidManifest must wire LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE",
            mainActivitySrc.contains("LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE") &&
                manifestSrc.contains("android.permission.LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE")
        )
        assertTrue(
            "QuickNoteTileService must launch ACTION_CREATE_NOTE with API 34+ PendingIntent support",
            tileSrc.contains("Intent.ACTION_CREATE_NOTE") &&
                tileSrc.contains("Build.VERSION_CODES.UPSIDE_DOWN_CAKE") &&
                tileSrc.contains("PendingIntent.getActivity(") &&
                tileSrc.contains("startActivityAndCollapse(pendingIntent)")
        )
        assertTrue(
            "IdeaNotesWidgetProvider must launch ACTION_CREATE_NOTE and pass EXTRA_OPEN_NOTE_ID",
            widgetSrc.contains("Intent.ACTION_CREATE_NOTE") &&
                widgetSrc.contains(MultiWindowLaunchPolicy.EXTRA_OPEN_NOTE_ID)
        )
    }
}

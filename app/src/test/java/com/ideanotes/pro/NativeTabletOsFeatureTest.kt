package com.ideanotes.pro

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class NativeTabletOsFeatureTest {

    companion object {
        private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        private val REMOTE_VIEWS_SAFE_TAGS = setOf(
            "LinearLayout",
            "TextView",
            "ImageView",
            "FrameLayout",
            "RelativeLayout"
        )
    }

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

    private fun parseXml(relativePath: String): Document {
        val file = resolveAppMainFile(relativePath)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newDocumentBuilder().parse(file).apply {
            documentElement.normalize()
        }
    }

    private fun androidAttr(element: Element, localName: String): String {
        val nsValue = element.getAttributeNS(ANDROID_NS, localName)
        return if (nsValue.isNotEmpty()) nsValue else element.getAttribute("android:$localName")
    }

    private fun childElements(parent: Element, tagName: String? = null): List<Element> {
        val result = ArrayList<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (tagName == null || node.tagName == tagName) {
                result.add(node)
            }
        }
        return result
    }

    private fun allElements(doc: Document): List<Element> {
        val nodes = doc.getElementsByTagName("*")
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }

    private fun findMainActivity(manifest: Document): Element {
        val activities = manifest.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val el = activities.item(i) as? Element ?: continue
            if (androidAttr(el, "name") == ".MainActivity") return el
        }
        throw AssertionError(".MainActivity not found in AndroidManifest.xml")
    }

    private fun hasIntentFilter(
        component: Element,
        expectedAction: String,
        expectedMimeType: String? = null
    ): Boolean {
        return childElements(component, "intent-filter").any { filter ->
            val actions = childElements(filter, "action").map { androidAttr(it, "name") }
            if (expectedAction !in actions) return@any false
            if (expectedMimeType == null) return@any true
            val mimeTypes = childElements(filter, "data").map { androidAttr(it, "mimeType") }
            expectedMimeType in mimeTypes
        }
    }

    @Test
    fun manifest_declaresCapturePermissionPredictiveBackAndMainActivityTabletFlags() {
        val manifest = parseXml("AndroidManifest.xml")

        val permissions = (0 until manifest.getElementsByTagName("uses-permission").length)
            .mapNotNull { manifest.getElementsByTagName("uses-permission").item(it) as? Element }
            .map { androidAttr(it, "name") }
            .toSet()
        assertTrue(
            "AndroidManifest.xml must declare LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE permission",
            "android.permission.LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE" in permissions
        )

        val application = manifest.getElementsByTagName("application").item(0) as? Element
        assertNotNull("Expected <application> element in AndroidManifest.xml", application)
        assertEquals("true", androidAttr(application!!, "enableOnBackInvokedCallback"))

        val mainActivity = findMainActivity(manifest)
        assertEquals("true", androidAttr(mainActivity, "resizeableActivity"))
        assertEquals("true", androidAttr(mainActivity, "showWhenLocked"))
        assertEquals("true", androidAttr(mainActivity, "turnScreenOn"))

        val configChanges = androidAttr(mainActivity, "configChanges")
            .split('|')
            .map { it.trim() }
            .toSet()
        for (required in listOf("screenSize", "screenLayout", "smallestScreenSize", "density", "uiMode")) {
            assertTrue(
                ".MainActivity configChanges must include '$required' (found: $configChanges)",
                required in configChanges
            )
        }
    }

    @Test
    fun manifest_mainActivityDeclaresCreateNoteShareAndViewIntentFilters() {
        val manifest = parseXml("AndroidManifest.xml")
        val mainActivity = findMainActivity(manifest)

        assertTrue(
            "Missing ACTION_CREATE_NOTE intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.CREATE_NOTE")
        )
        assertTrue(
            "Missing ACTION_SEND (image/*) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.SEND", "image/*")
        )
        assertTrue(
            "Missing ACTION_SEND (text/plain) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.SEND", "text/plain")
        )
        assertTrue(
            "Missing ACTION_SEND (application/pdf) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.SEND", "application/pdf")
        )
        assertTrue(
            "Missing ACTION_SEND_MULTIPLE (image/*) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.SEND_MULTIPLE", "image/*")
        )
        assertTrue(
            "Missing ACTION_VIEW (application/pdf) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.VIEW", "application/pdf")
        )
        assertTrue(
            "Missing ACTION_VIEW (text/markdown) intent filter",
            hasIntentFilter(mainActivity, "android.intent.action.VIEW", "text/markdown")
        )

        val shortcutsMeta = childElements(mainActivity, "meta-data").firstOrNull {
            androidAttr(it, "name") == "android.app.shortcuts"
        }
        assertNotNull("Expected android.app.shortcuts meta-data on .MainActivity", shortcutsMeta)
        assertEquals("@xml/shortcuts", androidAttr(shortcutsMeta!!, "resource"))
    }

    @Test
    fun manifest_registersQuickNoteTileServiceAndWidgetProvider() {
        val manifest = parseXml("AndroidManifest.xml")

        val services = manifest.getElementsByTagName("service")
        val tileService = (0 until services.length)
            .mapNotNull { services.item(it) as? Element }
            .firstOrNull { androidAttr(it, "name") == ".os.QuickNoteTileService" }
        assertNotNull("Expected .os.QuickNoteTileService in AndroidManifest.xml", tileService)
        assertEquals(
            "android.permission.BIND_QUICK_SETTINGS_TILE",
            androidAttr(tileService!!, "permission")
        )
        assertTrue(
            ".os.QuickNoteTileService must declare QS_TILE intent filter",
            hasIntentFilter(tileService, "android.service.quicksettings.action.QS_TILE")
        )

        val receivers = manifest.getElementsByTagName("receiver")
        val widgetReceiver = (0 until receivers.length)
            .mapNotNull { receivers.item(it) as? Element }
            .firstOrNull { androidAttr(it, "name") == ".os.IdeaNotesWidgetProvider" }
        assertNotNull("Expected .os.IdeaNotesWidgetProvider in AndroidManifest.xml", widgetReceiver)
        assertTrue(
            ".os.IdeaNotesWidgetProvider must declare APPWIDGET_UPDATE intent filter",
            hasIntentFilter(widgetReceiver!!, "android.appwidget.action.APPWIDGET_UPDATE")
        )
        val widgetMeta = childElements(widgetReceiver, "meta-data").firstOrNull {
            androidAttr(it, "name") == "android.appwidget.provider"
        }
        assertNotNull("Expected android.appwidget.provider meta-data on IdeaNotesWidgetProvider", widgetMeta)
        assertEquals("@xml/ideanotes_widget_info", androidAttr(widgetMeta!!, "resource"))
    }

    @Test
    fun widgetQuickLayoutXml_usesOnlyRemoteViewsSafeTagsAndRequiredIds() {
        val doc = parseXml("res/layout/widget_ideanotes_quick.xml")
        val elements = allElements(doc)
        assertTrue("Widget layout must not be empty", elements.isNotEmpty())

        for (el in elements) {
            assertTrue(
                "Tag <${el.tagName}> is not in RemoteViews-safe allowlist $REMOTE_VIEWS_SAFE_TAGS",
                el.tagName in REMOTE_VIEWS_SAFE_TAGS
            )
        }

        val byId = elements
            .mapNotNull { el ->
                val id = androidAttr(el, "id")
                if (id.isNotEmpty()) id to el else null
            }
            .toMap()

        assertNotNull("Expected @+id/widget_root", byId["@+id/widget_root"])
        val newInkBtn = byId["@+id/widget_btn_new_ink"]
        assertNotNull("Expected @+id/widget_btn_new_ink", newInkBtn)
        assertEquals("48dp", androidAttr(newInkBtn!!, "minHeight"))
        assertNotNull("Expected @+id/widget_note_title", byId["@+id/widget_note_title"])
        assertNotNull("Expected @+id/widget_note_snippet", byId["@+id/widget_note_snippet"])
    }

    @Test
    fun widgetProviderInfoXml_declaresTwoAxisResizeAndHomeScreenCategory() {
        val doc = parseXml("res/xml/ideanotes_widget_info.xml")
        val root = doc.documentElement
        assertEquals("appwidget-provider", root.tagName)
        assertEquals("horizontal|vertical", androidAttr(root, "resizeMode"))
        assertEquals("home_screen", androidAttr(root, "widgetCategory"))
        assertEquals("@layout/widget_ideanotes_quick", androidAttr(root, "initialLayout"))
    }

    @Test
    fun shortcutsXml_declaresStaticCreateNoteAndMainShortcuts() {
        val doc = parseXml("res/xml/shortcuts.xml")
        val root = doc.documentElement
        assertEquals("shortcuts", root.tagName)

        val shortcuts = childElements(root, "shortcut")
        assertTrue("Expected at least 2 static shortcuts", shortcuts.size >= 2)

        val enabledActions = shortcuts
            .filter { androidAttr(it, "enabled") == "true" }
            .flatMap { shortcut -> childElements(shortcut, "intent") }
            .map { intent -> androidAttr(intent, "action") to androidAttr(intent, "targetClass") }
            .toSet()

        assertTrue(
            "Expected enabled static shortcut launching ACTION_CREATE_NOTE on MainActivity",
            ("android.intent.action.CREATE_NOTE" to "com.ideanotes.pro.MainActivity") in enabledActions
        )
        assertTrue(
            "Expected enabled static shortcut launching ACTION_MAIN on MainActivity",
            ("android.intent.action.MAIN" to "com.ideanotes.pro.MainActivity") in enabledActions
        )
    }
}

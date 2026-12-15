package com.ideanotes.pro

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class Story05EdgeToEdgeAndThemesFeatureTest {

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

    private fun parseThemeItems(xmlFile: File, styleName: String): Pair<String, Map<String, String>> {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(xmlFile)
        val styles = doc.getElementsByTagName("style")
        for (i in 0 until styles.length) {
            val styleEl = styles.item(i) as? Element ?: continue
            if (styleEl.getAttribute("name") == styleName) {
                val parentAttr = styleEl.getAttribute("parent")
                val items = LinkedHashMap<String, String>()
                val itemNodes = styleEl.getElementsByTagName("item")
                for (j in 0 until itemNodes.length) {
                    val itemEl = itemNodes.item(j) as? Element ?: continue
                    items[itemEl.getAttribute("name")] = itemEl.textContent.trim()
                }
                return parentAttr to items
            }
        }
        throw AssertionError("Style '$styleName' not found in ${xmlFile.path}")
    }

    @Test
    fun mainActivity_importsAndCallsEnableEdgeToEdgeWithSystemBarStyle() {
        val mainActivity = resolveAppMainFile("java/com/ideanotes/pro/MainActivity.kt")
        val source = mainActivity.readText()

        assertTrue(
            "MainActivity.kt must import androidx.activity.enableEdgeToEdge",
            source.contains("import androidx.activity.enableEdgeToEdge")
        )
        assertTrue(
            "MainActivity.kt must import androidx.activity.SystemBarStyle",
            source.contains("import androidx.activity.SystemBarStyle")
        )
        assertTrue(
            "MainActivity.kt must invoke enableEdgeToEdge(...)",
            source.contains("enableEdgeToEdge(")
        )
        assertTrue(
            "enableEdgeToEdge call must configure statusBarStyle and navigationBarStyle",
            source.contains("statusBarStyle =") && source.contains("navigationBarStyle =")
        )
        assertTrue(
            "MainActivity.kt must support both light and dark SystemBarStyle modes",
            source.contains("SystemBarStyle.light(") && source.contains("SystemBarStyle.dark(")
        )
    }

    @Test
    fun mainActivity_disablesNavigationBarContrastEnforcementOnApi29Plus() {
        val mainActivity = resolveAppMainFile("java/com/ideanotes/pro/MainActivity.kt")
        val source = mainActivity.readText()

        val api29GuardRegex = Regex("""Build\.VERSION\.SDK_INT\s*>=\s*Build\.VERSION_CODES\.Q""")
        assertTrue(
            "MainActivity.kt must guard API 29+ contrast setting with Build.VERSION_CODES.Q",
            api29GuardRegex.containsMatchIn(source)
        )
        assertTrue(
            "MainActivity.kt must disable navigation bar contrast enforcement",
            source.contains("isNavigationBarContrastEnforced = false")
        )
    }

    @Test
    fun mainActivity_doesNotAssignDeprecatedWindowSystemBarColors() {
        val mainActivity = resolveAppMainFile("java/com/ideanotes/pro/MainActivity.kt")
        val source = mainActivity.readText()

        val deprecatedStatusBarAssign = Regex("""window\.statusBarColor\s*=""")
        val deprecatedNavBarAssign = Regex("""window\.navigationBarColor\s*=""")

        assertFalse(
            "MainActivity.kt must not assign deprecated window.statusBarColor",
            deprecatedStatusBarAssign.containsMatchIn(source)
        )
        assertFalse(
            "MainActivity.kt must not assign deprecated window.navigationBarColor",
            deprecatedNavBarAssign.containsMatchIn(source)
        )
    }

    @Test
    fun baseThemesXml_definesThemeIdeaNotesProWithDarkSafeWindowBackgroundAndTransparentBars() {
        val themesFile = resolveAppMainFile("res/values/themes.xml")
        assertTrue("values/themes.xml must exist", themesFile.isFile)

        val (parent, items) = parseThemeItems(themesFile, "Theme.IdeaNotesPro")
        assertNotNull(parent)
        assertEquals("#161618", items["android:windowBackground"])
        assertEquals("@android:color/transparent", items["android:statusBarColor"])
        assertEquals("@android:color/transparent", items["android:navigationBarColor"])
    }

    @Test
    fun nightThemesXml_existsAndDefinesDarkMaterialThemeWithTransparentBars() {
        val nightThemesFile = resolveAppMainFile("res/values-night/themes.xml")
        assertTrue("values-night/themes.xml must exist", nightThemesFile.isFile)

        val (parent, items) = parseThemeItems(nightThemesFile, "Theme.IdeaNotesPro")
        assertEquals("android:Theme.Material.NoActionBar", parent)
        assertEquals("#161618", items["android:windowBackground"])
        assertEquals("@android:color/transparent", items["android:statusBarColor"])
        assertEquals("@android:color/transparent", items["android:navigationBarColor"])
    }

    @Test
    fun dayAndNightThemesXml_shareConsistentWindowBackgroundAndTransparentBars() {
        val (_, dayItems) = parseThemeItems(
            resolveAppMainFile("res/values/themes.xml"),
            "Theme.IdeaNotesPro"
        )
        val (_, nightItems) = parseThemeItems(
            resolveAppMainFile("res/values-night/themes.xml"),
            "Theme.IdeaNotesPro"
        )

        assertEquals(dayItems["android:windowBackground"], nightItems["android:windowBackground"])
        assertEquals(dayItems["android:statusBarColor"], nightItems["android:statusBarColor"])
        assertEquals(dayItems["android:navigationBarColor"], nightItems["android:navigationBarColor"])
    }
}

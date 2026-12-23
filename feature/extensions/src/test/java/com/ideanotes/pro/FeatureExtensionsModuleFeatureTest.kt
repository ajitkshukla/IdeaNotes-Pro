package com.ideanotes.pro

import android.content.Context
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomAiActionExtension
import com.ideanotes.pro.extensions.CustomExtensionPack
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.ExtensionPreferencesStore
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.formatCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureExtensionsModuleFeatureTest {

    @Test
    fun pomodoroMode_definesClassicAndDeepDurationsAndLabels() {
        val modes = PomodoroMode.values()
        assertEquals(2, modes.size)

        assertEquals("25/5", PomodoroMode.CLASSIC.label)
        assertEquals(25, PomodoroMode.CLASSIC.focusMinutes)
        assertEquals(5, PomodoroMode.CLASSIC.breakMinutes)

        assertEquals("50/10", PomodoroMode.DEEP.label)
        assertEquals(50, PomodoroMode.DEEP.focusMinutes)
        assertEquals(10, PomodoroMode.DEEP.breakMinutes)
    }

    @Test
    fun formatCountdown_formatsZeroNegativeStandardAndLongDurations() {
        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:00", formatCountdown(-15))
        assertEquals("00:05", formatCountdown(5))
        assertEquals("01:05", formatCountdown(65))
        assertEquals("25:00", formatCountdown(PomodoroMode.CLASSIC.focusMinutes * 60))
        assertEquals("50:00", formatCountdown(PomodoroMode.DEEP.focusMinutes * 60))
        assertEquals("61:01", formatCountdown(3_661))
    }

    @Test
    fun coreExtensionId_exposesUniqueIdsDefaultEnabledSetAndLookup() {
        val allEntries = CoreExtensionId.values()
        assertEquals(6, allEntries.size)

        val uniqueIds = allEntries.map { it.id }.toSet()
        assertEquals(allEntries.size, uniqueIds.size)
        assertTrue(allEntries.all { it.id.isNotBlank() && it.title.isNotBlank() && it.description.isNotBlank() })

        val defaults = CoreExtensionId.defaultEnabledIds()
        assertEquals(allEntries.filter { it.defaultEnabled }.map { it.id }.toSet(), defaults)
        assertTrue("pomodoro_timer" in defaults)
        assertTrue("daily_notes" in defaults)
        assertTrue("stylus_pro" in defaults)

        assertEquals(CoreExtensionId.POMODORO_TIMER, CoreExtensionId.fromId("pomodoro_timer"))
        assertEquals(CoreExtensionId.FLASHCARDS, CoreExtensionId.fromId("flashcards_sm2"))
        assertNull(CoreExtensionId.fromId("unknown_extension"))
    }

    @Test
    fun extensionPackCodec_roundTripsSinglePackAndPackList() {
        val starter = ExtensionPackCodec.starterStudyPack()
        val encodedSingle = ExtensionPackCodec.encodePack(starter)
        val decodedSingle = ExtensionPackCodec.decodePack(encodedSingle)

        assertTrue(decodedSingle.isSuccess)
        assertEquals(starter, decodedSingle.getOrThrow())
        assertEquals(2, decodedSingle.getOrThrow().templates.size)
        assertEquals(3, decodedSingle.getOrThrow().aiActions.size)

        val customPack = CustomExtensionPack(
            id = "pack_custom_qa",
            name = "QA Pack",
            description = "Regression checklist templates",
            version = "2.1",
            enabled = false,
            templates = listOf(
                CustomTemplateExtension(
                    id = "tpl_bug",
                    name = "Bug Report",
                    slashCommand = "/bug",
                    body = "# Bug: {{title}}"
                )
            ),
            aiActions = listOf(
                CustomAiActionExtension(
                    id = "ai_triage",
                    label = "Triage Bug",
                    prompt = "Classify severity and reproduction steps."
                )
            )
        )

        val encodedList = ExtensionPackCodec.encodePacks(listOf(starter, customPack))
        val decodedList = ExtensionPackCodec.decodePacks(encodedList)
        assertEquals(listOf(starter, customPack), decodedList)
    }

    @Test
    fun extensionPackCodec_handlesInvalidBlankAndNormalizedPayloads() {
        assertTrue(ExtensionPackCodec.decodePack("").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("   ").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("{invalid-json").isFailure)
        assertTrue(ExtensionPackCodec.decodePack("""{"name":"   "}""").isFailure)

        val normalizedResult = ExtensionPackCodec.decodePack(
            """
            {
              "name": "Lab Notes Pack",
              "templates": [
                {"name": "Chem Lab", "slashCommand": "chem", "body": "# Lab"},
                {"name": "Ignored Empty", "body": ""}
              ],
              "aiActions": [
                {"label": "Summarize", "prompt": "Summarize key results."},
                {"label": "Missing Prompt", "prompt": "   "}
              ]
            }
            """.trimIndent()
        )
        assertTrue(normalizedResult.isSuccess)
        val pack = normalizedResult.getOrThrow()
        assertEquals("pack_lab_notes_pack", pack.id)
        assertEquals("1.0", pack.version)
        assertTrue(pack.enabled)
        assertEquals(1, pack.templates.size)
        assertEquals("/chem", pack.templates.first().slashCommand)
        assertEquals(1, pack.aiActions.size)

        assertTrue(ExtensionPackCodec.decodePacks("").isEmpty())
        assertTrue(ExtensionPackCodec.decodePacks("not-a-json-array").isEmpty())
    }

    @Test
    fun extensionPackCodec_builtInTemplates_followSlashCommandContract() {
        val templates = ExtensionPackCodec.builtInTemplates()
        assertEquals(6, templates.size)
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        assertTrue(templates.all { it.slashCommand.startsWith("/") && it.body.isNotBlank() })
    }

    @Test
    fun extensionPreferencesStore_exposesExpectedPublicContract() {
        val clazz = ExtensionPreferencesStore::class.java
        assertNotNull(clazz.getDeclaredConstructor(Context::class.java))
        val methods = clazz.methods.map { it.name }.toSet()
        assertTrue("loadEnabledCoreIds" in methods)
        assertTrue("saveEnabledCoreIds" in methods)
        assertTrue("loadCustomPacks" in methods)
        assertTrue("saveCustomPacks" in methods)
    }
}

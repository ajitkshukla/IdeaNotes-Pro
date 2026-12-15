package com.ideanotes.pro

import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V25EInkAndMinimalistTest {

    @Test
    fun defaultDisplayPrefs_startsMinimalistWithSidebarAndAiHidden() {
        val prefs = WorkspaceDisplayPrefs()

        assertFalse(prefs.eInkMode)
        assertTrue(prefs.minimalistMode)
        assertFalse(prefs.sidebarOpen)
        assertFalse(prefs.aiPanelOpen)
    }

    @Test
    fun toggleEInk_flipsEInkModeWithoutChangingMinimalist() {
        val initial = WorkspaceDisplayPrefs(eInkMode = false, minimalistMode = true)
        val enabled = initial.toggleEInk()

        assertTrue(enabled.eInkMode)
        assertTrue(enabled.minimalistMode)
        assertEquals(initial.sidebarOpen, enabled.sidebarOpen)
        assertEquals(initial.aiPanelOpen, enabled.aiPanelOpen)

        val disabled = enabled.toggleEInk()
        assertFalse(disabled.eInkMode)
        assertTrue(disabled.minimalistMode)
    }

    @Test
    fun toggleMinimalist_flipsMinimalistMode() {
        val initial = WorkspaceDisplayPrefs(eInkMode = true, minimalistMode = true)
        val toggledOff = initial.toggleMinimalist()

        assertFalse(toggledOff.minimalistMode)
        assertTrue(toggledOff.eInkMode)

        val toggledOn = toggledOff.toggleMinimalist()
        assertTrue(toggledOn.minimalistMode)
        assertTrue(toggledOn.eInkMode)
    }

    @Test
    fun eInkPalette_hasHighContrastBetweenInkAndPaper() {
        val ratio = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, EInkPalette.PAPER_BG)

        assertTrue("Expected contrast ratio >= 14.0, got $ratio", ratio >= 14.0)
    }

    @Test
    fun eInkPalette_secondaryInkMeetsWcagAaContrastOnPaper() {
        val ratio = EInkPalette.contrastRatio(EInkPalette.INK_SECONDARY, EInkPalette.PAPER_BG)

        assertTrue("Expected contrast ratio >= 7.0, got $ratio", ratio >= 7.0)
    }

    @Test
    fun eInkPalette_paperBackgroundIsLightMatte() {
        val luminance = EInkPalette.relativeLuminance(EInkPalette.PAPER_BG)

        assertTrue("Expected paper luminance > 0.85, got $luminance", luminance > 0.85)
    }

    @Test
    fun contrastRatio_isSymmetricAndAtLeastOne() {
        val forward = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, EInkPalette.PAPER_BG)
        val reverse = EInkPalette.contrastRatio(EInkPalette.PAPER_BG, EInkPalette.INK_PRIMARY)
        val identical = EInkPalette.contrastRatio(EInkPalette.SURFACE_CARD, EInkPalette.SURFACE_CARD)

        assertEquals(forward, reverse, 1e-9)
        assertEquals(1.0, identical, 1e-9)
        assertTrue(forward >= 1.0)
    }

    @Test
    fun eInkTone_cyclesThroughPaperWarmAmber() {
        assertEquals("Paper", EInkTone.PAPER.label)
        assertEquals("Warm", EInkTone.WARM.label)
        assertEquals("Amber", EInkTone.AMBER.label)

        assertEquals(EInkTone.WARM, EInkTone.PAPER.next())
        assertEquals(EInkTone.AMBER, EInkTone.WARM.next())
        assertEquals(EInkTone.PAPER, EInkTone.AMBER.next())
    }

    @Test
    fun eInkTones_allMaintainHighInkContrast() {
        for (tone in EInkTone.entries) {
            val ratio = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.paperBg)
            assertTrue(
                "Expected contrast ratio >= 12.0 for ${tone.name}, got $ratio",
                ratio >= 12.0
            )
        }
    }
}

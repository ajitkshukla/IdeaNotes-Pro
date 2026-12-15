package com.ideanotes.pro.ink

import com.ideanotes.pro.extensions.CoreExtensionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V2100StylusProAndExtensionsUnitTest {

    // -------------------------------------------------------------------------
    // StylusShortcutRouter — Keycode Constants & Action Routing
    // -------------------------------------------------------------------------

    @Test
    fun stylusShortcutRouter_keycodeConstantsMatchAndroidKeyEventValues() {
        assertEquals(24, StylusShortcutRouter.KEYCODE_VOLUME_UP)
        assertEquals(25, StylusShortcutRouter.KEYCODE_VOLUME_DOWN)
        assertEquals(92, StylusShortcutRouter.KEYCODE_PAGE_UP)
        assertEquals(93, StylusShortcutRouter.KEYCODE_PAGE_DOWN)
        assertEquals(308, StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY)
        assertEquals(309, StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY)
        assertEquals(310, StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY)
        assertEquals(311, StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL)
    }

    @Test
    fun resolveAction_primaryButton_togglesPenEraserRegardlessOfPagedOrTextFocus() {
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = true
            )
        )
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
    }

    @Test
    fun resolveAction_secondaryButton_triggersUndoStrokeAcrossModes() {
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
    }

    @Test
    fun resolveAction_tailButton_triggersUndoStrokeAcrossModes() {
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
    }

    @Test
    fun resolveAction_pageDown_navigatesNextPageWhenPagedAndUnfocused() {
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        // Verify default parameter isTextInputFocused = false
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = true
            )
        )
    }

    @Test
    fun resolveAction_volumeDown_navigatesNextPageWhenPagedAndUnfocused() {
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
    }

    @Test
    fun resolveAction_pageUp_navigatesPreviousPageWhenPagedAndUnfocused() {
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true
            )
        )
    }

    @Test
    fun resolveAction_volumeUp_navigatesPreviousPageWhenPagedAndUnfocused() {
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
    }

    @Test
    fun resolveAction_nonPagedMode_suppressesPageAndVolumeKeysWhileAllowingStylusButtons() {
        val suppressedKeys = listOf(
            StylusShortcutRouter.KEYCODE_PAGE_UP,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
            StylusShortcutRouter.KEYCODE_VOLUME_UP,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN
        )
        for (keyCode in suppressedKeys) {
            assertNull(
                "Expected keyCode $keyCode to be suppressed when isPagedMode=false",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = true,
                    isPagedMode = false,
                    isTextInputFocused = false
                )
            )
        }

        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
    }

    @Test
    fun resolveAction_textInputFocused_suppressesPageAndVolumeKeysEvenInPagedMode() {
        val suppressedKeys = listOf(
            StylusShortcutRouter.KEYCODE_PAGE_UP,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
            StylusShortcutRouter.KEYCODE_VOLUME_UP,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN
        )
        for (keyCode in suppressedKeys) {
            assertNull(
                "Expected keyCode $keyCode to be suppressed when isTextInputFocused=true",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = true,
                    isPagedMode = true,
                    isTextInputFocused = true
                )
            )
        }
    }

    @Test
    fun resolveAction_stylusProDisabled_returnsNullForEveryKeycode() {
        val allMappedAndKnownKeys = listOf(
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
            StylusShortcutRouter.KEYCODE_PAGE_UP,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
            StylusShortcutRouter.KEYCODE_VOLUME_UP
        )
        for (keyCode in allMappedAndKnownKeys) {
            for (isPaged in listOf(true, false)) {
                for (isTextFocused in listOf(true, false)) {
                    assertNull(
                        "Expected null when stylusProEnabled=false (key=$keyCode, paged=$isPaged, textFocused=$isTextFocused)",
                        StylusShortcutRouter.resolveAction(
                            keyCode = keyCode,
                            stylusProEnabled = false,
                            isPagedMode = isPaged,
                            isTextInputFocused = isTextFocused
                        )
                    )
                }
            }
        }
    }

    @Test
    fun resolveAction_unmappedAndBoundaryKeycodes_returnNull() {
        val unmappedKeycodes = listOf(
            0,
            -1,
            Int.MIN_VALUE,
            Int.MAX_VALUE,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
            23,
            26,
            91,
            94,
            307,
            312
        )
        for (keyCode in unmappedKeycodes) {
            assertNull(
                "Expected unmapped keyCode $keyCode to return null",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = true,
                    isPagedMode = true,
                    isTextInputFocused = false
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // CoreExtensionId.STYLUS_PRO
    // -------------------------------------------------------------------------

    @Test
    fun coreExtensionStylusPro_hasExpectedIdDefaultEnabledAndNonBlankMetadata() {
        val ext = CoreExtensionId.STYLUS_PRO
        assertEquals("stylus_pro", ext.id)
        assertTrue(ext.defaultEnabled)
        assertTrue("Title must be non-blank", ext.title.isNotBlank())
        assertTrue("Description must be non-blank", ext.description.isNotBlank())
    }

    @Test
    fun coreExtensionDefaultEnabledIds_containsStylusProAndHasSizeSix() {
        val defaults = CoreExtensionId.defaultEnabledIds()
        assertEquals(6, defaults.size)
        assertTrue(CoreExtensionId.STYLUS_PRO.id in defaults)
        assertTrue("stylus_pro" in defaults)
        assertEquals(CoreExtensionId.values().map { it.id }.toSet(), defaults)
    }

    @Test
    fun coreExtensionFromId_resolvesStylusProExactMatch() {
        assertEquals(CoreExtensionId.STYLUS_PRO, CoreExtensionId.fromId("stylus_pro"))
    }

    @Test
    fun coreExtensionFromId_rejectsCaseMismatchWhitespaceAndUnknownIds() {
        assertNull(CoreExtensionId.fromId("STYLUS_PRO"))
        assertNull(CoreExtensionId.fromId("Stylus_Pro"))
        assertNull(CoreExtensionId.fromId(" stylus_pro "))
        assertNull(CoreExtensionId.fromId(""))
        assertNull(CoreExtensionId.fromId("stylus"))
    }
}

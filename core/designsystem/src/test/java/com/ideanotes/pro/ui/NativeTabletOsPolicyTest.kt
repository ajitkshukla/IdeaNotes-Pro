package com.ideanotes.pro.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for tablet OS policies:
 * [NativeThemePolicy], [LockScreenPrivacyPolicy], [IncomingOsPayloadPolicy],
 * [DragAndDropPayloadPolicy], [MultiWindowLaunchPolicy], and v3.1.6 [StylusHandwritingRoutingPolicy].
 */
class NativeTabletOsPolicyTest {

    // --- NativeThemePolicy ---

    @Test
    fun nativeThemePolicy_eInkModeAlwaysTakesPrecedenceOverDynamicAndDark() {
        assertEquals(
            NativeThemeMode.E_INK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = true,
                dynamicColorEnabled = true,
                darkMode = true,
                sdkInt = 35
            )
        )
        assertEquals(
            NativeThemeMode.E_INK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = true,
                dynamicColorEnabled = true,
                darkMode = false,
                sdkInt = 35
            )
        )
        assertEquals(
            NativeThemeMode.E_INK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = true,
                dynamicColorEnabled = false,
                darkMode = true,
                sdkInt = 30
            )
        )
    }

    @Test
    fun nativeThemePolicy_api31PlusWithDynamicColor_resolvesDynamicDarkAndLight() {
        assertEquals(
            NativeThemeMode.DYNAMIC_DARK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = true,
                sdkInt = 31
            )
        )
        assertEquals(
            NativeThemeMode.DYNAMIC_LIGHT,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = false,
                sdkInt = 31
            )
        )
        assertEquals(
            NativeThemeMode.DYNAMIC_DARK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = true,
                sdkInt = 35
            )
        )
        assertEquals(
            NativeThemeMode.DYNAMIC_LIGHT,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = false,
                sdkInt = 35
            )
        )
    }

    @Test
    fun nativeThemePolicy_api30OrDynamicDisabled_fallsBackToObsidianDarkAndPaperLight() {
        assertEquals(
            NativeThemeMode.OBSIDIAN_DARK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = true,
                sdkInt = 30
            )
        )
        assertEquals(
            NativeThemeMode.PAPER_LIGHT,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = true,
                darkMode = false,
                sdkInt = 30
            )
        )
        assertEquals(
            NativeThemeMode.OBSIDIAN_DARK,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = false,
                darkMode = true,
                sdkInt = 35
            )
        )
        assertEquals(
            NativeThemeMode.PAPER_LIGHT,
            NativeThemePolicy.resolveThemeMode(
                eInkMode = false,
                dynamicColorEnabled = false,
                darkMode = false,
                sdkInt = 35
            )
        )
    }

    // --- LockScreenPrivacyPolicy ---

    @Test
    fun lockScreenPrivacyPolicy_whenLocked_alwaysIsolatesFromVaultAndRespectsCreateNoteStylusMode() {
        val createNoteDecision = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.CREATE_NOTE",
            isDeviceLocked = true,
            useStylusExtra = false
        )
        assertTrue(createNoteDecision.isLockedLaunch)
        assertTrue(createNoteDecision.isolateFromVault)
        assertTrue(createNoteDecision.showUnlockForLibraryChip)
        assertTrue(createNoteDecision.preferredStylusMode)

        val genericLockedNoStylus = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.MAIN",
            isDeviceLocked = true,
            useStylusExtra = false
        )
        assertTrue(genericLockedNoStylus.isLockedLaunch)
        assertTrue(genericLockedNoStylus.isolateFromVault)
        assertTrue(genericLockedNoStylus.showUnlockForLibraryChip)
        assertFalse(genericLockedNoStylus.preferredStylusMode)

        val genericLockedWithStylus = LockScreenPrivacyPolicy.evaluate(
            action = null,
            isDeviceLocked = true,
            useStylusExtra = true
        )
        assertTrue(genericLockedWithStylus.isLockedLaunch)
        assertTrue(genericLockedWithStylus.isolateFromVault)
        assertTrue(genericLockedWithStylus.showUnlockForLibraryChip)
        assertTrue(genericLockedWithStylus.preferredStylusMode)
    }

    @Test
    fun lockScreenPrivacyPolicy_whenUnlocked_neverIsolatesFromVaultAndPreservesStylusExtra() {
        val unlockedNoStylus = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.CREATE_NOTE",
            isDeviceLocked = false,
            useStylusExtra = false
        )
        assertFalse(unlockedNoStylus.isLockedLaunch)
        assertFalse(unlockedNoStylus.isolateFromVault)
        assertFalse(unlockedNoStylus.showUnlockForLibraryChip)
        assertFalse(unlockedNoStylus.preferredStylusMode)

        val unlockedWithStylus = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.CREATE_NOTE",
            isDeviceLocked = false,
            useStylusExtra = true
        )
        assertFalse(unlockedWithStylus.isLockedLaunch)
        assertFalse(unlockedWithStylus.isolateFromVault)
        assertFalse(unlockedWithStylus.showUnlockForLibraryChip)
        assertTrue(unlockedWithStylus.preferredStylusMode)
    }

    // --- IncomingOsPayloadPolicy ---

    @Test
    fun incomingOsPayloadPolicy_whenLocked_overridesExplicitNoteIdWithLockScreenQuickNote() {
        val route = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.VIEW",
            mimeType = "application/pdf",
            hasSingleStream = true,
            hasMultipleStreams = false,
            hasText = true,
            explicitNoteId = 42L,
            isDeviceLocked = true
        )
        assertEquals(IncomingPayloadKind.LOCK_SCREEN_QUICK_NOTE, route.kind)
        assertNull(route.noteId)
        assertTrue(route.isLockScreenSafe)
    }

    @Test
    fun incomingOsPayloadPolicy_unlockedWithExplicitNoteId_routesToOpenNoteId() {
        val route = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.MAIN",
            mimeType = null,
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = 99L,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.OPEN_NOTE_ID, route.kind)
        assertEquals(99L, route.noteId)
        assertFalse(route.isLockScreenSafe)

        // Non-positive explicitNoteId falls through to action routing
        val zeroIdFallback = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.CREATE_NOTE",
            mimeType = null,
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = 0L,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.CREATE_NOTE, zeroIdFallback.kind)
    }

    @Test
    fun incomingOsPayloadPolicy_createNoteAndSendActions_routeAllShareKinds() {
        val createNote = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.CREATE_NOTE",
            mimeType = null,
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.CREATE_NOTE, createNote.kind)

        val shareText = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.SEND",
            mimeType = "text/plain",
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = true,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.SHARE_TEXT, shareText.kind)

        val shareSingleImage = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.SEND",
            mimeType = "IMAGE/PNG",
            hasSingleStream = true,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.SHARE_SINGLE_IMAGE, shareSingleImage.kind)

        val shareMultipleImages = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.SEND_MULTIPLE",
            mimeType = "image/jpeg",
            hasSingleStream = false,
            hasMultipleStreams = true,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.SHARE_MULTIPLE_IMAGES, shareMultipleImages.kind)

        val sendPdf = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.SEND",
            mimeType = " APPLICATION/PDF ",
            hasSingleStream = true,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.OPEN_PDF, sendPdf.kind)
    }

    @Test
    fun incomingOsPayloadPolicy_viewActions_routePdfAndMarkdownVariants() {
        val viewPdf = IncomingOsPayloadPolicy.resolveRoute(
            action = "android.intent.action.VIEW",
            mimeType = "application/pdf",
            hasSingleStream = false,
            hasMultipleStreams = false,
            hasText = false,
            explicitNoteId = null,
            isDeviceLocked = false
        )
        assertEquals(IncomingPayloadKind.OPEN_PDF, viewPdf.kind)

        for (mdMime in listOf("text/markdown", "text/x-markdown", "text/plain", "TEXT/MARKDOWN")) {
            val viewMd = IncomingOsPayloadPolicy.resolveRoute(
                action = "android.intent.action.VIEW",
                mimeType = mdMime,
                hasSingleStream = false,
                hasMultipleStreams = false,
                hasText = false,
                explicitNoteId = null,
                isDeviceLocked = false
            )
            assertEquals("Expected OPEN_MARKDOWN for VIEW mime=$mdMime", IncomingPayloadKind.OPEN_MARKDOWN, viewMd.kind)
        }
    }

    @Test
    fun incomingOsPayloadPolicy_unsupportedOrIncompletePayloads_routeToNone() {
        val cases = listOf(
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.MAIN", null, false, false, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute(null, "text/plain", false, false, true, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND", "image/png", false, false, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND", "text/plain", false, false, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND", "application/pdf", false, false, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND_MULTIPLE", "image/*", false, false, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND_MULTIPLE", "application/pdf", false, true, false, null, false),
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.VIEW", "image/png", true, false, false, null, false)
        )
        for (route in cases) {
            assertEquals(IncomingPayloadKind.NONE, route.kind)
        }
    }

    // --- DragAndDropPayloadPolicy ---

    @Test
    fun dragAndDropPayloadPolicy_classifyDrop_enforcesPriorityOrderPdfOverImageOverText() {
        assertEquals(
            DropAction.IMPORT_PDF,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("text/plain", "image/png", "application/pdf"),
                hasText = true,
                hasUri = true
            )
        )
        assertEquals(
            DropAction.INSERT_IMAGE,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("text/plain", "image/webp"),
                hasText = true,
                hasUri = true
            )
        )
        assertEquals(
            DropAction.INSERT_TEXT,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("text/plain"),
                hasText = false,
                hasUri = false
            )
        )
        assertEquals(
            DropAction.IGNORE,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("application/octet-stream"),
                hasText = false,
                hasUri = true
            )
        )
    }

    @Test
    fun dragAndDropPayloadPolicy_classifyDrop_normalizesUppercaseAndWhitespaceMimeTypes() {
        assertEquals(
            DropAction.IMPORT_PDF,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf(" APPLICATION/PDF "),
                hasText = false,
                hasUri = true
            )
        )
        assertEquals(
            DropAction.INSERT_IMAGE,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf(" IMAGE/PNG "),
                hasText = false,
                hasUri = true
            )
        )
        assertEquals(
            DropAction.INSERT_TEXT,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf(" TEXT/HTML "),
                hasText = false,
                hasUri = false
            )
        )
    }

    @Test
    fun dragAndDropPayloadPolicy_classifyDrop_missingUriFallsBackToTextOrIgnore() {
        // Without a URI, PDF/image MIME types fall back to INSERT_TEXT when text is available
        assertEquals(
            DropAction.INSERT_TEXT,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("application/pdf", "image/jpeg"),
                hasText = true,
                hasUri = false
            )
        )
        // Without a URI and without text or text/* MIME, drop is ignored
        assertEquals(
            DropAction.IGNORE,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = listOf("application/pdf", "image/jpeg"),
                hasText = false,
                hasUri = false
            )
        )
        assertEquals(
            DropAction.IGNORE,
            DragAndDropPayloadPolicy.classifyDrop(
                mimeTypes = emptyList(),
                hasText = false,
                hasUri = false
            )
        )
    }

    // --- MultiWindowLaunchPolicy ---

    @Test
    fun multiWindowLaunchPolicy_buildAdjacentWindowFlags_setsNewTaskMultipleTaskAndLaunchAdjacentBits() {
        val flags = MultiWindowLaunchPolicy.buildAdjacentWindowFlags()
        assertTrue(
            "FLAG_NEW_TASK bit must be set",
            (flags and MultiWindowLaunchPolicy.FLAG_NEW_TASK) == MultiWindowLaunchPolicy.FLAG_NEW_TASK
        )
        assertTrue(
            "FLAG_MULTIPLE_TASK bit must be set",
            (flags and MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK) == MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK
        )
        assertTrue(
            "FLAG_LAUNCH_ADJACENT bit must be set",
            (flags and MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT) == MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT
        )
        assertEquals(
            MultiWindowLaunchPolicy.FLAG_NEW_TASK or
                MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK or
                MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT,
            flags
        )
    }

    // --- StylusHandwritingRoutingPolicy (v3.1.6 contract) ---

    @Test
    fun stylusHandwritingRoutingPolicy_shouldDelegateToOsHandwriting_alwaysReturnsFalseAcrossAllCombinations() {
        val bools = listOf(false, true)
        for (osMode in bools) {
            for (pen in bools) {
                for (move in bools) {
                    for (lasso in bools) {
                        for (eraser in bools) {
                            for (available in bools) {
                                assertFalse(
                                    "Expected false for osMode=$osMode, pen=$pen, move=$move, lasso=$lasso, eraser=$eraser, available=$available",
                                    StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                                        osHandwritingMode = osMode,
                                        isPenTool = pen,
                                        isMoveMode = move,
                                        isLassoMode = lasso,
                                        isEraserPointer = eraser,
                                        isOsHandwritingAvailable = available
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        // Also verify default-argument call returns false
        assertFalse(
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false
            )
        )
    }

    @Test
    fun stylusHandwritingRoutingPolicy_shouldEnableAutoHandwritingOnCanvas_alwaysReturnsFalseAcrossAllCombinations() {
        val bools = listOf(false, true)
        for (osMode in bools) {
            for (pen in bools) {
                for (available in bools) {
                    assertFalse(
                        "Expected false for osMode=$osMode, pen=$pen, available=$available",
                        StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                            osHandwritingMode = osMode,
                            isPenTool = pen,
                            isOsHandwritingAvailable = available
                        )
                    )
                }
            }
        }
        // Also verify default-argument call returns false
        assertFalse(
            StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                osHandwritingMode = true,
                isPenTool = true
            )
        )
    }

    @Test
    fun stylusHandwritingRoutingPolicy_shouldShowOsHandwritingSettingsHint_alwaysReturnsFalseAcrossAllCombinations() {
        val bools = listOf(false, true)
        for (osMode in bools) {
            for (available in bools) {
                assertFalse(
                    "Expected false for osMode=$osMode, available=$available",
                    StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(
                        osHandwritingMode = osMode,
                        isOsHandwritingAvailable = available
                    )
                )
            }
        }
    }

    @Test
    fun stylusHandwritingRoutingPolicy_shouldAutoConvertStrokesToText_fullTruthTable() {
        val bools = listOf(false, true)
        for (osMode in bools) {
            for (pen in bools) {
                for (move in bools) {
                    for (lasso in bools) {
                        for (eraser in bools) {
                            val expected = osMode && pen && !move && !lasso && !eraser
                            assertEquals(
                                "Mismatch for osMode=$osMode, pen=$pen, move=$move, lasso=$lasso, eraser=$eraser",
                                expected,
                                StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                                    osHandwritingMode = osMode,
                                    isPenTool = pen,
                                    isMoveMode = move,
                                    isLassoMode = lasso,
                                    isEraserPointer = eraser
                                )
                            )
                        }
                    }
                }
            }
        }
        // Verify default arguments behave identically when osHandwritingMode = true, isPenTool = true
        assertTrue(
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = true,
                isPenTool = true
            )
        )
    }

    @Test
    fun stylusHandwritingRoutingPolicy_autoConvertIdleDelayMs_is850ms() {
        assertEquals(850L, StylusHandwritingRoutingPolicy.AUTO_CONVERT_IDLE_DELAY_MS)
    }

    @Test
    fun stylusHandwritingRoutingPolicy_dockModeLabel_returnsWriteToTextOrDrawInk() {
        assertEquals("Write-to-Text", StylusHandwritingRoutingPolicy.dockModeLabel(osHandwritingMode = true))
        assertEquals("Draw Ink", StylusHandwritingRoutingPolicy.dockModeLabel(osHandwritingMode = false))
    }
}

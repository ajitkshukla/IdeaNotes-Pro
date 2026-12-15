package com.ideanotes.pro

import com.ideanotes.pro.ui.WorkspaceErgonomicsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for STORY-06 [WorkspaceErgonomicsPolicy]
 * touch-target accessibility and floating dock constants.
 */
class Story06ErgonomicsPolicyUnitTest {

    @Test
    fun ergonomicsConstants_matchAccessibilityAndDockPolicySpec() {
        assertEquals(48, WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP)
        assertEquals(24, WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP)
        assertEquals(999, WorkspaceErgonomicsPolicy.PILL_CORNER_DP)
        assertEquals(2200L, WorkspaceErgonomicsPolicy.TOAST_AUTO_DISMISS_MS)
    }

    @Test
    fun isAccessibleTouchTarget_rejectsSub48DpTargetsAndAccepts48DpAndAbove() {
        for (undersized in listOf(-1, 0, 22, 34, 47)) {
            assertFalse(
                "Expected ${undersized}dp to fail minimum touch target check",
                WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(undersized)
            )
        }

        for (compliant in listOf(48, 56, 72)) {
            assertTrue(
                "Expected ${compliant}dp to pass minimum touch target check",
                WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(compliant)
            )
        }
    }

    @Test
    fun coerceTouchTargetDp_raisesUndersizedValuesTo48AndPreservesCompliantValues() {
        for (undersized in listOf(-16, -1, 0, 22, 30, 47)) {
            val coerced = WorkspaceErgonomicsPolicy.coerceTouchTargetDp(undersized)
            assertEquals("Expected ${undersized}dp to coerce to 48dp", 48, coerced)
            assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(coerced))
        }

        for (compliant in listOf(48, 56, 64)) {
            val coerced = WorkspaceErgonomicsPolicy.coerceTouchTargetDp(compliant)
            assertEquals("Expected ${compliant}dp to remain unchanged", compliant, coerced)
            assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(coerced))
        }
    }
}

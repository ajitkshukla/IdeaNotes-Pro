package com.ideanotes.pro

import com.ideanotes.pro.ui.WorkspaceErgonomicsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Story06DesignSystemModuleTest {

    @Test
    fun workspaceErgonomicsPolicy_existsInDesignSystemAndIsPureKotlin() {
        val file = locateDesignSystemFile("src/main/java/com/ideanotes/pro/ui/WorkspaceErgonomicsPolicy.kt")
        assertTrue("WorkspaceErgonomicsPolicy.kt must exist", file.exists())

        val source = file.readText()
        assertTrue(
            "WorkspaceErgonomicsPolicy must declare package com.ideanotes.pro.ui",
            source.contains("package com.ideanotes.pro.ui")
        )
        assertTrue(
            "WorkspaceErgonomicsPolicy must be declared as a Kotlin object",
            source.contains("object WorkspaceErgonomicsPolicy")
        )
        assertFalse(
            "WorkspaceErgonomicsPolicy.kt must remain pure Kotlin with no android.* imports",
            source.lineSequence().any { it.trimStart().startsWith("import android.") }
        )
    }

    @Test
    fun coerceTouchTargetDp_guaranteesAccessibleTouchTargetAcrossBoundaryInputs() {
        val boundaryInputs = listOf(
            Int.MIN_VALUE,
            -100,
            -1,
            0,
            1,
            24,
            47,
            WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP,
            49,
            56,
            64,
            999,
            Int.MAX_VALUE
        )

        for (requested in boundaryInputs) {
            val coerced = WorkspaceErgonomicsPolicy.coerceTouchTargetDp(requested)
            assertTrue(
                "Coerced touch target ($coerced) for input $requested must be accessible",
                WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(coerced)
            )
            assertTrue(
                "Coerced touch target ($coerced) must be >= MIN_TOUCH_TARGET_DP",
                coerced >= WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP
            )
            if (requested >= WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP) {
                assertEquals("Already accessible input $requested should be preserved", requested, coerced)
            } else {
                assertEquals(
                    "Sub-minimum input $requested should clamp to MIN_TOUCH_TARGET_DP",
                    WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP,
                    coerced
                )
            }
        }
    }

    @Test
    fun isAccessibleTouchTarget_andPolicyConstants_matchErgonomicsContract() {
        assertEquals(48, WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP)
        assertEquals(24, WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP)
        assertEquals(999, WorkspaceErgonomicsPolicy.PILL_CORNER_DP)
        assertEquals(2200L, WorkspaceErgonomicsPolicy.TOAST_AUTO_DISMISS_MS)

        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(Int.MIN_VALUE))
        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(-1))
        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(0))
        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(47))

        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(48))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(49))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(64))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(Int.MAX_VALUE))
    }

    private fun locateDesignSystemFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("core/designsystem/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
    }
}

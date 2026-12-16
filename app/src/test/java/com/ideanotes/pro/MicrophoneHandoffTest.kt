package com.ideanotes.pro

import com.ideanotes.pro.MicrophoneHandoff.Target
import org.junit.Assert.*
import org.junit.Test

class MicrophoneHandoffTest {
    @Test fun bothDirectionsExcludeRapidTapsAndConsumeOnce() {
        for (target in Target.values()) {
            val gate = MicrophoneHandoff()
            gate.onStart()
            val first = requireNotNull(gate.reserve(target, 1L))
            repeat(10) {
                assertNull(gate.reserve(Target.DICTATION, 1L))
                assertNull(gate.reserve(Target.MEMO, 1L))
            }
            assertTrue(gate.consume(first, 1L))
            assertFalse(gate.consume(first, 1L))
        }
    }

    @Test fun permissionOrDelayCannotSurviveStopOrStealANewRequest() {
        val gate = MicrophoneHandoff()
        assertNull(gate.reserve(Target.MEMO, 7L))
        gate.onStart()
        val old = requireNotNull(gate.reserve(Target.MEMO, 7L))
        gate.onStop()
        assertFalse(gate.consume(old, 7L))
        gate.onStart()
        val fresh = requireNotNull(gate.reserve(Target.DICTATION, 7L))
        assertFalse(gate.consume(old, 7L))
        assertTrue(gate.consume(fresh, 7L))
    }

    @Test fun changedOrMissingNoteCancelsTheStart() {
        val gate = MicrophoneHandoff()
        gate.onStart()
        assertNull(gate.reserve(Target.DICTATION, null))
        val old = requireNotNull(gate.reserve(Target.MEMO, 1L))
        assertFalse(gate.consume(old, 2L))
        assertFalse(gate.consume(old, 1L))
        assertNotNull(gate.reserve(Target.MEMO, 2L))
    }

    @Test fun failedPermissionLaunchAllowsImmediateRetryAndRejectsStaleLaunch() {
        val gate = MicrophoneHandoff()
        gate.onStart()
        val first = requireNotNull(gate.reserve(Target.MEMO, 1L))
        assertFalse(gate.launchPermission(first) { throw SecurityException() })
        val fresh = requireNotNull(gate.reserve(Target.DICTATION, 1L))
        assertFalse(gate.launchPermission(first) { fail("stale permission launch") })
        assertTrue(gate.launchPermission(fresh) {})
        gate.onStop()
        assertFalse(gate.consume(fresh, 1L))
    }
}

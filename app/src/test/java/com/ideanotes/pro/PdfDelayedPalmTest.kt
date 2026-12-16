package com.ideanotes.pro

import com.ideanotes.pro.ui.PdfPalmGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfDelayedPalmTest {
    private val guard = PdfPalmGuard()

    @Test fun latePalmCannotOpenTextOrCommitAnAnnotationEvenAfterTimeout() {
        assertTrue(guard.suppressTouch(true, false, 100))
        assertTrue(guard.suppressTouch(false, true, 250, annotationEnabled = true, newSingleTouch = true))
        assertTrue(guard.suppressTouch(false, true, 2200))
        assertTrue(guard.suppressTouch(false, false, 2400))
        assertFalse(guard.suppressTouch(false, true, 2500, annotationEnabled = true, newSingleTouch = true))
    }

    @Test fun normalScrollAndDeliberatePinchRemainAvailableAfterPenUp() {
        guard.suppressTouch(true, false, 100)
        assertFalse(guard.suppressTouch(false, true, 110, newSingleTouch = true))
        guard.suppressTouch(false, false, 115)
        assertTrue(guard.suppressTouch(false, true, 130, annotationEnabled = true, newSingleTouch = true))
        assertFalse(guard.suppressTouch(false, true, 160, annotationEnabled = true, pinching = true))
        assertFalse(guard.suppressTouch(false, true, 200, annotationEnabled = true))
    }

    @Test fun overlappingPalmStillMustLiftEvenIfAnotherFingerJoins() {
        assertTrue(guard.suppressTouch(true, true, 30))
        assertTrue(guard.suppressTouch(false, true, 4000, pinching = true))
        assertTrue(guard.suppressTouch(false, false, 4010))
        assertFalse(guard.suppressTouch(false, true, 4100, annotationEnabled = true, newSingleTouch = true))
    }
}

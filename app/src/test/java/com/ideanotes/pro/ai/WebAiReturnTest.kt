package com.ideanotes.pro.ai

import org.junit.Assert.*
import org.junit.Test

class WebAiReturnTest {
    private val request = WebAiReturn()

    @Test fun unchangedClipboardConsumesTheOnlyReturn() {
        request.start(100)
        val trip = checkNotNull(request.resume(200))
        assertFalse(request.awaiting)
        assertTrue(request.consume(trip))
        assertFalse(trip.accepts(99, false))
        assertFalse(trip.accepts(100, false))
        assertFalse(trip.accepts(201, false))
        assertNull(request.resume(300))
        assertFalse(request.consume(trip))
    }

    @Test fun onlyFreshNonSensitiveCopiesQualify() {
        request.start(100)
        val trip = checkNotNull(request.resume(200))
        assertFalse(trip.accepts(0, false))
        assertFalse(trip.accepts(150, true))
        assertTrue(trip.accepts(150, false))
    }

    @Test fun newTripOrDisposalInvalidatesDeferredRead() {
        request.start(100)
        val stale = checkNotNull(request.resume(200))
        request.start(300)
        assertFalse(request.consume(stale))
        val next = checkNotNull(request.resume(400))
        request.cancel()
        assertFalse(request.consume(next))
        request.start(500)
        request.cancel()
        assertNull(request.resume(600))
    }
}

package com.example.calorietracker.domain

import org.junit.Assert.*
import org.junit.Test

class RequestGenerationTest {
    @Test fun clearingRejectsOldReplyEvenIfTransportCompletesLater() {
        val session = RequestGeneration()
        val old = session.current()
        assertTrue(session.accepts(old))
        session.invalidate()
        assertFalse(session.accepts(old))
        assertTrue(session.accepts(session.current()))
    }
}

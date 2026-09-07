package com.example.calorietracker.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class WeeklyAnalysisPolicyTest {
    @Test
    fun automaticGenerationStopsAtPreviousCompleteWeek() {
        val today = LocalDate.of(2026, 8, 19) // Wednesday

        assertEquals(
            LocalDate.of(2026, 8, 10),
            WeeklyAnalysisPolicy.eligibleEndMonday(today, today, includeCurrentWeek = false)
        )
    }

    @Test
    fun manualGenerationMayIncludeCurrentWeek() {
        val today = LocalDate.of(2026, 8, 19)

        assertEquals(
            LocalDate.of(2026, 8, 17),
            WeeklyAnalysisPolicy.eligibleEndMonday(today, today, includeCurrentWeek = true)
        )
    }

    @Test
    fun futureManualEndIsClampedToCurrentWeek() {
        val today = LocalDate.of(2026, 8, 19)

        assertEquals(
            LocalDate.of(2026, 8, 17),
            WeeklyAnalysisPolicy.eligibleEndMonday(
                LocalDate.of(2026, 12, 1),
                today,
                includeCurrentWeek = true
            )
        )
    }
}

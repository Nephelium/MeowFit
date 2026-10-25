package com.example.calorietracker.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyAnalysisPolicyTest {
    @Test fun sameDayFoodAndExerciseCannotMeetTwoDayThreshold() {
        assertFalse(WeeklyAnalysisPolicy.hasEnoughRecordedDays(listOf("2026-10-19"), listOf("2026-10-19")))
    }

    @Test fun distinctDaysAcrossCategoriesMeetThresholdWithoutDoubleCounting() {
        assertTrue(WeeklyAnalysisPolicy.hasEnoughRecordedDays(listOf("2026-10-19", "2026-10-19"), listOf("2026-10-20")))
        assertFalse(WeeklyAnalysisPolicy.hasEnoughRecordedDays(emptyList(), emptyList()))
    }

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

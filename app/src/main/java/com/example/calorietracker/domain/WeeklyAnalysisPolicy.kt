package com.example.calorietracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object WeeklyAnalysisPolicy {
    fun hasEnoughRecordedDays(dietDates: Iterable<String>, exerciseDates: Iterable<String>): Boolean =
        (dietDates.toSet() + exerciseDates.toSet()).size >= 2

    fun weekMonday(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun latestClosedWeekMonday(today: LocalDate): LocalDate =
        weekMonday(today).minusWeeks(1)

    fun eligibleEndMonday(
        requestedEnd: LocalDate,
        today: LocalDate,
        includeCurrentWeek: Boolean
    ): LocalDate {
        val currentMonday = weekMonday(today)
        val latestEligible = if (includeCurrentWeek) currentMonday else currentMonday.minusWeeks(1)
        return minOf(weekMonday(requestedEnd), latestEligible)
    }
}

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

    /** 进入分析页时自动补生成的范围：只含上一个完整周，与同意弹窗的说明一致。 */
    fun automaticRange(today: LocalDate): Pair<LocalDate, LocalDate> {
        val monday = latestClosedWeekMonday(today)
        return monday to monday.plusDays(6)
    }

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

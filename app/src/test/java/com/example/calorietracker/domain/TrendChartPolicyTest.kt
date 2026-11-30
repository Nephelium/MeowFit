package com.example.calorietracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.*
import org.junit.Test

class TrendChartPolicyTest {
    private val today = LocalDate.of(2026, 10, 25)

    @Test fun recentPeriodsEndTodayAndUseCalendarMonths() {
        val end = LocalDate.of(2024, 5, 31)
        val expected = listOf(LocalDate.of(2024, 4, 30), LocalDate.of(2024, 2, 29), LocalDate.of(2023, 5, 31))
        TrendPeriod.entries.zip(expected).forEach { (period, start) ->
            assertEquals(TrendDateRange(start, end), TrendChartPolicy.recentRange(period, end))
        }
        val leap = LocalDate.of(2024, 2, 29)
        assertEquals(LocalDate.of(2023, 2, 28), TrendChartPolicy.recentRange(TrendPeriod.YEAR, leap).start)
    }

    @Test fun calendarQuartersFollowSelectedMonth() {
        for (month in 0..11) {
            val start = LocalDate.of(2024, month / 3 * 3 + 1, 1)
            assertEquals(TrendDateRange(start, start.plusMonths(3).minusDays(1)),
                TrendChartPolicy.calendarRange(2024, month, TrendPeriod.QUARTER))
        }
    }

    @Test fun monthAndYearKeepFullWindowsIncludingLeapDay() {
        val month = TrendChartPolicy.calendarRange(2024, 1, TrendPeriod.MONTH)
        assertEquals(LocalDate.of(2024, 2, 1), month.start)
        assertEquals(LocalDate.of(2024, 2, 29), month.end)
        val year = TrendChartPolicy.calendarRange(2024, 1, TrendPeriod.YEAR)
        assertEquals(365L, ChronoUnit.DAYS.between(year.start, year.end))
    }

    @Test fun futurePeriodCannotBorrowTodaysRecord() {
        val range = TrendChartPolicy.calendarRange(2026, 11, TrendPeriod.MONTH)
        assertTrue(range.dataEnd(today).isBefore(range.start))
        assertTrue(range.fraction(today) < 0f)
    }

    @Test fun singleMeasurementUsesItsDateInsteadOfCanvasCenter() {
        val range = TrendChartPolicy.recentRange(TrendPeriod.QUARTER, today)
        assertEquals(0f, range.fraction(range.start), 0f)
        assertEquals(1f, range.fraction(range.end), 0f)
        assertEquals(7f / 92f, range.fraction(LocalDate.of(2026, 8, 1)), 0.00001f)
    }

    @Test fun labelDatesKeepEndpointsAndMeasuredSpacingAtAllDensities() {
        for (period in TrendPeriod.entries) {
            val range = TrendChartPolicy.recentRange(period, today)
            for (density in listOf(1f, 2f, 3.5f)) {
                val width = 250f * density
                val gap = 58f * density
                val labels = TrendChartPolicy.labelDates(range, width, gap)
                assertEquals(range.start, labels.first())
                assertEquals(range.end, labels.last())
                labels.zipWithNext().forEach { (a, b) ->
                    assertTrue((range.fraction(b) - range.fraction(a)) * width >= gap - 0.001f)
                }
            }
        }
    }

    @Test fun narrowPlotShowsOneLabelWithoutOverlappingEndpoints() {
        val range = TrendChartPolicy.recentRange(TrendPeriod.QUARTER, today)
        assertEquals(listOf(range.start), TrendChartPolicy.labelDates(range, 40f, 60f))
        assertTrue(TrendChartPolicy.labelDates(range, 0f, 60f).isEmpty())
    }
}

package com.example.calorietracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.*
import org.junit.Test

class TrendChartPolicyTest {
    private val today = LocalDate.of(2026, 10, 25)

    @Test fun currentQuarterShowsRecentThreeMonthsEndingToday() {
        val range = TrendChartPolicy.dateRange(2026, 9, TrendPeriod.QUARTER, today)
        assertEquals(LocalDate.of(2026, 7, 25), range.start)
        assertEquals(today, range.end)
        assertEquals(today, range.dataEnd(today))
    }

    @Test fun historicalMonthsEndAtMonthEndAndRollBackThreeMonths() {
        for (month in 0..11) {
            val range = TrendChartPolicy.dateRange(2024, month, TrendPeriod.QUARTER, today)
            assertEquals(LocalDate.of(2024, month + 1, 1).plusMonths(1).minusDays(1), range.end)
            assertEquals(range.end.minusMonths(3), range.start)
        }
    }

    @Test fun rollingWindowHandlesLeapDayAndYearBoundary() {
        val leapDay = LocalDate.of(2024, 5, 31)
        assertEquals(LocalDate.of(2024, 2, 29), TrendChartPolicy.dateRange(2024, 4, TrendPeriod.QUARTER, leapDay).start)
        assertEquals(LocalDate.of(2025, 10, 1), TrendChartPolicy.dateRange(2026, 0, TrendPeriod.QUARTER, LocalDate.of(2026, 1, 1)).start)
    }

    @Test fun monthAndYearKeepFullWindowsIncludingLeapDay() {
        val month = TrendChartPolicy.dateRange(2024, 1, TrendPeriod.MONTH, today)
        assertEquals(LocalDate.of(2024, 2, 1), month.start)
        assertEquals(LocalDate.of(2024, 2, 29), month.end)
        val year = TrendChartPolicy.dateRange(2024, 1, TrendPeriod.YEAR, today)
        assertEquals(365L, ChronoUnit.DAYS.between(year.start, year.end))
    }

    @Test fun futurePeriodCannotBorrowTodaysRecord() {
        val range = TrendChartPolicy.dateRange(2026, 11, TrendPeriod.MONTH, today)
        assertTrue(range.dataEnd(today).isBefore(range.start))
        assertTrue(range.fraction(today) < 0f)
    }

    @Test fun singleMeasurementUsesItsDateInsteadOfCanvasCenter() {
        val range = TrendChartPolicy.dateRange(2026, 9, TrendPeriod.QUARTER, today)
        assertEquals(0f, range.fraction(range.start), 0f)
        assertEquals(1f, range.fraction(range.end), 0f)
        assertEquals(7f / 92f, range.fraction(LocalDate.of(2026, 8, 1)), 0.00001f)
    }

    @Test fun labelDatesKeepEndpointsAndMeasuredSpacingAtAllDensities() {
        for (period in TrendPeriod.entries) {
            val range = TrendChartPolicy.dateRange(2026, 9, period, today)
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
        val range = TrendChartPolicy.dateRange(2026, 9, TrendPeriod.QUARTER, today)
        assertEquals(listOf(range.start), TrendChartPolicy.labelDates(range, 40f, 60f))
        assertTrue(TrendChartPolicy.labelDates(range, 0f, 60f).isEmpty())
    }
}

package com.example.calorietracker.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ChartSmoothingPolicyTest {
    private val day = LocalDate.of(2026, 10, 15)

    @Test fun evenWindowsContainExactlyTheNamedNumberOfCalendarDays() {
        for (window in listOf(14, 30)) {
            val points = (-40L..40L).map { TrendSample(day.plusDays(it), if (it == window / 2L) 100f else 0f) }
            assertEquals(0f, ChartSmoothingPolicy.smooth(points, window).first { it.date == day }.value, 0f)
            val ramp = (-40L..40L).map { TrendSample(day.plusDays(it), it.toFloat()) }
            assertEquals(-0.5f, ChartSmoothingPolicy.smooth(ramp, window).first { it.date == day }.value, 0f)
        }
    }

    @Test fun oddWindowAndEndpointsUseOnlyAvailableSamples() {
        val points = (0L..4L).map { TrendSample(day.plusDays(it), it.toFloat()) }
        val smoothed = ChartSmoothingPolicy.smooth(points, 3)
        assertEquals(0.5f, smoothed.first().value, 0f)
        assertEquals(2f, smoothed[2].value, 0f)
        assertEquals(3.5f, smoothed.last().value, 0f)
    }

    @Test fun missingDaysDoNotPullDistantMeasurementsIntoTheWindow() {
        val points = listOf(TrendSample(day, 60f), TrendSample(day.plusDays(20), 80f))
        assertEquals(points, ChartSmoothingPolicy.smooth(points, 14))
    }

    @Test fun disabledSmoothingAndSinglePointAreUnchanged() {
        val points = listOf(TrendSample(day, 60f))
        assertEquals(points, ChartSmoothingPolicy.smooth(points, 30))
        assertEquals(points, ChartSmoothingPolicy.smooth(points, 1))
    }

    @Test fun interpolationMarkersSurviveAveraging() {
        val points = listOf(TrendSample(day, 60f), TrendSample(day.plusDays(1), 70f, true), TrendSample(day.plusDays(2), 80f))
        assertTrue(ChartSmoothingPolicy.smooth(points, 3)[1].isInterpolated)
    }
}

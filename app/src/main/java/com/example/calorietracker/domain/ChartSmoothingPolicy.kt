package com.example.calorietracker.domain

import java.time.LocalDate

data class TrendSample(val date: LocalDate, val value: Float, val isInterpolated: Boolean = false)

object ChartSmoothingPolicy {
    fun smooth(points: List<TrendSample>, windowDays: Int): List<TrendSample> {
        if (windowDays <= 1 || points.size < 2) return points
        val daysBefore = windowDays / 2L
        val daysAfter = (windowDays - 1) / 2L
        return points.map { point ->
            val start = point.date.minusDays(daysBefore)
            val end = point.date.plusDays(daysAfter)
            val neighbors = points.filter { it.date >= start && it.date <= end }
            point.copy(value = neighbors.map { it.value.toDouble() }.average().toFloat())
        }
    }
}

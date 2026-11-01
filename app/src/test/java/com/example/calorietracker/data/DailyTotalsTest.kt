package com.example.calorietracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyTotalsTest {
    private fun item(type: String, calories: Double, carbs: Double = 0.0, protein: Double = 0.0, fat: Double = 0.0) =
        CalorieItemEntity(id = "$type-$calories", date = "2026-11-01", type = type, name = type,
            calories = calories, carbs = carbs, protein = protein, fat = fat, time = "12:00", createdAt = "test")

    @Test fun macrosCountOnlyFoodAndNetUsesUnroundedValues() {
        val totals = DailyTotals.from(listOf(
            item("food", 100.5, carbs = 10.4, protein = 5.5, fat = 2.2),
            item("exercise", 0.4, carbs = 99.0)
        ))
        assertEquals(DailyTotals(101, 0, 100, 10, 6, 2), totals)
    }

    @Test fun emptyDayIsAllZero() {
        assertEquals(DailyTotals(0, 0, 0, 0, 0, 0), DailyTotals.from(emptyList()))
    }
}

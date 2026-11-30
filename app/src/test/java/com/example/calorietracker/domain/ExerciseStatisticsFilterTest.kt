package com.example.calorietracker.domain

import com.example.calorietracker.data.CalorieItemEntity
import com.example.calorietracker.ui.screens.StatsTab
import com.example.calorietracker.ui.screens.filterItems
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class ExerciseStatisticsFilterTest {
    @Test fun chartRoundsTheBucketOnce() {
        val day = "2026-11-30"
        val item = CalorieItemEntity("1", day, "exercise", "步行", 0.6, time = "08:00", createdAt = "test")
        val cal = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 30) }
        val bars = com.example.calorietracker.ui.screens.generateChartData(listOf(item, item.copy(id = "2")),
            StatsTab.MONTH, cal, com.example.calorietracker.ui.screens.ChartMetric.CALORIES)
        assertEquals(1, bars.last().second)
    }

    @Test fun exclusionsApplyInEveryPeriodAndCanBeReversed() {
        val walking = CalorieItemEntity("1", "2026-11-30", "exercise", "步行", 100.0,
            time = "08:00", createdAt = "test")
        val running = walking.copy(id = "2", name = "跑步")
        val food = walking.copy(id = "3", type = "food")
        val items = listOf(walking, running, food)
        val calendar = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 30) }
        for (tab in StatsTab.entries) {
            assertEquals(listOf(running), filterItems(items, tab, calendar, excludedExercises = setOf("步行")))
            assertEquals(listOf(walking, running), filterItems(items, tab, calendar))
        }
    }
}

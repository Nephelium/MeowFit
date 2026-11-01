package com.example.calorietracker.data

import kotlin.math.roundToInt

/** 每日汇总的唯一计算口径；Repository 写入与备份恢复共用。净热量由未取整的摄入和消耗相减后再取整。 */
data class DailyTotals(
    val totalIntake: Int,
    val totalBurned: Int,
    val netCalories: Int,
    val totalCarbs: Int,
    val totalProtein: Int,
    val totalFat: Int
) {
    companion object {
        fun from(items: List<CalorieItemEntity>): DailyTotals {
            val food = items.filter { it.type == "food" }
            val intake = food.sumOf { it.calories }
            val burned = items.filter { it.type == "exercise" }.sumOf { it.calories }
            return DailyTotals(
                totalIntake = intake.roundToInt(),
                totalBurned = burned.roundToInt(),
                netCalories = (intake - burned).roundToInt(),
                totalCarbs = food.sumOf { it.carbs }.roundToInt(),
                totalProtein = food.sumOf { it.protein }.roundToInt(),
                totalFat = food.sumOf { it.fat }.roundToInt()
            )
        }
    }
}

suspend fun RecordDao.updateTotals(date: String, totals: DailyTotals) = updateCalculatedTotals(
    date = date,
    totalIntake = totals.totalIntake,
    totalBurned = totals.totalBurned,
    netCalories = totals.netCalories,
    totalCarbs = totals.totalCarbs,
    totalProtein = totals.totalProtein,
    totalFat = totals.totalFat
)

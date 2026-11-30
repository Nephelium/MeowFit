package com.example.calorietracker.domain

object SleepDurationPolicy {
    const val ERROR_MESSAGE = "请填写一天内的睡眠时长，分钟为 0–59"
    val validMinutes = 0..24 * 60

    fun parse(hours: String, minutes: String): Int? {
        if (hours.isBlank() && minutes.isBlank()) return null
        val h = hours.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        val m = minutes.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        if (h !in 0..24 || m !in 0..59) return null
        return (h * 60 + m).takeIf { it in validMinutes }
    }
}

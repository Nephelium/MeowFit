package com.example.calorietracker.domain

object BodyWeightPolicy {
    const val ERROR_MESSAGE = "请输入 20 到 400 kg 之间的体重"

    fun isValid(value: Float): Boolean = value.isFinite() && value in 20f..400f

    fun parse(input: String): Float? = input.trim().toFloatOrNull()?.takeIf(::isValid)
}

package com.example.calorietracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

enum class TrendPeriod { MONTH, QUARTER, YEAR }

data class TrendDateRange(val start: LocalDate, val end: LocalDate) {
    // 绘图区保留整个周期，读取数据时才截止到今天。
    fun dataEnd(today: LocalDate): LocalDate = minOf(end, today)

    fun fraction(date: LocalDate): Float =
        ChronoUnit.DAYS.between(start, date).toFloat() /
            ChronoUnit.DAYS.between(start, end).coerceAtLeast(1)
}

object TrendChartPolicy {
    fun recentRange(period: TrendPeriod, today: LocalDate): TrendDateRange {
        val months = when (period) {
            TrendPeriod.MONTH -> 1L
            TrendPeriod.QUARTER -> 3L
            TrendPeriod.YEAR -> 12L
        }
        return TrendDateRange(today.minusMonths(months), today)
    }

    /** month 使用 Calendar 的 0..11 编号。 */
    fun calendarRange(year: Int, month: Int, period: TrendPeriod): TrendDateRange {
        val monthStart = LocalDate.of(year, month + 1, 1)
        val monthEnd = monthStart.plusMonths(1).minusDays(1)
        return when (period) {
            TrendPeriod.MONTH -> TrendDateRange(monthStart, monthEnd)
            TrendPeriod.QUARTER -> {
                val start = monthStart.withMonth(month / 3 * 3 + 1)
                TrendDateRange(start, start.plusMonths(3).minusDays(1))
            }
            TrendPeriod.YEAR -> TrendDateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        }
    }

    fun labelDates(range: TrendDateRange, widthPx: Float, minGapPx: Float): List<LocalDate> {
        if (!widthPx.isFinite() || widthPx <= 0f) return emptyList()
        val days = ChronoUnit.DAYS.between(range.start, range.end)
        if (days <= 0 || widthPx < minGapPx) return listOf(range.start)
        val step = ceil(minGapPx.coerceAtLeast(1f) / widthPx * days).toLong().coerceAtLeast(1)
        val dates = mutableListOf(range.start)
        var offset = step
        // 为最后一天的标签留出同样的间距。
        while (offset <= days - step) {
            dates += range.start.plusDays(offset)
            offset += step
        }
        dates += range.end
        return dates
    }
}

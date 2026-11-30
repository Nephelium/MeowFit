package com.example.calorietracker.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.DailyRecordEntity
import com.example.calorietracker.domain.TrendChartPolicy
import com.example.calorietracker.domain.TrendPeriod
import com.example.calorietracker.ui.screens.HeatmapMetric
import com.example.calorietracker.ui.screens.MetricTrendChart
import java.io.File
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class TrendChartVisualTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.now()

    private fun showChart(anchor: LocalDate, records: List<DailyRecordEntity>, dark: Boolean = false) {
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        MetricTrendChart(anchor.year, anchor.monthValue - 1, records, emptyList(), null,
                            HeatmapMetric.Weight, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val target = File(context.getExternalFilesDir(null), "review/$name.png")
        target.parentFile!!.mkdirs()
        target.outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun verifyFullQuarter(dark: Boolean) {
        val start = TrendChartPolicy.recentRange(TrendPeriod.QUARTER, today).start
        val records = (0L..92L step 2).mapNotNull { offset ->
            val date = start.plusDays(offset)
            if (date > today) null else DailyRecordEntity(date = date.toString(), weight = 69f - offset * 0.02f)
        }
        showChart(today, records, dark)
        compose.onNodeWithText("季").performClick()
        val range = TrendChartPolicy.recentRange(TrendPeriod.QUARTER, today)
        compose.onNodeWithText("${range.start} 至 ${range.end}").assertIsDisplayed()
        capture(if (dark) "trend-quarter-dark" else "trend-quarter-light")
        compose.onNodeWithText("自然周期").performClick()
        val natural = TrendChartPolicy.calendarRange(today.year, today.monthValue - 1, TrendPeriod.QUARTER)
        compose.onNodeWithText("${natural.start} 至 ${natural.end}").assertIsDisplayed()
    }

    @Test fun fullQuarterLight() = verifyFullQuarter(false)
    @Test fun fullQuarterDark() = verifyFullQuarter(true)

    @Test fun singleReadingRetainsAxes() {
        showChart(today, listOf(DailyRecordEntity(date = today.withDayOfMonth(1).toString(), weight = 68f)))
        capture("trend-single-reading")
    }

    @Test fun futureMonthDoesNotShowTodaysReading() {
        showChart(today.plusMonths(2), listOf(DailyRecordEntity(date = today.toString(), weight = 68f)))
        compose.onNodeWithText("暂无数据").assertIsDisplayed()
    }

    @Test fun changingPeriodKeepsMonthQuarterAndYearBoundaries() {
        showChart(today, listOf(DailyRecordEntity(date = today.toString(), weight = 68f)))
        listOf("年" to TrendPeriod.YEAR, "季" to TrendPeriod.QUARTER, "月" to TrendPeriod.MONTH).forEach { (label, period) ->
            compose.onNodeWithText(label).performClick()
            val range = TrendChartPolicy.recentRange(period, today)
            compose.onNodeWithText("${range.start} 至 ${range.end}").assertIsDisplayed()
        }
    }
}

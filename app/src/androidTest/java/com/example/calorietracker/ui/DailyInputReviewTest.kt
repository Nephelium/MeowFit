package com.example.calorietracker.ui

import android.view.View
import android.widget.TimePicker
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.RootMatchers.withDecorView
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.calorietracker.data.DailyRecordEntity
import com.example.calorietracker.ui.screens.*
import com.example.calorietracker.ui.theme.CalorieTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.util.Calendar

class DailyInputReviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun addingTimedMedicineKeepsExistingUnscheduledMedicineUntimed() {
        var savedNames = ""
        var savedTimes = ""
        compose.setContent {
            CalorieTrackerTheme {
                MedicationDialog("甲", "", {}, { names, times -> savedNames = names; savedTimes = times },
                    MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
            }
        }
        compose.onNodeWithText("药品名称").performTextInput("乙")
        compose.onNodeWithText("时间").performScrollTo().performClick()
        val pickerWindow = withDecorView(hasDescendant(isAssignableFrom(TimePicker::class.java)))
        onView(isAssignableFrom(TimePicker::class.java)).inRoot(pickerWindow).perform(object : ViewAction {
            override fun getConstraints() = isAssignableFrom(TimePicker::class.java)
            override fun getDescription() = "Select 08:05"
            override fun perform(ui: UiController, view: View) {
                (view as TimePicker).apply { hour = 8; minute = 5 }
                ui.loopMainThreadUntilIdle()
            }
        })
        onView(withId(android.R.id.button1)).inRoot(pickerWindow).perform(object : ViewAction {
            override fun getConstraints() = withId(android.R.id.button1)
            override fun getDescription() = "Confirm the selected time"
            override fun perform(ui: UiController, view: View) {
                view.performClick()
                ui.loopMainThreadUntilIdle()
            }
        })
        compose.onNodeWithText("08:05").assertExists()
        compose.onNodeWithText("添加").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle {
            assertEquals("甲,乙", savedNames)
            assertEquals(",08:05", savedTimes)
        }
    }

    @Test fun invalidSleepKeepsDraftAndValidCorrectionSaves() {
        var saved: Int? = null
        compose.setContent {
            CalorieTrackerTheme {
                SleepDialog(465, {}, { saved = it }, MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
            }
        }
        compose.onNodeWithText("小时").performTextReplacement("abc")
        compose.onNodeWithText("保存").assertIsNotEnabled()
        assertNull(saved)
        compose.onNodeWithText("小时").performTextReplacement("8")
        compose.onNodeWithText("保存").performClick()
        assertEquals(525, saved)
    }

    @Test fun calendarSleepEditorStartsWithSelectedDaysValue() {
        val date = "2026-10-10"
        val day = DailyRecordEntity(date, sleepDuration = 465)
        var saved: Int? = null
        compose.setContent {
            CalorieTrackerTheme {
                DayDetailDialog(date, day, listOf(day), emptyList(), null, HeatmapMetric.Sleep,
                    MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.onSurface, {}, {}, {}, {}, { saved = it })
            }
        }
        compose.onNodeWithText("修改").performClick()
        compose.onNodeWithText("小时").assertTextContains("7")
        compose.onNodeWithText("分钟").performTextReplacement("60")
        compose.onNodeWithText("保存").assertIsNotEnabled()
        captureReviewScreenshot(compose, "calendar-sleep-validation", dialog = true)
        compose.onNodeWithText("分钟").performTextReplacement("30")
        compose.onNodeWithText("保存").performClick()
        assertEquals(450, saved)
    }

    @Test fun statisticsPeriodArrowsExposeDirectionAndNavigate() {
        var direction = 0
        val calendar = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 30) }
        compose.setContent {
            CalorieTrackerTheme {
                Surface {
                    DateNavigator(StatsTab.MONTH, calendar, MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.onSurface) { direction = it }
                }
            }
        }
        captureReviewScreenshot(compose, "statistics-period")
        compose.onNodeWithContentDescription("上个月").performClick()
        assertEquals(-1, direction)
        compose.onNodeWithContentDescription("下个月").performClick()
        assertEquals(1, direction)
    }
}

package com.example.calorietracker.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.calorietracker.data.DailyRecordEntity
import com.example.calorietracker.data.testProfile
import com.example.calorietracker.ui.screens.HeatmapMetric
import com.example.calorietracker.ui.screens.generateCalendarBitmap
import com.example.calorietracker.util.LauncherIcon
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Calendar

class LintMaintenanceRegressionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val phase = InstrumentationRegistry.getArguments().getString("lintMaintenancePhase")
    private val directory = File(context.getExternalFilesDir(null), "lint-maintenance").apply { mkdirs() }

    private fun compare(name: String, bitmap: Bitmap) {
        try {
            val bytes = ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val signature = "${bitmap.width}x${bitmap.height}:$digest"
            val file = File(directory, "$name.sha256")
            assertTrue(bytes.isNotEmpty())
            if (phase == "baseline") {
                file.writeText(signature)
                File(directory, "$name-before.png").writeBytes(bytes)
            } else if (phase == "verify") {
                assertTrue("Missing fixed baseline: $name", file.isFile)
                assertEquals(name, file.readText(), signature)
                File(directory, "$name-after.png").writeBytes(bytes)
            }
        } finally { bitmap.recycle() }
    }

    @Test fun calendarMonthAndYearExportsKeepExactPixels() {
        val records = listOf(
            DailyRecordEntity("2026-10-08", weight = 69f, totalIntake = 1800, totalBurned = 150),
            DailyRecordEntity("2026-10-24", weight = 67.85f, totalIntake = 1600, totalBurned = 200)
        )
        for (metric in listOf(HeatmapMetric.Weight, HeatmapMetric.Net)) {
            for (month in listOf(9, null)) {
                compare("calendar-${metric.name}-${month ?: "year"}",
                    generateCalendarBitmap(context, 2026, month, records, emptyList(), metric, testProfile(), Calendar.MONDAY))
            }
        }
    }

    @Test fun allFiveLauncherIconsKeepExactPixels() {
        LauncherIcon.entries.forEach { icon ->
            compare("launcher-${icon.id}", requireNotNull(context.getDrawable(icon.launcherRes)).toBitmap(192, 192))
        }
    }
}

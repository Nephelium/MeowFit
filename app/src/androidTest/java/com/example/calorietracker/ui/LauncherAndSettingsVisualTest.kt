package com.example.calorietracker.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isDialog
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.testProfile
import com.example.calorietracker.ui.screens.AppIconDialog
import com.example.calorietracker.ui.screens.SettingsScreen
import com.example.calorietracker.util.LauncherIcon
import com.example.calorietracker.util.LauncherIconManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class LauncherAndSettingsVisualTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun capture(name: String) {
        compose.waitForIdle()
        val target = File(context.getExternalFilesDir(null), "review/$name.png")
        target.parentFile!!.mkdirs()
        val node = if (name == "icon-picker") compose.onNode(isDialog()) else compose.onRoot()
        target.outputStream().use { node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun everyIconSwitchKeepsExactlyOneLaunchableEntry() {
        val original = LauncherIconManager.currentIcon(context)
        try {
            LauncherIcon.entries.forEach { icon ->
                assertTrue(LauncherIconManager.selectIcon(context, icon).isSuccess)
                assertEquals(icon, LauncherIconManager.currentIcon(context))
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
                val enabled = context.packageManager.queryIntentActivities(intent, 0)
                assertEquals(1, enabled.size)
                assertNotNull(LauncherIconManager.loadSelectedIconBitmap(context, 192))
            }
        } finally { LauncherIconManager.selectIcon(context, original).getOrThrow() }
    }

    @Test fun iconPickerScreenshot() {
        compose.setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                AppIconDialog(LauncherIcon.default, {}, {}, MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
            }
        }
        capture("icon-picker")
    }

    @Test fun settingsScreenshot() {
        compose.setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                SettingsScreen(testProfile(), emptyList(), onEditProfile = {}, onBackupSettings = {},
                    onAiSettings = {}, onSystemPromptSettings = {}, onUpdateSleepGoal = {}, onUpdateExcludedExercises = {},
                    onUpdateShowMacros = {}, onUpdateTodayThemeIndex = {}, onUpdateWeekStartDay = {})
            }
        }
        capture("settings")
    }
}

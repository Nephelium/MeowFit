package com.example.calorietracker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.calorietracker.data.testProfile
import com.example.calorietracker.ui.screens.ProfileSetupScreen
import com.example.calorietracker.ui.screens.WeightDialog
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

internal fun captureReviewScreenshot(compose: ComposeContentTestRule, name: String, dialog: Boolean = false) {
    compose.waitForIdle()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val target = File(context.getExternalFilesDir(null), "review/v2.1.1-$name-${if (dark) "dark" else "light"}.png")
    target.parentFile!!.mkdirs()
    target.outputStream().use {
        (if (dialog) compose.onNode(isDialog()) else compose.onRoot()).captureToImage()
            .asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    if (name == "weekly-chat-save-error") {
        File(target.parentFile, target.nameWithoutExtension + "-screen.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

class ProfileAndWeightUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun failedProfileSaveRetainsFormAndSuccessfulRetryExitsOnlyAfterCommit() {
        val commit = CompletableDeferred<Result<Unit>>()
        var attempts = 0
        var exits = 0
        var savedName = ""
        compose.setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                ProfileSetupScreen(testProfile(), onSave = {
                    attempts++
                    savedName = it.name
                    if (attempts == 1) Result.failure(IllegalStateException("disk full")) else commit.await()
                }, onSaveSuccess = { exits++ })
            }
        }
        compose.onNodeWithText("昵称").performTextReplacement("待重试资料")
        compose.onNodeWithText("保存").performScrollTo().performClick()
        compose.onNodeWithText("保存失败：disk full").performScrollTo().assertIsDisplayed()
        captureReviewScreenshot(compose, "profile-save-error")
        assertEquals(0, exits)
        compose.onNodeWithText("昵称").performScrollTo().assertTextContains("待重试资料")
        compose.onNodeWithText("保存").performScrollTo().performClick()
        compose.onNodeWithText("保存中…").assertIsNotEnabled()
        assertEquals(0, exits)
        assertEquals(2, attempts)
        compose.runOnIdle { commit.complete(Result.success(Unit)) }
        compose.waitUntil { exits == 1 }
        assertEquals("待重试资料", savedName)
        assertEquals(2, attempts)
    }

    @Test fun nonFiniteWeightCannotBeSubmittedAndValidCorrectionCan() {
        var submitted: Float? = null
        compose.setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                WeightDialog(68f, {}, { submitted = it }, MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
            }
        }
        compose.onNodeWithText("体重 (kg)").performTextReplacement("1e39")
        compose.onNodeWithText("保存").assertIsNotEnabled()
        compose.onNodeWithText("请输入 20 到 400 kg 之间的体重").assertIsDisplayed()
        captureReviewScreenshot(compose, "weight-validation", dialog = true)
        assertNull(submitted)
        compose.onNodeWithText("体重 (kg)").performTextReplacement("67.85")
        compose.onNodeWithText("保存").performClick()
        assertEquals(67.85f, submitted!!, 0f)
    }
}

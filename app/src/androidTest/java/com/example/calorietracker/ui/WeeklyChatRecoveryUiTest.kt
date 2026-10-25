package com.example.calorietracker.ui

import android.app.Application
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.*
import com.example.calorietracker.data.ai.AiService
import com.example.calorietracker.domain.WeeklyChatFailure
import com.example.calorietracker.ui.screens.AnalysisDetailScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WeeklyChatRecoveryUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun failedMessageSaveRetainsDraftAndErrorAcrossPageReentry() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val store = ViewModelStore()
        val service = AiService(app)
        val original = service.getConfig()
        // 即使测试意外进入请求分支，也只会访问不可用的本机端口。
        service.saveConfig(original.copy(apiKey = "local-test-no-network", baseUrl = "http://127.0.0.1:1", modelName = "test"))
        lateinit var vm: AiViewModel
        var shown by mutableStateOf(true)
        val week = "2026-10-19"
        compose.runOnUiThread { vm = AiViewModel(app, service, CalorieRepository(db, app)); store.put("weekly-test", vm) }
        try {
            compose.setContent {
                MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                    if (shown) AnalysisDetailScreen(week, emptyList(), emptyList(), testProfile(), vm, 0, {})
                    else Text("测试页面切换")
                }
            }
            compose.waitForIdle()
            compose.waitUntil { vm.weeklyChat(week).state.value.let { it.loaded && !it.busy } }
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_test_chat BEFORE INSERT ON ai_chat_messages " +
                    "BEGIN SELECT RAISE(ABORT, 'test write rejected'); END"
            )
            compose.onNodeWithText("输入消息...").performTextInput("回归草稿")
            compose.onNodeWithContentDescription("发送").performClick()
            compose.waitUntil { !vm.weeklyChat(week).state.value.busy }
            assertEquals(WeeklyChatFailure.USER_SAVE, vm.weeklyChat(week).state.value.failure)
            captureReviewScreenshot(compose, "weekly-chat-save-error")
            compose.onNodeWithText("消息保存失败", substring = true, useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("回归草稿").assertExists()
            compose.onNodeWithText("重试发送").assertIsDisplayed()
            assertEquals(0, vm.weeklyChat(week).state.value.messages.size)
            compose.runOnIdle { shown = false }
            compose.onNodeWithText("测试页面切换").assertExists()
            compose.runOnIdle { shown = true }
            compose.onNodeWithText("回归草稿").assertExists()
            compose.onNodeWithText("消息保存失败", substring = true, useUnmergedTree = true).assertIsDisplayed()
            captureReviewScreenshot(compose, "weekly-chat-save-error")
        } finally {
            compose.runOnUiThread { store.clear() }
            db.close()
            service.saveConfig(original)
        }
    }
}

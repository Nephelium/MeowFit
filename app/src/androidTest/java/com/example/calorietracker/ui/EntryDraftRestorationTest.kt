package com.example.calorietracker.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.AppDatabase
import com.example.calorietracker.data.CalorieRepository
import com.example.calorietracker.data.ai.AiService
import com.example.calorietracker.ui.screens.AddEntryScreen
import org.junit.Rule
import org.junit.Test

class EntryDraftRestorationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun manualDraftSurvivesTabSwitchAndSavedStateRecreation() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val store = ViewModelStore()
        lateinit var vm: AiViewModel
        compose.runOnUiThread { vm = AiViewModel(app, AiService(app), CalorieRepository(db, app)); store.put("draft", vm) }
        try {
            val restoration = StateRestorationTester(compose)
            restoration.setContent { MaterialTheme { AddEntryScreen(aiViewModel = vm, onSave = { Result.success(Unit) }, onCancel = {}) } }
            compose.onNodeWithText("名称").performTextInput("回归测试午餐")
            compose.onNodeWithText("拍照识别").performClick()
            compose.onNodeWithText("手动输入").performClick()
            compose.onNodeWithText("回归测试午餐").assertExists()
            restoration.emulateSavedInstanceStateRestore()
            compose.onNodeWithText("回归测试午餐").assertExists()
        } finally { compose.runOnUiThread { store.clear() }; db.close() }
    }
}

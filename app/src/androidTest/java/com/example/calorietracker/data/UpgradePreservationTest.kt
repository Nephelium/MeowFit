package com.example.calorietracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.CalorieTrackerApp
import com.example.calorietracker.domain.MedicationPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.File

/** 可分别在旧包和新包上运行两个方法，验证覆盖安装保留实际磁盘数据。 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UpgradePreservationTest {
    private val app = ApplicationProvider.getApplicationContext<Context>() as CalorieTrackerApp
    private val date = "2026-10-10"

    @Test fun phase01SeedPreviousVersion() = runBlocking {
        val repo = app.repository
        repo.saveUserProfile(testProfile().copy(name = "升级回归样例"))
        repo.updateWeight(date, 67.85f)
        repo.updateWater(date, 1500)
        repo.updateSleep(date, 465)
        repo.updateMedications("回归药品", "08:00")
        // 样例是已发生的历史打卡，直接固定旧版应持有的历史药单及勾选。
        val catalog = app.database.userDao().getUserProfileSync()!!.medicationCatalog()
        app.database.recordDao().updateMedicationState(date, "1", MedicationPolicy.encode(catalog))
        assertEquals(listOf(true), medicationPresentation(app.database.userDao().getUserProfileSync(),
            app.database.recordDao().getDailyRecordSync(date), date).taken)
        val directory = File(app.filesDir, "record_images").apply { mkdirs() }
        val image = File(directory, "upgrade-preservation.png")
        image.outputStream().use { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.CYAN)
        }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        repo.addRecordItems(listOf(
            CalorieItemEntity("upgrade-food", date, "food", "回归午餐", 200.0, time = "12:00", imageUrl = image.absolutePath, createdAt = "test"),
            CalorieItemEntity("upgrade-exercise", date, "exercise", "回归步行", 60.0, time = "16:00", notes = "时长: 20 分钟", createdAt = "test")
        ))
        val chat = AiChatMessageEntity(role = "assistant", content = "升级保留的周报对话", weekStartDate = "2026-10-05", timestamp = 1234567L)
        if (!app.database.aiDao().messageExists(chat.timestamp, chat.role, chat.content)) repo.addAiMessage(chat)
    }

    @Test fun phase02VerifyUpdatedVersion() = runBlocking {
        @Suppress("DEPRECATION")
        val installed = app.packageManager.getPackageInfo(app.packageName, 0)
        // 版本号以 BuildConfig 为唯一来源；安装包必须是本次构建的版本。
        assertEquals(com.example.calorietracker.BuildConfig.VERSION_NAME, installed.versionName)
        assertEquals("升级回归样例", app.database.userDao().getUserProfileSync()!!.name)
        val record = app.database.recordDao().getDailyRecordSync(date)!!
        assertEquals(67.85f, record.weight!!, 0f)
        assertEquals(1500, record.totalWater)
        assertEquals(465, record.sleepDuration)
        assertEquals(200, record.totalIntake)
        assertEquals(60, record.totalBurned)
        val medicines = medicationPresentation(app.database.userDao().getUserProfileSync(), record, date)
        assertEquals(listOf("回归药品"), medicines.medicines.map { it.name })
        assertEquals(listOf(true), medicines.taken)
        val items = app.database.recordDao().getItemsForDateSync(date)
        assertEquals(2, items.size)
        val image = File(items.first { it.id == "upgrade-food" }.imageUrl!!)
        assertTrue(image.exists())
        assertEquals(android.graphics.Color.CYAN, BitmapFactory.decodeFile(image.absolutePath).getPixel(0, 0))
        assertEquals("升级保留的周报对话", app.repository.getAiMessagesByWeek("2026-10-05").first().single().content)
    }
}

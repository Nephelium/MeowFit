package com.example.calorietracker.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.backup.AutoBackupResult
import com.example.calorietracker.data.backup.BackupManager
import com.example.calorietracker.util.AppImageStore
import com.example.calorietracker.util.ImageStorageUtils
import com.example.calorietracker.data.ai.AiService
import com.example.calorietracker.domain.MedicationPolicy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCompatibilityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var manager: BackupManager
    private val temp = mutableListOf<File>()
    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build(); manager = BackupManager(context, db) }
    @After fun cleanup() { db.close(); temp.forEach { it.delete() } }
    private fun file(suffix: String) = File(context.cacheDir, "test-${UUID.randomUUID()}.$suffix").also { temp += it }
    private fun zip(json: String) = file("zip").also { out ->
        ZipOutputStream(out.outputStream()).use { it.putNextEntry(ZipEntry("backup.json")); it.write(json.toByteArray()); it.closeEntry() }
    }

    @Test fun legacyJsonRestoresAndMalformedRecordLeavesExistingDataUntouched() = runBlocking {
        val old = file("json").apply { writeText("""{"version":1,"dailyRecords":[{"date":"2026-09-01","totalWater":500}]}""") }
        assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(old)))
        assertEquals(500, db.recordDao().getDailyRecordSync("2026-09-01")!!.totalWater)
        val bad = file("json").apply { writeText("""{"version":1,"dailyRecords":[{"date":"2026-09-01","totalWater":999},{"date":"invalid"}]}""") }
        assertFalse(manager.restoreFromUri(Uri.fromFile(bad)))
        assertEquals(500, db.recordDao().getDailyRecordSync("2026-09-01")!!.totalWater)
        val future = file("json").apply { writeText("""{"version":999,"dailyRecords":[]}""") }
        assertFalse(manager.restoreFromUri(Uri.fromFile(future)))
    }

    @Test fun zipRoundTripPreservesMedicationIdentityAndRecalculatesTotals() = runBlocking {
        val repo = CalorieRepository(db, context)
        repo.saveUserProfile(testProfile())
        repo.updateMedications("甲药,乙药", "08:00,20:00")
        repo.updateMedicationTaken("2026-09-01", "1,0")
        val original = db.recordDao().getDailyRecordSync("2026-09-01")!!
        repo.addRecordItem(CalorieItemEntity(id = "meal", date = original.date, type = "food", name = "米饭",
            calories = 120.0, carbs = 20.0, protein = 2.0, fat = 1.0, time = "12:00", createdAt = "test"))
        val target = file("zip")
        assertTrue(manager.lastError, manager.performManualBackup(Uri.fromFile(target)))
        withContext(Dispatchers.IO) { db.clearAllTables() }
        assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(target)))
        assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(target)))
        val restored = db.recordDao().getDailyRecordSync(original.date)!!
        assertEquals(original.medicationSnapshot, restored.medicationSnapshot)
        assertEquals("1,0", restored.medicationTaken)
        assertEquals(120, restored.totalIntake)
        assertEquals(1, db.recordDao().getAllCalorieItemsSync().size)
    }

    @Test fun missingZipImageRejectsEntireRestore() = runBlocking {
        db.userDao().insertUserProfile(testProfile())
        val target = zip("""{"version":7,"userProfile":{"name":"must not replace"},"calorieItems":[{"id":"missing","date":"2026-09-01","type":"food","name":"食物","calories":12,"imageUrl":"images/records/missing.png"}]}""")
        assertFalse(manager.restoreFromUri(Uri.fromFile(target)))
        assertEquals("Test", db.userDao().getUserProfileSync()!!.name)
        assertTrue(db.recordDao().getAllCalorieItemsSync().isEmpty())
    }

    @Test fun repeatedRestoreDoesNotDuplicateChatsOrLeakImages() = runBlocking {
        val repo = CalorieRepository(db, context)
        repo.saveUserProfile(testProfile())
        val imageDir = ImageStorageUtils.getImageDir(context)
        val chatDir = AppImageStore.chatDirectory(context)
        val recordImage = File(imageDir, "test_${UUID.randomUUID()}.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val chatImage = File(chatDir, "test_${UUID.randomUUID()}.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        try {
            repo.addRecordItem(CalorieItemEntity(id = "photo", date = "2026-09-02", type = "food", name = "面包",
                calories = 200.0, time = "08:00", imageUrl = recordImage.absolutePath, createdAt = "test"))
            // AI 回复常带首尾换行；周报空白回复来自旧版本，不得让整份备份失效。
            db.aiDao().insertMessage(AiChatMessageEntity(role = "assistant", content = "回复\n",
                imageUrl = Uri.fromFile(chatImage).toString(), timestamp = 1L))
            db.aiDao().insertMessage(AiChatMessageEntity(role = "assistant", content = "", weekStartDate = "2026-08-31", timestamp = 2L))
            val target = file("zip")
            assertTrue(manager.lastError, manager.performManualBackup(Uri.fromFile(target)))
            val recordFiles = imageDir.listFiles()!!.count { it.isFile }
            val chatFiles = chatDir.listFiles()!!.count { it.isFile }

            repeat(2) { assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(target))) }

            assertEquals(recordFiles, imageDir.listFiles()!!.count { it.isFile })
            assertEquals(chatFiles, chatDir.listFiles()!!.count { it.isFile })
            assertEquals(2, db.aiDao().getAllMessagesSync().size)
            assertTrue(File(db.recordDao().getItemById("photo")!!.imageUrl!!).isFile)
            assertTrue(chatImage.isFile)
        } finally {
            db.recordDao().getAllCalorieItemsSync().forEach { ImageStorageUtils.deleteRecordImage(context, it.imageUrl) }
            recordImage.delete()
            chatImage.delete()
        }
    }

    @Test fun nonemptyManualExportResumesAutomaticBackup() = runBlocking {
        manager.setAutoBackupSuspended(true)
        try {
            CalorieRepository(db, context).updateWater("2026-11-30", 250)
            val target = File.createTempFile("manual", ".zip", context.cacheDir)
            assertTrue(manager.lastError, manager.performManualBackup(Uri.fromFile(target)))
            assertTrue(target.length() > 0)
            assertFalse(manager.isAutoBackupSuspended())
        } finally { manager.setAutoBackupSuspended(false) }
    }

    @Test fun identicalLegacyRowsStayDistinctAcrossRepeatedRestore() = runBlocking {
        val row = """{"date":"2026-09-03","type":"food","name":"苹果","calories":52}"""
        val target = zip("""{"version":1,"calorieItems":[$row,$row]}""")
        repeat(2) { assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(target))) }
        assertEquals(2, db.recordDao().getItemsForDateSync("2026-09-03").size)
        assertEquals(104, db.recordDao().getDailyRecordSync("2026-09-03")!!.totalIntake)
    }

    @Test fun itemOnlyBackupKeepsExistingDailyValues() = runBlocking {
        CalorieRepository(db, context).updateWater("2026-09-03", 800)
        val target = zip("""{"version":7,"calorieItems":[{"id":"apple","date":"2026-09-03","type":"food","name":"苹果","calories":52}]}""")
        assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(target)))
        val record = db.recordDao().getDailyRecordSync("2026-09-03")!!
        assertEquals(800, record.totalWater)
        assertEquals(52, record.totalIntake)
    }

    @Test fun autoBackupSkipsEmptyDataAndStaysSuspendedAfterClear() = runBlocking {
        try {
            manager.setAutoBackupSuspended(false)
            assertEquals(AutoBackupResult.SKIPPED_EMPTY, manager.performAutoBackup())
            manager.clearAllDataAndCache() // 部分缓存清理失败不影响暂停标记
            assertTrue(manager.isAutoBackupSuspended())
            CalorieRepository(db, context).updateWater("2026-09-04", 300)
            assertEquals(AutoBackupResult.SKIPPED_SUSPENDED, manager.performAutoBackup())
            val backup = zip("""{"version":7,"dailyRecords":[{"date":"2026-09-05","totalWater":100}]}""")
            assertTrue(manager.lastError, manager.restoreFromUri(Uri.fromFile(backup)))
            assertFalse(manager.isAutoBackupSuspended())
        } finally {
            manager.setAutoBackupSuspended(false)
        }
    }

    @Test fun restoredPromptsAreObservedByLiveService() = runBlocking {
        val service = AiService(context)
        val before = service.getConfig()
        try {
            service.saveConfig(before.copy(customChatPrompt = "before"))
            val observed = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5000) { service.observeConfig().first { it.customChatPrompt == "restored" } }
            }
            val target = zip("""{"version":7,"dailyRecords":[],"customChatPrompt":"restored"}""")
            assertTrue(manager.restoreFromUri(Uri.fromFile(target)))
            assertEquals("restored", observed.await().customChatPrompt)
        } finally { service.saveConfig(before) }
    }
}

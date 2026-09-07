package com.example.calorietracker.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.calorietracker.data.backup.BackupManager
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

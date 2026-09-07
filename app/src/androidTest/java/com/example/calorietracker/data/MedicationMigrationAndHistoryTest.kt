package com.example.calorietracker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.calorietracker.domain.MedicationPolicy
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MedicationMigrationAndHistoryTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun version17SchemaMigratesWithoutLosingNamesOrTakenFlags() {
        val name = "migration-17-18-test"
        helper.createDatabase(name, 17).use { db ->
            val schema = JsonParser.parseString(InstrumentationRegistry.getInstrumentation().context.assets
                .open("com.example.calorietracker.data.AppDatabase/17.json").bufferedReader().use { it.readText() }).asJsonObject
            for ((table, overrides) in listOf(
                "user_profile" to mapOf("id" to 1, "medications" to "甲药,乙药", "medicationTimes" to "08:00,20:00"),
                "daily_records" to mapOf("date" to "2026-09-06", "medicationTaken" to "1,0")
            )) {
                val entity = schema["database"].asJsonObject["entities"].asJsonArray.first { it.asJsonObject["tableName"].asString == table }.asJsonObject
                val values = ContentValues()
                entity["fields"].asJsonArray.forEach { raw ->
                    val field = raw.asJsonObject
                    val column = field["columnName"].asString
                    if (field["notNull"].asBoolean) when (field["affinity"].asString) {
                        "TEXT" -> values.put(column, "")
                        "INTEGER" -> values.put(column, 0)
                        "REAL" -> values.put(column, 0.0)
                    }
                }
                overrides.forEach { (key, value) -> when(value) { is String -> values.put(key,value); is Int -> values.put(key,value) } }
                db.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
            }
        }
        helper.runMigrationsAndValidate(name, 18, true, AppDatabase.MIGRATION_17_18).use { db ->
            db.query("SELECT medicationTaken, medicationSnapshot FROM daily_records").use {
                assertTrue(it.moveToFirst())
                assertEquals("1,0", it.getString(0))
                assertEquals(listOf("甲药", "乙药"), MedicationPolicy.decode(it.getString(1)).map { medicine -> medicine.name })
            }
            db.query("SELECT medicationIds FROM user_profile").use {
                assertTrue(it.moveToFirst())
                assertEquals(2, it.getString(0).split(",").distinct().size)
            }
        }
        context.deleteDatabase(name)
    }

    @Test fun deletingAndReorderingMedicinePreservesDailyHistoryAndNewMarks() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = CalorieRepository(db, context)
            repo.saveUserProfile(testProfile())
            repo.updateMedications("甲药,乙药", "08:00,20:00")
            repo.updateMedicationTaken("2026-09-06", "1,0")
            val old = db.userDao().getUserProfileSync()!!
            repo.updateMedications("乙药", "21:00")
            val current = db.userDao().getUserProfileSync()!!
            val historical = medicationPresentation(current, db.recordDao().getDailyRecordSync("2026-09-06"), "2026-09-06", "2026-09-07")
            assertEquals(listOf("甲药", "乙药"), historical.medicines.map { it.name })
            assertEquals(listOf(true, false), historical.taken)
            assertEquals(old.medicationCatalog()[1].id, current.medicationCatalog().single().id)
            repo.updateMedicationTaken("2026-09-07", "1")
            val today = medicationPresentation(current, db.recordDao().getDailyRecordSync("2026-09-07"), "2026-09-07", "2026-09-07")
            assertEquals(listOf(true), today.taken)
            repo.updateSleepGoal(8f)
            repo.saveUserProfile(old.copy(name = "updated"))
            assertEquals(8f, db.userDao().getUserProfileSync()!!.sleepGoal)
            assertEquals("乙药", db.userDao().getUserProfileSync()!!.medications)
        } finally { db.close() }
    }

    @Test fun invalidBatchDoesNotPartiallyWriteValidItems() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = CalorieRepository(db, context)
            val valid = CalorieItemEntity(id = "valid", date = "2026-09-07", type = "food", name = "食物",
                calories = 100.0, carbs = 0.0, protein = 0.0, fat = 0.0, time = "12:00", createdAt = "test")
            assertTrue(runCatching { repo.addRecordItems(listOf(valid, valid.copy(id = "invalid", calories = Double.NaN))) }.isFailure)
            assertTrue(db.recordDao().getAllCalorieItemsSync().isEmpty())
            assertTrue(db.recordDao().getAllRecordsSync().isEmpty())
        } finally { db.close() }
    }
}

internal fun testProfile() = UserProfileEntity(name = "Test", gender = "female", age = 25, birthDate = "",
    height = 165f, weight = 60f, targetWeight = 55f, activityLevel = "sedentary", goal = "lose",
    dailyCalorieTarget = 1800, createdAt = "test")

package com.example.calorietracker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserProfilePartialUpdateTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun independentSettingsDoNotOverwriteEachOther() = runBlocking {
        val dao = database.userDao()
        dao.insertUserProfile(profile())

        coroutineScope {
            launch { dao.updateShowMacros(true) }
            launch { dao.updateMedications("甲药,乙药", "08:00,20:00") }
            launch { dao.updateWeekStartDay(java.util.Calendar.MONDAY) }
        }

        val updated = requireNotNull(dao.getUserProfileSync())
        assertTrue(updated.showMacros)
        assertEquals("甲药,乙药", updated.medications)
        assertEquals("08:00,20:00", updated.medicationTimes)
        assertEquals(java.util.Calendar.MONDAY, updated.weekStartDay)
    }

    private fun profile() = UserProfileEntity(
        name = "User",
        gender = "female",
        age = 25,
        birthDate = "2001-01-01",
        height = 165f,
        weight = 60f,
        targetWeight = 55f,
        activityLevel = "sedentary",
        goal = "lose",
        dailyCalorieTarget = 1800,
        createdAt = "now"
    )
}

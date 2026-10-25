package com.example.calorietracker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class WeightAndChatWriteTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun invalidWeightsCannotClearExistingValueOrCreateEmptyRecords() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = CalorieRepository(db, context)
            repo.saveUserProfile(testProfile())
            repo.updateWeight("2026-10-24", 68f)
            for (invalid in listOf(Float.POSITIVE_INFINITY, Float.NaN, 0f, -1f, 19.9f, 400.1f)) {
                assertTrue(runCatching { repo.updateWeight("2026-10-24", invalid) }.isFailure)
                assertTrue(runCatching { repo.updateWeight("2026-10-23", invalid) }.isFailure)
                assertEquals(68f, db.recordDao().getDailyRecordSync("2026-10-24")!!.weight!!, 0f)
                assertNull(db.recordDao().getDailyRecordSync("2026-10-23"))
                assertEquals(60f, db.userDao().getUserProfileSync()!!.weight, 0f)
            }
            repo.updateWeight("2026-10-24", null)
            assertNull(db.recordDao().getDailyRecordSync("2026-10-24")!!.weight)
        } finally { db.close() }
    }

    @Test fun explicitValidWeightBoundariesRoundTrip() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = CalorieRepository(db, context)
            for (weight in listOf(20f, 400f)) {
                repo.updateWeight("2026-10-24", weight)
                assertEquals(weight, db.recordDao().getDailyRecordSync("2026-10-24")!!.weight!!, 0f)
            }
        } finally { db.close() }
    }

    @Test fun retriedWeeklyMessageIsIdempotentAndIsolatedByWeek() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = CalorieRepository(db, context)
            val reply = AiChatMessageEntity(role = "assistant", content = "same reply", timestamp = 1234L, weekStartDate = "2026-10-19")
            coroutineScope { repeat(2) { launch { repo.saveWeeklyChatMessage(reply) } } }
            assertEquals(1, repo.getAiMessagesByWeek("2026-10-19").first().size)
            repo.saveWeeklyChatMessage(reply.copy(weekStartDate = "2026-10-12"))
            assertEquals(1, repo.getAiMessagesByWeek("2026-10-12").first().size)
            assertTrue(repo.getGlobalAiMessagesSync().isEmpty())
        } finally { db.close() }
    }
}

package com.example.calorietracker.domain

import org.junit.Assert.*
import org.junit.Test

class AutoBackupPolicyTest {
    private val empty = BackupContentSummary(0, 0, 0, 0, 0)

    @Test fun emptyDatabaseNeverOverwritesBackupEvenWhenRequested() {
        assertEquals(AutoBackupDecision.SKIP_EMPTY, AutoBackupPolicy.decide(empty, suspended = false, userRequested = false))
        assertEquals(AutoBackupDecision.SKIP_EMPTY, AutoBackupPolicy.decide(empty, suspended = true, userRequested = true))
    }

    @Test fun suspensionBlocksOnlyAutomaticBackups() {
        val data = empty.copy(items = 1)
        assertEquals(AutoBackupDecision.SKIP_SUSPENDED, AutoBackupPolicy.decide(data, suspended = true, userRequested = false))
        assertEquals(AutoBackupDecision.WRITE, AutoBackupPolicy.decide(data, suspended = true, userRequested = true))
        assertEquals(AutoBackupDecision.WRITE, AutoBackupPolicy.decide(data, suspended = false, userRequested = false))
    }

    @Test fun anyUserCreatedContentCountsAsData() {
        listOf(
            empty.copy(recordsWithValues = 1), empty.copy(chatMessages = 1),
            empty.copy(weeklySummaries = 1), empty.copy(foodTemplates = 1)
        ).forEach { assertTrue(AutoBackupPolicy.hasUserData(it)) }
    }

    @Test fun placeholderDailyRowsAreNotUserData() {
        assertFalse(AutoBackupPolicy.recordHasValues(null, 0, 0, ""))
        assertFalse(AutoBackupPolicy.recordHasValues(null, 0, 0, "0,0"))
        assertFalse(AutoBackupPolicy.recordHasValues(Float.NaN, 0, 0, null))
        assertTrue(AutoBackupPolicy.recordHasValues(60f, 0, 0, ""))
        assertTrue(AutoBackupPolicy.recordHasValues(null, 250, 0, ""))
        assertTrue(AutoBackupPolicy.recordHasValues(null, 0, 420, ""))
        assertTrue(AutoBackupPolicy.recordHasValues(null, 0, 0, "0,1"))
    }
}

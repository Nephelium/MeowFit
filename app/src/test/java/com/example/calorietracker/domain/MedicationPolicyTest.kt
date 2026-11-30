package com.example.calorietracker.domain

import org.junit.Assert.*
import org.junit.Test

class MedicationPolicyTest {
    @Test fun legacyCatalogPadsAbsentTimeSlotsBeforeAddingAnotherMedicine() {
        val old = MedicationPolicy.catalog("甲", "", "")
        val times = (old.map { it.time } + "20:00").joinToString(",")
        val updated = MedicationPolicy.reconcile(old, "甲,乙", times)
        assertEquals(listOf("", "20:00"), updated.map { it.time })
        assertEquals(listOf("乙"), MedicationPolicy.overdue(updated, emptyList(), 1200).map { it.name })
    }

    @Test fun deletingFirstMedicineDoesNotMarkSecondAsTaken() {
        val old = listOf(MedicationDefinition("a", "甲", "08:00"), MedicationDefinition("b", "乙", "09:00"))
        val current = MedicationPolicy.reconcile(old, "乙", "09:00")
        assertEquals("b", current.single().id)
        assertEquals(listOf(false), MedicationPolicy.takenFor(current, old, "1,0"))
    }

    @Test fun reorderAndTimeChangeKeepIdentity() {
        val old = listOf(MedicationDefinition("a", "甲", "08:00"), MedicationDefinition("b", "乙", "09:00"))
        val current = MedicationPolicy.reconcile(old, "乙,甲,丙", "10:00,08:00,12:00")
        assertEquals(listOf("b", "a"), current.take(2).map { it.id })
        assertEquals(listOf(false, true, false), MedicationPolicy.takenFor(current, old, "1,0"))
        assertEquals(old, MedicationPolicy.decode(MedicationPolicy.encode(old)))
    }

    @Test fun legacyCatalogHasDeterministicDistinctIds() {
        val first = MedicationPolicy.catalog("甲,甲", "08:00,20:00", "")
        assertEquals(first, MedicationPolicy.catalog("甲,甲", "08:00,20:00", ""))
        assertEquals(2, first.map { it.id }.distinct().size)
    }

    @Test fun snapshotKeepsRetiredMedicineAndItsTakenState() {
        val old = listOf(MedicationDefinition("a", "甲", "08:00"), MedicationDefinition("b", "乙", "09:00"))
        val current = listOf(old[1], MedicationDefinition("c", "丙", "12:00"))
        val updated = MedicationPolicy.mergeTaken(old, "1,0", current, listOf(true, false))
        assertEquals(listOf("a", "b", "c"), updated.first.map { it.id })
        assertEquals("1,1,0", updated.second)
    }

    @Test fun overdueUsesEachMedicineOwnTimeAndTakenFlag() {
        val medicines = listOf(
            MedicationDefinition("a", "甲", "08:00"), MedicationDefinition("b", "乙", ""),
            MedicationDefinition("c", "丙", "12:30"), MedicationDefinition("d", "丁", "bad")
        )
        assertEquals(listOf("c"), MedicationPolicy.overdue(medicines, listOf(true, false, false, false), 12 * 60 + 30).map { it.id })
        assertEquals(listOf("a"), MedicationPolicy.overdue(medicines, emptyList(), 9 * 60).map { it.id })
        assertTrue(MedicationPolicy.overdue(medicines, emptyList(), 7 * 60).isEmpty())
    }
}

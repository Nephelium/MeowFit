package com.example.calorietracker.data

import com.example.calorietracker.domain.MedicationDefinition
import com.example.calorietracker.domain.MedicationPolicy
import java.time.LocalDate

fun UserProfileEntity.medicationCatalog(): List<MedicationDefinition> =
    MedicationPolicy.catalog(medications, medicationTimes, medicationIds)

data class MedicationPresentation(val medicines: List<MedicationDefinition>, val taken: List<Boolean>)

fun medicationPresentation(profile: UserProfileEntity?, record: DailyRecordEntity?, date: String, today: String = LocalDate.now().toString()): MedicationPresentation {
    val current = profile?.medicationCatalog().orEmpty()
    val saved = if (record?.medicationSnapshot.isNullOrBlank()) current else MedicationPolicy.decode(record?.medicationSnapshot)
    val display = if (date < today && record != null) saved else current
    return MedicationPresentation(display, MedicationPolicy.takenFor(display, saved, record?.medicationTaken.orEmpty()))
}

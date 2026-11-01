package com.example.calorietracker.domain

import com.google.gson.Gson
import java.util.UUID

data class MedicationDefinition(val id: String, val name: String, val time: String)

/** Legacy positional values are always interpreted against their own saved catalog. */
object MedicationPolicy {
    private val gson = Gson()

    fun catalog(names: String, times: String, ids: String): List<MedicationDefinition> {
        val timeList = times.split(',')
        val idList = ids.split(',')
        return names.split(',').mapIndexedNotNull { index, raw ->
            val name = raw.trim().takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
            MedicationDefinition(
                idList.getOrNull(index)?.takeIf { it.isNotBlank() }
                    ?: UUID.nameUUIDFromBytes("meowfit-legacy:$index:$name".toByteArray(Charsets.UTF_8)).toString(),
                name, timeList.getOrNull(index)?.trim().orEmpty()
            )
        }
    }

    fun reconcile(previous: List<MedicationDefinition>, names: String, times: String): List<MedicationDefinition> {
        val remaining = previous.toMutableList()
        return catalog(names, times, "").map { incoming ->
            val index = remaining.indexOfFirst { it.name == incoming.name && it.time == incoming.time }
                .takeIf { it >= 0 } ?: remaining.indexOfFirst { it.name == incoming.name }
            incoming.copy(id = if (index >= 0) remaining.removeAt(index).id else UUID.randomUUID().toString())
        }
    }

    fun encode(catalog: List<MedicationDefinition>): String = gson.toJson(catalog)

    fun decode(snapshot: String?): List<MedicationDefinition> =
        if (snapshot.isNullOrBlank()) emptyList() else {
            val result = gson.fromJson(snapshot, Array<MedicationDefinition>::class.java)?.toList().orEmpty()
            require(result.all { !it.id.isNullOrBlank() && !it.name.isNullOrBlank() && it.time != null }) { "药品快照无效" }
            require(result.map { it.id }.distinct().size == result.size) { "药品 ID 重复" }
            result
        }

    fun takenFor(display: List<MedicationDefinition>, snapshot: List<MedicationDefinition>, taken: String): List<Boolean> {
        val flags = taken.split(',')
        val byId = snapshot.mapIndexed { i, medicine -> medicine.id to (flags.getOrNull(i) == "1") }.toMap()
        return display.map { byId[it.id] == true }
    }

    /** 已到服药时间且尚未打卡的药品；药品与打卡状态按同一份目录的下标对应。 */
    fun overdue(medicines: List<MedicationDefinition>, taken: List<Boolean>, minuteOfDay: Int): List<MedicationDefinition> =
        medicines.filterIndexed { index, medicine ->
            val scheduled = minuteOfDay(medicine.time) ?: return@filterIndexed false
            minuteOfDay >= scheduled && !taken.getOrElse(index) { false }
        }

    private fun minuteOfDay(time: String): Int? {
        val parts = time.trim().split(':')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return hour * 60 + minute
    }

    fun mergeTaken(snapshot: List<MedicationDefinition>, taken: String, display: List<MedicationDefinition>, values: List<Boolean>): Pair<List<MedicationDefinition>, String> {
        val merged = snapshot + display.filter { entry -> snapshot.none { it.id == entry.id } }
        val flags = takenFor(merged, snapshot, taken).toMutableList()
        display.forEachIndexed { i, medicine -> flags[merged.indexOfFirst { it.id == medicine.id }] = values.getOrElse(i) { false } }
        return merged to flags.joinToString(",") { if (it) "1" else "0" }
    }
}

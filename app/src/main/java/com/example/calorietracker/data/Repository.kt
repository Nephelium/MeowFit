package com.example.calorietracker.data

import android.content.Context
import androidx.room.withTransaction
import com.example.calorietracker.util.CalorieUtils
import com.example.calorietracker.util.ImageStorageUtils
import com.example.calorietracker.domain.MedicationPolicy
import com.example.calorietracker.domain.BodyWeightPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlin.math.roundToInt

class CalorieRepository(
    private val database: AppDatabase,
    private val context: Context
) {
    private val userDao = database.userDao()
    private val recordDao = database.recordDao()
    private val aiDao = database.aiDao()
    private val foodTemplateDao = database.foodTemplateDao()

    val userProfile: Flow<UserProfileEntity?> = userDao.getUserProfile()

    fun getAllAiMessages(): Flow<List<AiChatMessageEntity>> = aiDao.getGlobalMessages()

    fun getAiMessagesByWeek(weekStartDate: String): Flow<List<AiChatMessageEntity>> =
        aiDao.getMessagesByWeek(weekStartDate)

    suspend fun getAllAiMessagesSync(): List<AiChatMessageEntity> = aiDao.getAllMessagesSync()

    suspend fun getGlobalAiMessagesSync(): List<AiChatMessageEntity> = aiDao.getGlobalMessagesSync()

    suspend fun addAiMessage(message: AiChatMessageEntity) {
        aiDao.insertMessage(message)
    }

    suspend fun saveWeeklyChatMessage(message: AiChatMessageEntity) {
        val week = requireNotNull(message.weekStartDate)
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            database.withTransaction {
                if (!aiDao.weeklyMessageExists(week, message.timestamp, message.role, message.content)) {
                    aiDao.insertMessage(message.copy(id = 0))
                }
            }
        }
    }

    suspend fun clearAiMessages() {
        aiDao.clearGlobalMessages()
    }

    suspend fun clearAiMessagesByWeek(weekStartDate: String) {
        aiDao.clearMessagesByWeek(weekStartDate)
    }

    fun getDailyRecord(date: String): Flow<DailyRecordEntity?> = recordDao.getDailyRecord(date)
    
    fun getItemsForDate(date: String): Flow<List<CalorieItemEntity>> = recordDao.getItemsForDate(date)

    fun getAllRecords(): Flow<List<DailyRecordEntity>> = recordDao.getAllRecords()

    fun getAllCalorieItems(): Flow<List<CalorieItemEntity>> = recordDao.getAllCalorieItems()

    fun getAllFoodTemplates(): Flow<List<FoodTemplateEntity>> = foodTemplateDao.getAllTemplates()

    suspend fun saveUserProfile(profile: UserProfileEntity) {
        require(BodyWeightPolicy.isValid(profile.weight) && BodyWeightPolicy.isValid(profile.targetWeight)) {
            BodyWeightPolicy.ERROR_MESSAGE
        }
        database.withTransaction {
            val existing = userDao.getUserProfileSync()
            val updated = existing?.copy(
                name = profile.name, gender = profile.gender, age = profile.age,
                birthDate = profile.birthDate, height = profile.height, weight = profile.weight,
                targetWeight = profile.targetWeight, activityLevel = profile.activityLevel,
                goal = profile.goal, dailyCalorieTarget = profile.dailyCalorieTarget
            ) ?: profile.copy(id = 1, medicationIds = profile.medicationCatalog().joinToString(",") { it.id })
            userDao.insertUserProfile(updated)
        }
    }

    private fun validateRecord(item: CalorieItemEntity) {
        require(item.name.isNotBlank() && item.type in setOf("food", "exercise")) { "记录名称或类型无效" }
        java.time.LocalDate.parse(item.date)
        require(listOf(item.calories, item.carbs, item.protein, item.fat).all { it.isFinite() && it >= 0.0 }) { "热量和营养数值应为非负有限数值" }
    }

    suspend fun addRecordItem(item: CalorieItemEntity) {
        addRecordItems(listOf(item))
    }

    suspend fun addRecordItems(items: List<CalorieItemEntity>) {
        if (items.isEmpty()) return
        items.forEach(::validateRecord)
        database.withTransaction {
            val dates = items.map { it.date }.toSet()
            dates.forEach { date -> ensureDailyRecord(date) }
            recordDao.insertCalorieItems(items)
            dates.forEach { date -> updateDailyTotalsInTransaction(date) }
        }
    }

    suspend fun updateItem(item: CalorieItemEntity) {
        validateRecord(item)
        var oldImageToDelete: String? = null
        database.withTransaction {
            val previous = recordDao.getItemById(item.id)
            val previousDate = previous?.date
            if (previous?.imageUrl != item.imageUrl) oldImageToDelete = previous?.imageUrl
            ensureDailyRecord(item.date)
            recordDao.insertItem(item)
            buildSet {
                previousDate?.let(::add)
                add(item.date)
            }.forEach { date -> updateDailyTotalsInTransaction(date) }
        }
        ImageStorageUtils.deleteRecordImage(context, oldImageToDelete)
    }

    suspend fun deleteItem(item: CalorieItemEntity) {
        database.withTransaction {
            recordDao.deleteItem(item)
            ensureDailyRecord(item.date)
            updateDailyTotalsInTransaction(item.date)
        }
        ImageStorageUtils.deleteRecordImage(context, item.imageUrl)
    }

    suspend fun updateWater(date: String, amount: Int) {
        database.withTransaction {
            ensureDailyRecord(date)
            recordDao.updateWaterValue(date, amount.coerceAtLeast(0))
        }
    }

    suspend fun updateSleep(date: String, duration: Int) {
        database.withTransaction {
            ensureDailyRecord(date)
            recordDao.updateSleepValue(date, duration.coerceAtLeast(0))
        }
    }

    suspend fun updateWeight(date: String, weight: Float?) {
        require(weight == null || BodyWeightPolicy.isValid(weight)) { BodyWeightPolicy.ERROR_MESSAGE }
        val normalizedWeight = weight
        database.withTransaction {
            val exists = recordDao.getDailyRecordSync(date) != null
            if (exists || normalizedWeight != null) {
                ensureDailyRecord(date)
                recordDao.updateWeightValue(date, normalizedWeight)
            }

            // Also update user profile weight if it's today or latest.
            // 读-改-写必须同事务，避免与并发 saveProfile 互相覆盖。
            val profile = userDao.getUserProfile().firstOrNull()
            if (profile != null && date == CalorieUtils.getTodayString() && normalizedWeight != null) {
                 // Recalculate target
                 val currentAge = if (profile.birthDate.isNotBlank()) CalorieUtils.calculateAge(profile.birthDate) else profile.age

                 val newTarget = CalorieUtils.calculateDailyTarget(
                     profile.gender, normalizedWeight, profile.height, currentAge, profile.activityLevel, profile.goal
                 )
                 userDao.insertUserProfile(profile.copy(weight = normalizedWeight, dailyCalorieTarget = newTarget, age = currentAge))
            }
        }
    }

    suspend fun updateExcludedExercises(exercises: String) {
        userDao.updateExcludedExercises(exercises)
    }

    suspend fun updateShowMacros(show: Boolean) {
        userDao.updateShowMacros(show)
    }

    suspend fun updateSleepGoal(value: Float) {
        require(value.isFinite() && value > 0f && value <= 24f) { "睡眠目标应在 0 到 24 小时之间" }
        userDao.updateSleepGoal(value)
    }

    suspend fun updateTodayThemeIndex(index: Int) {
        userDao.updateTodayTheme(index)
    }

    suspend fun updateMedicationEnabled(enabled: Boolean) {
        userDao.updateMedicationEnabled(enabled)
    }

    suspend fun updateMedications(medications: String, medicationTimes: String = "") {
        database.withTransaction {
            val old = userDao.getUserProfileSync()?.medicationCatalog().orEmpty()
            recordDao.freezeLegacyMedicationSnapshots(MedicationPolicy.encode(old))
            val updated = MedicationPolicy.reconcile(old, medications, medicationTimes)
            userDao.updateMedicationCatalog(updated.joinToString(",") { it.name }, updated.joinToString(",") { it.time }, updated.joinToString(",") { it.id })
        }
    }

    suspend fun updateMedicationTaken(date: String, taken: String) {
        database.withTransaction {
            ensureDailyRecord(date)
            val profile = userDao.getUserProfileSync()
            val record = recordDao.getDailyRecordSync(date)
            val display = medicationPresentation(profile, record, date).medicines
            val snapshot = MedicationPolicy.decode(record?.medicationSnapshot)
            val (merged, flags) = MedicationPolicy.mergeTaken(snapshot, record?.medicationTaken.orEmpty(), display, taken.split(',').map { it == "1" })
            recordDao.updateMedicationState(date, flags, MedicationPolicy.encode(merged))
        }
    }

    suspend fun markMedicationsTaken(date: String, ids: Set<String>) {
        database.withTransaction {
            ensureDailyRecord(date)
            val profile = userDao.getUserProfileSync()
            val record = recordDao.getDailyRecordSync(date)
            val state = medicationPresentation(profile, record, date)
            val flags = state.medicines.mapIndexed { i, medicine -> state.taken[i] || medicine.id in ids }
            val (merged, taken) = MedicationPolicy.mergeTaken(MedicationPolicy.decode(record?.medicationSnapshot), record?.medicationTaken.orEmpty(), state.medicines, flags)
            recordDao.updateMedicationState(date, taken, MedicationPolicy.encode(merged))
        }
    }

    suspend fun updateWeekStartDay(weekStartDay: Int) {
        userDao.updateWeekStartDay(weekStartDay)
    }

    suspend fun searchRecentItemsByTypeAndPrefix(type: String, prefix: String, limit: Int = 8): List<CalorieItemEntity> {
        val normalizedType = if (type == "exercise") "exercise" else "food"
        val normalizedPrefix = prefix.trim()
        if (normalizedPrefix.isBlank()) return emptyList()
        return recordDao.searchRecentItemsByTypeAndKeyword(normalizedType, normalizedPrefix, limit)
    }

    suspend fun searchItemsByKeyword(keyword: String, limit: Int = 120): List<CalorieItemEntity> {
        val normalizedKeyword = keyword.trim()
        if (normalizedKeyword.isBlank()) return emptyList()
        return recordDao.searchItemsByKeyword(normalizedKeyword, limit)
    }

    suspend fun searchFoodTemplates(keyword: String, limit: Int = 20): List<FoodTemplateEntity> {
        val normalizedKeyword = keyword.trim()
        if (normalizedKeyword.isBlank()) return emptyList()
        return foodTemplateDao.searchTemplates(normalizedKeyword, limit)
    }

    suspend fun saveFoodTemplate(template: FoodTemplateEntity) {
        foodTemplateDao.upsertTemplate(template.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteFoodTemplate(template: FoodTemplateEntity) {
        foodTemplateDao.deleteTemplate(template)
    }

    suspend fun getAllFoodTemplatesSync(): List<FoodTemplateEntity> = foodTemplateDao.getAllTemplatesSync()

    suspend fun recalculateDailyTotals(dates: Collection<String>) {
        database.withTransaction {
            dates.distinct().forEach { date ->
                ensureDailyRecord(date)
                updateDailyTotalsInTransaction(date)
            }
        }
    }

    private suspend fun ensureDailyRecord(date: String) {
        val catalog = userDao.getUserProfileSync()?.medicationCatalog().orEmpty()
        recordDao.insertDailyRecord(DailyRecordEntity(date = date, medicationSnapshot = MedicationPolicy.encode(catalog)))
        val record = recordDao.getDailyRecordSync(date)
        if (record != null && record.medicationSnapshot.isBlank()) {
            recordDao.updateMedicationState(date, record.medicationTaken, MedicationPolicy.encode(catalog))
        }
    }

    private suspend fun updateDailyTotalsInTransaction(date: String) {
        val items = recordDao.getItemsForDateSync(date)
        val totalIntake = items.filter { it.type == "food" }.sumOf { it.calories }
        val totalBurned = items.filter { it.type == "exercise" }.sumOf { it.calories }
        
        // Calculate Macros
        val totalCarbs = items.filter { it.type == "food" }.sumOf { it.carbs }
        val totalProtein = items.filter { it.type == "food" }.sumOf { it.protein }
        val totalFat = items.filter { it.type == "food" }.sumOf { it.fat }
        
        val net = totalIntake - totalBurned

        recordDao.updateCalculatedTotals(
            date = date,
            totalIntake = totalIntake.roundToInt(),
            totalBurned = totalBurned.roundToInt(),
            netCalories = net.roundToInt(),
            totalCarbs = totalCarbs.roundToInt(),
            totalProtein = totalProtein.roundToInt(),
            totalFat = totalFat.roundToInt()
        )
    }
}

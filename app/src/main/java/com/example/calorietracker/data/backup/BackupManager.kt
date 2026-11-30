package com.example.calorietracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.calorietracker.data.AiChatMessageEntity
import com.example.calorietracker.data.AppDatabase
import com.example.calorietracker.data.CalorieItemEntity
import com.example.calorietracker.data.DailyRecordEntity
import com.example.calorietracker.data.FoodTemplateEntity
import com.example.calorietracker.data.UserProfileEntity
import com.example.calorietracker.data.WeeklySummaryEntity
import com.example.calorietracker.data.DailyTotals
import com.example.calorietracker.data.medicationCatalog
import com.example.calorietracker.data.updateTotals
import com.example.calorietracker.domain.AutoBackupDecision
import com.example.calorietracker.domain.AutoBackupPolicy
import com.example.calorietracker.domain.BackupContentSummary
import com.example.calorietracker.domain.MedicationPolicy
import com.example.calorietracker.domain.BackupFormatPolicy
import com.example.calorietracker.domain.nutrition.AmountUnit
import com.example.calorietracker.domain.nutrition.EnergyUnit
import com.example.calorietracker.util.AppImageStore
import com.example.calorietracker.util.ImageStorageUtils
import com.example.calorietracker.util.IconManager
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import java.util.UUID
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// DTO for UserProfile to handle version compatibility (missing fields in JSON)
data class BackupUserProfile(
    val id: Int = 1,
    val name: String? = null,
    val gender: String? = null,
    val age: Int? = null,
    val birthDate: String? = null,
    val height: Float? = null,
    val weight: Float? = null,
    val targetWeight: Float? = null,
    val activityLevel: String? = null,
    val goal: String? = null,
    val dailyCalorieTarget: Int? = null,
    val sleepGoal: Float? = null,
    val showMacros: Boolean? = null,
    val weekStartDay: Int? = null,
    val selectedTodayThemeIndex: Int? = null,
    val hasSelectedTodayTheme: Boolean? = null,
    val excludedExercises: String? = null,
    val medicationEnabled: Boolean? = null,
    val medications: String? = null,
    val medicationTimes: String? = null,
    val medicationIds: String? = null,
    val createdAt: String? = null
) {
    fun toEntity(existing: UserProfileEntity? = null): UserProfileEntity {
        return UserProfileEntity(
            id = 1,
            name = name ?: existing?.name ?: "User",
            gender = gender ?: existing?.gender ?: "male",
            age = age ?: existing?.age ?: 25,
            birthDate = birthDate ?: existing?.birthDate ?: "",
            height = height ?: existing?.height ?: 170f,
            weight = weight ?: existing?.weight ?: 60f,
            targetWeight = targetWeight ?: existing?.targetWeight ?: 55f,
            activityLevel = activityLevel ?: existing?.activityLevel ?: "sedentary",
            goal = goal ?: existing?.goal ?: "lose",
            dailyCalorieTarget = dailyCalorieTarget ?: existing?.dailyCalorieTarget ?: 2000,
            sleepGoal = sleepGoal ?: existing?.sleepGoal ?: 7.5f,
            showMacros = showMacros ?: existing?.showMacros ?: false,
            weekStartDay = when (weekStartDay ?: existing?.weekStartDay) {
                Calendar.MONDAY -> Calendar.MONDAY
                else -> Calendar.SUNDAY
            },
            selectedTodayThemeIndex = selectedTodayThemeIndex ?: existing?.selectedTodayThemeIndex ?: 0,
            hasSelectedTodayTheme = hasSelectedTodayTheme ?: existing?.hasSelectedTodayTheme ?: false,
            excludedExercises = excludedExercises ?: existing?.excludedExercises ?: "",
            medicationEnabled = medicationEnabled ?: existing?.medicationEnabled ?: false,
            medications = medications ?: existing?.medications ?: "",
            medicationTimes = medicationTimes ?: existing?.medicationTimes ?: "",
            medicationIds = medicationIds ?: if (medications == null) existing?.medicationIds.orEmpty() else
                MedicationPolicy.catalog(medications, medicationTimes.orEmpty(), "").joinToString(",") { it.id },
            createdAt = createdAt ?: existing?.createdAt ?: java.time.Instant.now().toString()
        )
    }

    companion object {
        fun fromEntity(entity: UserProfileEntity): BackupUserProfile {
            return BackupUserProfile(
                id = entity.id,
                name = entity.name,
                gender = entity.gender,
                age = entity.age,
                birthDate = entity.birthDate,
                height = entity.height,
                weight = entity.weight,
                targetWeight = entity.targetWeight,
                activityLevel = entity.activityLevel,
                goal = entity.goal,
                dailyCalorieTarget = entity.dailyCalorieTarget,
                sleepGoal = entity.sleepGoal,
                showMacros = entity.showMacros,
                weekStartDay = entity.weekStartDay,
                selectedTodayThemeIndex = entity.selectedTodayThemeIndex,
                hasSelectedTodayTheme = entity.hasSelectedTodayTheme,
                excludedExercises = entity.excludedExercises,
                medicationEnabled = entity.medicationEnabled,
                medications = entity.medications,
                medicationTimes = entity.medicationTimes,
                medicationIds = entity.medicationIds,
                createdAt = entity.createdAt
            )
        }
    }
}

data class BackupData(
    val userProfile: BackupUserProfile?,
    val dailyRecords: List<DailyRecordEntity>,
    val calorieItems: List<CalorieItemEntity>,
    val weeklySummaries: List<WeeklySummaryEntity> = emptyList(),
    val aiChatMessages: List<AiChatMessageEntity> = emptyList(),
    val foodTemplates: List<FoodTemplateEntity> = emptyList(),
    val customChatPrompt: String? = null,
    val customImagePrompt: String? = null,
    val customAnalysisPrompt: String? = null,
    val version: Int = 7,
    val timestamp: Long = System.currentTimeMillis()
)

enum class AutoBackupResult { EXPORTED, LOCAL_ONLY, SKIPPED_EMPTY, SKIPPED_SUSPENDED, FAILED }

class BackupManager(
    private val context: Context,
    private val database: AppDatabase
) {
    private val userDao = database.userDao()
    private val recordDao = database.recordDao()
    private val analysisDao = database.analysisDao()
    private val aiDao = database.aiDao()
    private val foodTemplateDao = database.foodTemplateDao()
    private val gson = Gson()
    private val backupDir = File(context.filesDir, "backups")

    private companion object {
        const val CURRENT_BACKUP_VERSION = BackupFormatPolicy.CURRENT_VERSION
        const val MAX_ARCHIVE_BYTES = BackupFormatPolicy.MAX_ARCHIVE_BYTES
        const val MAX_JSON_BYTES = BackupFormatPolicy.MAX_JSON_BYTES
        const val MAX_IMAGE_BYTES = BackupFormatPolicy.MAX_IMAGE_BYTES
        val operationMutex = Mutex()
        const val BACKUP_PREFS = "backup_prefs"
        const val KEY_AUTO_BACKUP_SUSPENDED = "auto_backup_suspended"
        const val AUTO_BACKUP_NAME = "MeowFit_AutoBackup.zip"
        const val AUTO_BACKUP_PREVIOUS_NAME = "MeowFit_AutoBackup_previous.zip"
        const val AUTO_BACKUP_STAGING_PREFIX = "MeowFit_AutoBackup_staging_"
        val AUTO_BACKUP_RENAMED = Regex("""MeowFit_AutoBackup \(\d+\)\.zip""")
    }

    init {
        if (!backupDir.exists()) {
            backupDir.mkdirs()
        }
    }

    private fun normalizeDate(date: String?): String? {
        val raw = date?.trim().orEmpty()
        if (raw.isBlank()) return null
        val parts = raw.split(Regex("[^0-9]+")).filter { it.isNotBlank() }
        if (parts.size < 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        return runCatching { java.time.LocalDate.of(year, month, day).toString() }.getOrNull()
    }

    private fun normalizeTime(time: String?): String {
        val raw = time?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val parts = raw.split(":")
        if (parts.size < 2) return ""
        val hour = parts[0].toIntOrNull() ?: return ""
        val minute = parts[1].toIntOrNull() ?: return ""
        if (hour !in 0..23 || minute !in 0..59) return ""
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    @Volatile var lastError: String? = null
        private set

    private fun validateIncomingData(data: BackupData) {
        require(data.dailyRecords.all { normalizeDate(it.date) != null }) { "备份存在无效记录日期" }
        require(data.calorieItems.all { normalizeDate(it.date) != null && it.type in setOf("food", "exercise") &&
            listOf(it.calories, it.carbs, it.protein, it.fat).all { value -> value.isFinite() && value >= 0.0 } }) { "备份存在无效饮食或运动记录" }
        require(data.weeklySummaries.all { normalizeDate(it.weekStartDate) != null }) { "备份存在无效周报日期" }
        // 空白对话内容在 sanitize 中跳过，不让一条空回复拖垮整份备份。
        require(data.aiChatMessages.all { it.role in setOf("user", "assistant") &&
            (it.weekStartDate == null || normalizeDate(it.weekStartDate) != null) }) { "备份存在无效对话记录" }
        require(data.foodTemplates.all { !it.name.isNullOrBlank() && it.referenceAmount.isFinite() && it.referenceAmount > 0 &&
            it.energyValue.isFinite() && it.energyValue >= 0 }) { "备份存在无效食物模板" }
        val dates = data.dailyRecords.map { normalizeDate(it.date) }
        require(dates.distinct().size == dates.size) { "备份存在重复日期" }
        val ids = data.calorieItems.mapNotNull { it.id?.takeIf(String::isNotBlank) }
        require(ids.distinct().size == ids.size) { "备份存在重复记录 ID" }
        data.userProfile?.let { profile ->
            profile.medicationIds?.takeIf { it.isNotBlank() }?.split(",")?.let { medicineIds ->
                require(medicineIds.none { it.isBlank() } && medicineIds.distinct().size == medicineIds.size &&
                    medicineIds.size == profile.medications.orEmpty().split(",").count { it.isNotBlank() }) { "药品 ID 与目录不匹配" }
            }
        }
    }

    private fun sanitizeBackupData(backupData: BackupData): BackupData {
        validateIncomingData(backupData)
        fun nonNegativeOrNull(value: Double?): Double? = value?.takeIf { it.isFinite() && it >= 0.0 }
        val normalizedDailyRecords = backupData.dailyRecords.mapNotNull { record ->
            val date = normalizeDate(runCatching { record.date }.getOrNull()) ?: return@mapNotNull null
            val weight = runCatching { record.weight }.getOrNull()?.takeIf { it.isFinite() && it > 0f }
            DailyRecordEntity(
                date = date,
                weight = weight,
                totalIntake = runCatching { record.totalIntake }.getOrDefault(0).coerceAtLeast(0),
                totalBurned = runCatching { record.totalBurned }.getOrDefault(0).coerceAtLeast(0),
                netCalories = runCatching { record.netCalories }.getOrDefault(0),
                totalCarbs = runCatching { record.totalCarbs }.getOrDefault(0).coerceAtLeast(0),
                totalProtein = runCatching { record.totalProtein }.getOrDefault(0).coerceAtLeast(0),
                totalFat = runCatching { record.totalFat }.getOrDefault(0).coerceAtLeast(0),
                totalWater = runCatching { record.totalWater }.getOrDefault(0).coerceAtLeast(0),
                sleepDuration = runCatching { record.sleepDuration }.getOrDefault(0).coerceAtLeast(0),
                // Gson 反序列化旧备份缺失字段时不会抛异常而是留下 null，必须判 null 兜底
                medicationTaken = (runCatching { record.medicationTaken }.getOrNull()) ?: "",
                medicationSnapshot = record.medicationSnapshot?.takeIf { it.isNotBlank() }
                    ?.also { MedicationPolicy.decode(it) }
                    ?: MedicationPolicy.encode(backupData.userProfile?.toEntity()?.medicationCatalog().orEmpty())
            )
        }.associateBy { it.date }.values.toList()

        val normalizedItems = backupData.calorieItems.mapNotNull { item ->
            val date = normalizeDate(runCatching { item.date }.getOrNull()) ?: return@mapNotNull null
            val type = if (runCatching { item.type }.getOrDefault("food") == "exercise") "exercise" else "food"
            val normalizedId = runCatching { item.id }.getOrNull().takeUnless { it.isNullOrBlank() }
                ?: UUID.randomUUID().toString()
            val normalizedName = runCatching { item.name }.getOrNull().takeUnless { it.isNullOrBlank() }
                ?: if (type == "exercise") "运动" else "食物"
            val calories = runCatching { item.calories }.getOrDefault(0.0).let { if (it.isFinite()) it else 0.0 }.coerceAtLeast(0.0)
            val carbs = runCatching { item.carbs }.getOrDefault(0.0).let { if (it.isFinite()) it else 0.0 }.coerceAtLeast(0.0)
            val protein = runCatching { item.protein }.getOrDefault(0.0).let { if (it.isFinite()) it else 0.0 }.coerceAtLeast(0.0)
            val fat = runCatching { item.fat }.getOrDefault(0.0).let { if (it.isFinite()) it else 0.0 }.coerceAtLeast(0.0)
            CalorieItemEntity(
                id = normalizedId,
                date = date,
                type = type,
                name = normalizedName,
                calories = calories,
                carbs = carbs,
                protein = protein,
                fat = fat,
                time = normalizeTime(runCatching { item.time }.getOrNull()),
                mealCategory = runCatching { item.mealCategory }.getOrNull(),
                imageUrl = runCatching { item.imageUrl }.getOrNull(),
                notes = runCatching { item.notes }.getOrNull(),
                nutritionReferenceAmount = nonNegativeOrNull(runCatching { item.nutritionReferenceAmount }.getOrNull())
                    ?.takeIf { it > 0.0 },
                nutritionActualAmount = nonNegativeOrNull(runCatching { item.nutritionActualAmount }.getOrNull()),
                nutritionAmountUnit = runCatching { item.nutritionAmountUnit }.getOrNull()
                    ?.let { AmountUnit.fromStorage(it).name },
                nutritionReferenceEnergy = nonNegativeOrNull(runCatching { item.nutritionReferenceEnergy }.getOrNull()),
                nutritionEnergyUnit = runCatching { item.nutritionEnergyUnit }.getOrNull()
                    ?.let { EnergyUnit.fromStorage(it).name },
                nutritionReferenceCarbs = nonNegativeOrNull(runCatching { item.nutritionReferenceCarbs }.getOrNull()),
                nutritionReferenceProtein = nonNegativeOrNull(runCatching { item.nutritionReferenceProtein }.getOrNull()),
                nutritionReferenceFat = nonNegativeOrNull(runCatching { item.nutritionReferenceFat }.getOrNull()),
                createdAt = runCatching { item.createdAt }.getOrNull().takeUnless { it.isNullOrBlank() }
                    ?: Date().toString()
            )
        }

        // 周报：旧备份可能缺失非空字段（summaryText/status 等），逐字段兜底而非整条丢弃
        val normalizedSummaries = backupData.weeklySummaries.mapNotNull { summary ->
            val weekStart = normalizeDate(runCatching { summary.weekStartDate }.getOrNull())
                ?: return@mapNotNull null
            val weekEnd = (runCatching { summary.weekEndDate }.getOrNull())?.let(::normalizeDate) ?: weekStart
            WeeklySummaryEntity(
                weekStartDate = weekStart,
                weekEndDate = weekEnd,
                summaryText = (runCatching { summary.summaryText }.getOrNull()) ?: "",
                recommendations = (runCatching { summary.recommendations }.getOrNull()) ?: "",
                dietDays = runCatching { summary.dietDays }.getOrDefault(0).coerceAtLeast(0),
                exerciseDays = runCatching { summary.exerciseDays }.getOrDefault(0).coerceAtLeast(0),
                generatedAt = runCatching { summary.generatedAt }.getOrDefault(System.currentTimeMillis()),
                status = (runCatching { summary.status }.getOrNull())?.takeIf { it.isNotBlank() } ?: "generated"
            )
        }

        val normalizedTemplates = backupData.foodTemplates.mapNotNull { template ->
            val name = runCatching { template.name }.getOrNull()?.trim().takeUnless { it.isNullOrBlank() }
                ?: return@mapNotNull null
            val referenceAmount = runCatching { template.referenceAmount }.getOrDefault(0.0)
            val energyValue = runCatching { template.energyValue }.getOrDefault(0.0)
            if (!referenceAmount.isFinite() || referenceAmount <= 0.0 || !energyValue.isFinite() || energyValue < 0.0) {
                return@mapNotNull null
            }
            template.copy(
                id = runCatching { template.id }.getOrNull().takeUnless { it.isNullOrBlank() }
                    ?: UUID.randomUUID().toString(),
                name = name,
                referenceAmount = referenceAmount,
                amountUnit = AmountUnit.fromStorage(template.amountUnit).name,
                energyValue = energyValue,
                energyUnit = EnergyUnit.fromStorage(template.energyUnit).name,
                carbs = template.carbs.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                protein = template.protein.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                fat = template.fat.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            )
        }

        // 只有条目、没有日记录的日期由 restoreData 以 IGNORE 方式补建，避免默认值覆盖本机已有的体重、饮水和睡眠。
        val finalDailyRecords = normalizedDailyRecords.sortedBy { it.date }

        val normalizedMessages = backupData.aiChatMessages.mapNotNull { message ->
            val role = runCatching { message.role }.getOrNull()
                ?.takeIf { it == "user" || it == "assistant" } ?: return@mapNotNull null
            // 保留原文：去重按原文比较，trim 后会与本机记录对不上而重复插入。
            val content = runCatching { message.content }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val originalWeek = runCatching { message.weekStartDate }.getOrNull()
            val normalizedWeek = originalWeek?.let(::normalizeDate)
            if (originalWeek != null && normalizedWeek == null) return@mapNotNull null
            message.copy(role = role, content = content, weekStartDate = normalizedWeek)
        }

        return backupData.copy(
            dailyRecords = finalDailyRecords,
            calorieItems = normalizedItems,
            weeklySummaries = normalizedSummaries,
            aiChatMessages = normalizedMessages,
            foodTemplates = normalizedTemplates
        )
    }

    private data class BackupPayload(
        val data: BackupData,
        val imageSources: List<Pair<File, String>>
    )

    private fun parseBackupDataSafely(backupJson: String): BackupData {
        if (backupJson.isBlank()) {
            throw IllegalArgumentException("Backup JSON is empty")
        }
        val root = JsonParser.parseString(backupJson)
        if (!root.isJsonObject) {
            throw IllegalArgumentException("Backup JSON root is not object")
        }
        val obj = root.asJsonObject
        require(listOf("userProfile", "dailyRecords", "calorieItems", "aiChatMessages", "weeklySummaries", "foodTemplates").any { obj.has(it) }) { "文件不包含 MeowFit 备份数据" }
        val userProfile = parseUserProfile(obj)
        val dailyRecords = parseDailyRecords(obj)
        val calorieItems = parseCalorieItems(obj, backupJson)
        val weeklySummaries = parseWeeklySummaries(obj)
        val foodTemplates = parseFoodTemplates(obj)
        val version = if (obj.has("version")) requireNotNull(obj.getSafeInt("version")) { "备份版本无效" } else 1
        BackupFormatPolicy.validateVersion(version)
        val timestamp = obj.getSafeLong("timestamp") ?: System.currentTimeMillis()
        val customChatPrompt = obj.getSafeString("customChatPrompt")
        val customImagePrompt = obj.getSafeString("customImagePrompt")
        val customAnalysisPrompt = obj.getSafeString("customAnalysisPrompt")
        val aiChatMessages = parseAiChatMessages(obj)
        return BackupData(
            userProfile = userProfile,
            dailyRecords = dailyRecords,
            calorieItems = calorieItems,
            weeklySummaries = weeklySummaries,
            aiChatMessages = aiChatMessages,
            foodTemplates = foodTemplates,
            customChatPrompt = customChatPrompt,
            customImagePrompt = customImagePrompt,
            customAnalysisPrompt = customAnalysisPrompt,
            version = version,
            timestamp = timestamp
        )
    }

    private fun parseUserProfile(obj: JsonObject): BackupUserProfile? {
        val userElement = obj.get("userProfile") ?: return null
        if (userElement.isJsonNull) return null
        return gson.fromJson(userElement, BackupUserProfile::class.java)
    }

    private fun parseDailyRecords(obj: JsonObject): List<DailyRecordEntity> {
        return parseArray(obj.get("dailyRecords")).mapNotNull { element ->
            require(!element.isJsonNull) { "备份存在空条目" }
            gson.fromJson(element, DailyRecordEntity::class.java)
        }
    }

    private fun parseCalorieItems(obj: JsonObject, source: String): List<CalorieItemEntity> {
        val fingerprint by lazy { UUID.nameUUIDFromBytes(source.toByteArray(Charsets.UTF_8)) }
        return parseArray(obj.get("calorieItems")).mapIndexed { index, element ->
            require(!element.isJsonNull) { "备份存在空条目" }
            val item = gson.fromJson(element, CalorieItemEntity::class.java)
            if (item.id.isNullOrBlank()) item.copy(id = "legacy-$fingerprint-$index",
                name = item.name.orEmpty(), time = item.time.orEmpty(), createdAt = item.createdAt.orEmpty())
            else item
        }
    }

    private fun parseWeeklySummaries(obj: JsonObject): List<WeeklySummaryEntity> {
        return parseArray(obj.get("weeklySummaries")).mapNotNull { element ->
            require(!element.isJsonNull) { "备份存在空条目" }
            gson.fromJson(element, WeeklySummaryEntity::class.java)
        }
    }

    private fun parseAiChatMessages(obj: JsonObject): List<AiChatMessageEntity> {
        return parseArray(obj.get("aiChatMessages")).mapNotNull { element ->
            require(!element.isJsonNull) { "备份存在空条目" }
            gson.fromJson(element, AiChatMessageEntity::class.java)
        }
    }

    private fun parseFoodTemplates(obj: JsonObject): List<FoodTemplateEntity> {
        return parseArray(obj.get("foodTemplates")).mapNotNull { element ->
            require(!element.isJsonNull) { "备份存在空条目" }
            gson.fromJson(element, FoodTemplateEntity::class.java)
        }
    }

    private fun parseArray(element: com.google.gson.JsonElement?): JsonArray {
        if (element == null || element.isJsonNull) return JsonArray()
        require(element.isJsonArray) { "备份列表格式错误" }
        return element.asJsonArray
    }

    private fun JsonObject.getSafeInt(key: String): Int? {
        val value = get(key) ?: return null
        return runCatching { value.asInt }.getOrNull()
    }

    private fun JsonObject.getSafeLong(key: String): Long? {
        val value = get(key) ?: return null
        return runCatching { value.asLong }.getOrNull()
    }

    private fun JsonObject.getSafeString(key: String): String? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asString }.getOrNull()
    }

    private fun isSafeImageEntryName(entryName: String): Boolean {
        if (!entryName.startsWith("images/")) return false
        val relative = entryName.removePrefix("images/")
        if (relative.isBlank() || relative.contains("..") || relative.contains("\\")) return false
        val parts = relative.split('/')
        return when (parts.size) {
            1 -> parts[0].isNotBlank() // v1-v5 flat image entries
            2 -> parts[0] in setOf("records", "chat") && parts[1].isNotBlank()
            else -> false
        }
    }

    private fun safeArchiveFilename(file: File): String =
        file.name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(100).ifBlank { "image.jpg" }

    private suspend fun getBackupPayload(): BackupPayload {
        return withContext(Dispatchers.IO) { database.withTransaction {
            val userProfile = userDao.getUserProfileSync()
            val dailyRecords = recordDao.getAllRecordsSync()
            val calorieItems = recordDao.getAllCalorieItemsSync()
            val mappedImages = mutableListOf<Pair<File, String>>()
            var imageIndex = 0

            val remappedItems = calorieItems.map { item ->
                val path = item.imageUrl
                if (path.isNullOrBlank()) {
                    item
                } else {
                    val file = File(path)
                    if (file.exists() && file.isFile && file.length() in 1..MAX_IMAGE_BYTES) {
                        val entryName = "images/records/${imageIndex}_${safeArchiveFilename(file)}"
                        imageIndex += 1
                        mappedImages += file to entryName
                        item.copy(imageUrl = entryName)
                    } else {
                        item.copy(imageUrl = null)
                    }
                }
            }

            // Include custom app icon in backup if exists
            val customIconFile = IconManager.getCustomIconFile(context)
            if (customIconFile.exists() && customIconFile.isFile && customIconFile.length() in 1..MAX_IMAGE_BYTES) {
                mappedImages += customIconFile to "custom_app_icon.png"
            }

            val aiChatMessages = aiDao.getAllMessagesSync().map { message ->
                val remapped = message.imageUrl
                    ?.split('|')
                    ?.mapNotNull { storedValue ->
                        val file = AppImageStore.fileFromStoredUri(storedValue)
                        if (file?.exists() == true && file.isFile && file.length() in 1..MAX_IMAGE_BYTES) {
                            val entryName = "images/chat/${imageIndex}_${safeArchiveFilename(file)}"
                            imageIndex += 1
                            mappedImages += file to entryName
                            entryName
                        } else {
                            null
                        }
                    }
                    .orEmpty()
                message.copy(imageUrl = remapped.takeIf { it.isNotEmpty() }?.joinToString("|"))
            }

            val weeklySummaries = analysisDao.getAllSummariesSync()
            val foodTemplates = foodTemplateDao.getAllTemplatesSync()

            // Read custom system prompts from SharedPreferences for backup
            val aiPrefs = context.getSharedPreferences("ai_prefs", android.content.Context.MODE_PRIVATE)
            val customChatPrompt = aiPrefs.getString("custom_chat_prompt", null)
            val customImagePrompt = aiPrefs.getString("custom_image_prompt", null)
            val customAnalysisPrompt = aiPrefs.getString("custom_analysis_prompt", null)

            BackupPayload(
                BackupData(
                    userProfile?.let { BackupUserProfile.fromEntity(it) },
                    dailyRecords,
                    remappedItems,
                    weeklySummaries,
                    aiChatMessages = aiChatMessages,
                    foodTemplates = foodTemplates,
                    customChatPrompt = customChatPrompt,
                    customImagePrompt = customImagePrompt,
                    customAnalysisPrompt = customAnalysisPrompt,
                    version = CURRENT_BACKUP_VERSION
                ),
                mappedImages
            )
        } }
    }

    private class LimitedOutputStream(
        private val delegate: OutputStream,
        private val maxBytes: Long
    ) : OutputStream() {
        private var written = 0L

        private fun account(count: Int) {
            written += count
            require(written <= maxBytes) { "备份文件过大" }
        }

        override fun write(value: Int) {
            account(1)
            delegate.write(value)
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            account(length)
            delegate.write(buffer, offset, length)
        }

        override fun flush() = delegate.flush()

        override fun close() = delegate.close()
    }

    private fun writeBackupZip(payload: BackupPayload, output: OutputStream) {
        val jsonBytes = gson.toJson(payload.data).toByteArray(Charsets.UTF_8)
        BackupFormatPolicy.validatePayload(jsonBytes.size.toLong(), payload.imageSources.map { it.first.length() })
        ZipOutputStream(LimitedOutputStream(output, MAX_ARCHIVE_BYTES)).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(jsonBytes)
            zip.closeEntry()

            payload.imageSources.forEach { (file, entryName) ->
                zip.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun createBackupZipTemp(payload: BackupPayload, prefix: String): File {
        val temp = File.createTempFile(prefix, ".zip", backupDir)
        return try {
            FileOutputStream(temp).use { output -> writeBackupZip(payload, output) }
            temp
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }

    private fun replaceFileAtomically(source: File, target: File): Boolean {
        target.parentFile?.mkdirs()
        return runCatching {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        }.recoverCatching {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess
    }

    private fun writeBackupZipAtomically(payload: BackupPayload, target: File, prefix: String): Boolean {
        val temp = createBackupZipTemp(payload, prefix)
        return try {
            replaceFileAtomically(temp, target)
        } finally {
            temp.delete()
        }
    }

    private val backupPrefs get() = context.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE)

    fun isAutoBackupSuspended(): Boolean = backupPrefs.getBoolean(KEY_AUTO_BACKUP_SUSPENDED, false)

    /** 同步写入：清空数据前必须确认暂停标记已落盘，否则不继续清空。 */
    internal fun setAutoBackupSuspended(suspended: Boolean) {
        check(backupPrefs.edit().putBoolean(KEY_AUTO_BACKUP_SUSPENDED, suspended).commit()) { "无法保存自动备份状态" }
    }

    private fun BackupData.contentSummary() = BackupContentSummary(
        recordsWithValues = dailyRecords.count {
            AutoBackupPolicy.recordHasValues(it.weight, it.totalWater, it.sleepDuration, it.medicationTaken)
        },
        items = calorieItems.size,
        chatMessages = aiChatMessages.size,
        weeklySummaries = weeklySummaries.size,
        foodTemplates = foodTemplates.size
    )

    /**
     * 写入本机 auto_backup.zip 并导出到 Download/MeowFit。
     * [userRequested] 为 true 表示用户主动点击备份：可解除清空数据后的暂停，但空数据仍不写入。
     */
    suspend fun performAutoBackup(userRequested: Boolean = false): AutoBackupResult {
        return operationMutex.withLock { withContext(Dispatchers.IO) {
            try {
                val payload = getBackupPayload()
                when (AutoBackupPolicy.decide(payload.data.contentSummary(), isAutoBackupSuspended(), userRequested)) {
                    AutoBackupDecision.SKIP_EMPTY -> return@withContext AutoBackupResult.SKIPPED_EMPTY
                    AutoBackupDecision.SKIP_SUSPENDED -> return@withContext AutoBackupResult.SKIPPED_SUSPENDED
                    AutoBackupDecision.WRITE -> Unit
                }
                val file = File(backupDir, "auto_backup.zip")
                if (!writeBackupZipAtomically(payload, file, "auto_backup_")) {
                    lastError = "无法写入本机备份"
                    return@withContext AutoBackupResult.FAILED
                }
                if (userRequested) setAutoBackupSuspended(false)
                val exported = exportBackupToDownloads(file)
                if (!exported) file.setLastModified(0L) // Keep the local recovery copy but retry export on next launch.
                if (exported) AutoBackupResult.EXPORTED else AutoBackupResult.LOCAL_ONLY
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastError = e.localizedMessage ?: "备份操作失败"
                AutoBackupResult.FAILED
            }
        } }
    }

    private data class OwnedDownload(val uri: Uri, val id: Long, val name: String)

    /** MediaStore 只返回本次安装拥有的条目；重装前留下的同名文件不在其中，也不会被改动。 */
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    private fun findOwnedAutoBackups(resolver: android.content.ContentResolver, relativePath: String): List<OwnedDownload> = runCatching {
        resolver.query(
            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(
                android.provider.MediaStore.MediaColumns._ID,
                android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                android.provider.MediaStore.MediaColumns.RELATIVE_PATH
            ),
            "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("MeowFit_AutoBackup%"), null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
            val pathIndex = cursor.getColumnIndexOrThrow(android.provider.MediaStore.MediaColumns.RELATIVE_PATH)
            buildList {
                while (cursor.moveToNext()) {
                    if (cursor.getString(pathIndex).orEmpty().trimEnd('/') != relativePath.trimEnd('/')) continue
                    val id = cursor.getLong(idIndex)
                    add(OwnedDownload(
                        android.content.ContentUris.withAppendedId(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, id),
                        id, cursor.getString(nameIndex).orEmpty()
                    ))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    fun exportBackupToDownloads(zipFile: File): Boolean {
        return try {
            // Fixed filename so the latest auto-backup is easy to find; the previous one is kept beside it.
            val filename = AUTO_BACKUP_NAME

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relativePath = android.os.Environment.DIRECTORY_DOWNLOADS + "/MeowFit"
                val owned = findOwnedAutoBackups(resolver, relativePath)

                // Staging items left by an interrupted export are never valid backups; remove our own leftovers.
                owned.filter { it.name.startsWith(AUTO_BACKUP_STAGING_PREFIX) }
                    .forEach { runCatching { resolver.delete(it.uri, null, null) } }

                // After a reinstall the original name belongs to the old install, so MediaStore stores ours as
                // "MeowFit_AutoBackup (n).zip". Treat those as our latest copy too; extra owned duplicates are redundant.
                val latestCandidates = owned.filter { it.name == filename || AUTO_BACKUP_RENAMED.matches(it.name) }
                    .sortedByDescending { it.id }
                val existingUri = latestCandidates.firstOrNull()?.uri
                val redundant = latestCandidates.drop(1).map { it.uri }
                val previousCopies = owned.filter { it.name == AUTO_BACKUP_PREVIOUS_NAME }.map { it.uri }

                val stagingName = "$AUTO_BACKUP_STAGING_PREFIX${UUID.randomUUID()}.zip"
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, stagingName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)

                val outputUri = uri ?: return false
                val written = try {
                    resolver.openOutputStream(outputUri, "wt")?.use { os ->
                        zipFile.inputStream().use { input -> input.copyTo(os) }
                    } != null
                } catch (_: Exception) {
                    false
                }
                if (!written) {
                    // Only the new staging item is removed; the previous backup is untouched.
                    runCatching { resolver.delete(outputUri, null, null) }
                    return false
                }
                val finishValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                }
                if (resolver.update(outputUri, finishValues, null, null) <= 0) {
                    runCatching { resolver.delete(outputUri, null, null) }
                    return false
                }

                fun rename(target: Uri, name: String): Boolean = resolver.update(target,
                    android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                    }, null, null) > 0

                // Publish the new latest first. MediaStore can assign a numbered name on collision.
                if (!rename(outputUri, filename)) return false
                if (existingUri != null) {
                    previousCopies.forEach { runCatching { resolver.delete(it, null, null) } }
                    if (!rename(existingUri, AUTO_BACKUP_PREVIOUS_NAME)) return false
                    redundant.forEach { runCatching { resolver.delete(it, null, null) } }
                    runCatching { rename(outputUri, filename) }
                }
                true
            } else {
                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                val appDir = File(downloadsDir, "MeowFit")
                if (!appDir.exists()) appDir.mkdirs()
                val file = File(appDir, filename)
                val staging = File(appDir, ".${filename}.${UUID.randomUUID()}.tmp")
                try {
                    zipFile.inputStream().use { input ->
                        FileOutputStream(staging).use { output -> input.copyTo(output) }
                    }
                    if (file.exists()) {
                        Files.copy(file.toPath(), File(appDir, AUTO_BACKUP_PREVIOUS_NAME).toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                    if (!replaceFileAtomically(staging, file)) return false
                } finally {
                    staging.delete()
                }
                true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.localizedMessage ?: "无法写入下载目录"
            false
        }
    }

    suspend fun performManualBackup(targetUri: Uri): Boolean {
        return operationMutex.withLock { withContext(Dispatchers.IO) {
            try {
                val payload = getBackupPayload()
                val temp = createBackupZipTemp(payload, "manual_backup_")
                try {
                    // The archive is complete before the user-selected target is opened.
                    val outputStream = context.contentResolver.openOutputStream(targetUri, "wt") ?: return@withContext false
                    outputStream.use { output ->
                        temp.inputStream().use { input -> input.copyTo(output) }
                    }
                } finally {
                    temp.delete()
                }
                if (AutoBackupPolicy.hasUserData(payload.data.contentSummary())) setAutoBackupSuspended(false)
                true
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastError = e.localizedMessage ?: "备份操作失败"
                false
            }
        } }
    }

    private data class RestoreReplacement(
        val target: File,
        val previous: File?
    )

    private inner class CommittedRestoreFiles(
        private val replacements: List<RestoreReplacement>,
        private val tmpDirs: List<File>
    ) {
        fun finalizeCommit() {
            replacements.forEach { replacement -> runCatching { replacement.previous?.delete() } }
            tmpDirs.forEach { runCatching { it.deleteRecursively() } }
        }

        fun rollback() {
            replacements.asReversed().forEach { replacement ->
                runCatching {
                    replacement.target.delete()
                    replacement.previous?.let { previous ->
                        check(replaceFileAtomically(previous, replacement.target)) {
                            "无法回滚恢复文件：${replacement.target.name}"
                        }
                    }
                }.onFailure { it.printStackTrace() }
            }
            tmpDirs.forEach { runCatching { it.deleteRecursively() } }
        }
    }

    /** 图片先写入临时目录；正式替换时保留旧文件，以便数据库事务失败后回滚。 */
    private inner class PendingRestoreFiles(
        val moves: List<Pair<File, File>>, // 临时文件 -> 正式文件
        val tmpDirs: List<File>
    ) {
        fun commit(): CommittedRestoreFiles {
            val committed = mutableListOf<RestoreReplacement>()
            try {
                moves.forEach { (tmp, target) ->
                    check(tmp.exists() && tmp.isFile) { "恢复临时文件不存在：${tmp.name}" }
                    target.parentFile?.mkdirs()

                    val previous = if (target.exists()) {
                        File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.restore_previous").also { backup ->
                            check(replaceFileAtomically(target, backup)) {
                                "无法暂存旧文件：${target.name}"
                            }
                        }
                    } else {
                        null
                    }

                    if (!replaceFileAtomically(tmp, target)) {
                        previous?.let { replaceFileAtomically(it, target) }
                        error("无法提交恢复文件：${target.name}")
                    }
                    committed += RestoreReplacement(target, previous)
                }
                return CommittedRestoreFiles(committed, tmpDirs)
            } catch (error: Exception) {
                CommittedRestoreFiles(committed, tmpDirs).rollback()
                throw error
            }
        }

        /** 事务失败时调用：删除临时目录，避免孤儿文件。 */
        fun cleanup() {
            tmpDirs.forEach { it.deleteRecursively() }
        }
    }

    private data class RestoredBackup(
        val data: BackupData,
        val pendingFiles: PendingRestoreFiles
    )

    suspend fun restoreFromUri(uri: Uri): Boolean {
        return operationMutex.withLock { withContext(Dispatchers.IO) {
            var pendingRestoreFiles: PendingRestoreFiles? = null
            var committedRestoreFiles: CommittedRestoreFiles? = null
            var archive: File? = null
            try {
                // 恢复前留一份当前状态；即使这一步失败，数据库事务仍会保护原数据。
                try {
                    writeBackupZipAtomically(
                        getBackupPayload(),
                        File(backupDir, "recovery_before_restore.zip"),
                        "recovery_before_restore_"
                    )
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    // Continue: restore itself remains transactional.
                }

                // 输入先落到临时文件，按条目流式解压，避免整包与全部图片同时驻留内存。
                val input = File.createTempFile("restore_input_", ".tmp", backupDir).also { archive = it }
                val inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext false
                inputStream.use { source ->
                    FileOutputStream(input).use { target -> copyLimited(source, target, MAX_ARCHIVE_BYTES, "备份压缩包过大") }
                }
                val restored = if (BackupFormatPolicy.isZip(readHeader(input))) readBackupDataFromZip(input)
                    else {
                        require(input.length() <= MAX_JSON_BYTES) { "备份 JSON 超过 10 MiB" }
                        RestoredBackup(sanitizeBackupData(parseBackupDataSafely(BackupFormatPolicy.decodeJson(input.readBytes()))).let { legacy ->
                            legacy.copy(calorieItems = legacy.calorieItems.map { it.copy(imageUrl = null) },
                                aiChatMessages = legacy.aiChatMessages.map { it.copy(imageUrl = null) })
                        }, PendingRestoreFiles(emptyList(), emptyList()))
                    }
                pendingRestoreFiles = restored.pendingFiles
                val restoredTargets = restored.pendingFiles.moves.map { it.second }
                withContext(NonCancellable) {
                    committedRestoreFiles = pendingRestoreFiles!!.commit()
                    pendingRestoreFiles = null
                    val replacedImages = restoreData(restored.data)
                    committedRestoreFiles!!.finalizeCommit()
                    committedRestoreFiles = null
                    setAutoBackupSuspended(false)
                    removeUnreferencedImages(restoredTargets, replacedImages)
                }
                true
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "恢复失败"
                committedRestoreFiles?.rollback()
                pendingRestoreFiles?.cleanup()
                if (e is CancellationException) throw e
                false
            } finally {
                archive?.delete()
            }
        } }
    }

    private object DiscardOutputStream : OutputStream() {
        override fun write(value: Int) = Unit
        override fun write(buffer: ByteArray, offset: Int, length: Int) = Unit
    }

    private fun readHeader(file: File): ByteArray =
        FileInputStream(file).use { input -> ByteArray(4).let { header -> header.copyOf(maxOf(0, input.read(header))) } }

    private fun copyLimited(input: InputStream, output: OutputStream, maxBytes: Long, message: String): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { message }
            output.write(buffer, 0, count)
        }
        return total
    }

    private fun readZipEntryLimited(zip: ZipInputStream, maxBytes: Long): ByteArray =
        ByteArrayOutputStream().also { copyLimited(zip, it, maxBytes, "备份条目过大") }.toByteArray()

    private fun writeZipEntryLimited(zip: ZipInputStream, target: File, maxBytes: Long): Long =
        FileOutputStream(target).use { copyLimited(zip, it, maxBytes, "备份条目过大") }

    private fun readBackupDataFromZip(archive: File): RestoredBackup {
        val imageDir = ImageStorageUtils.getImageDir(context)
        val chatDir = AppImageStore.chatDirectory(context)
        val iconFile = IconManager.getCustomIconFile(context)

        // 文件先写入同一存储分区的临时目录，DB 事务成功前不覆盖正式文件
        val restoreId = "restore_${UUID.randomUUID()}"
        val imageTmpDir = File(imageDir, restoreId)
        val chatTmpDir = File(chatDir, restoreId)
        val iconTmpDir = File(iconFile.parentFile ?: context.filesDir, restoreId)
        val entryDir = File(backupDir, "${restoreId}_entries")
        val tmpDirs = listOf(imageTmpDir, chatTmpDir, iconTmpDir, entryDir)
        tmpDirs.forEach { check(it.mkdirs()) { "无法创建恢复临时目录" } }
        try {
        var backupJson = ""
        var stagedIcon: File? = null
        val stagedImages = linkedMapOf<String, File>()
        var totalExtracted = 0L
        val entryNames = mutableSetOf<String>()

        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    require(entryNames.add(entry.name)) { "备份中存在重复文件" }
                    if (entry.name == "backup.json") {
                        val bytes = readZipEntryLimited(zip, MAX_JSON_BYTES)
                        backupJson = bytes.toString(Charsets.UTF_8)
                        totalExtracted += bytes.size
                    } else if (entry.name == "custom_app_icon.png") {
                        val staged = File(entryDir, "icon.png")
                        totalExtracted += writeZipEntryLimited(zip, staged, MAX_IMAGE_BYTES)
                        stagedIcon = staged
                    } else if (isSafeImageEntryName(entry.name)) {
                        val staged = File(entryDir, "entry_${stagedImages.size}")
                        totalExtracted += writeZipEntryLimited(zip, staged, MAX_IMAGE_BYTES)
                        stagedImages[entry.name] = staged
                    } else {
                        totalExtracted += copyLimited(zip, DiscardOutputStream, MAX_ARCHIVE_BYTES - totalExtracted, "备份解压内容过大")
                    }
                    require(totalExtracted <= MAX_ARCHIVE_BYTES) { "备份解压内容过大" }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val parsed = sanitizeBackupData(parseBackupDataSafely(backupJson))
        val moves = mutableListOf<Pair<File, File>>()
        val restoredPaths = mutableMapOf<String, String>()

        // 把暂存条目移入临时目录，返回正式位置的绝对路径（存库用），并登记待移动映射
        fun restoreEntry(entryName: String, targetDir: File, tmpDir: File): String? {
            restoredPaths[entryName]?.let { return it }
            val source = stagedImages[entryName] ?: error("备份缺少图片：$entryName")
            val filename = "${UUID.randomUUID()}_${entryName.substringAfterLast('/')}"
            val tmpTarget = File(tmpDir, filename)
            val target = File(targetDir, filename)
            val canonicalTmp = tmpDir.canonicalPath + File.separator
            require(tmpTarget.canonicalPath.startsWith(canonicalTmp)) { "非法图片路径" }
            val canonicalParent = targetDir.canonicalPath + File.separator
            require(target.canonicalPath.startsWith(canonicalParent)) { "非法图片路径" }
            Files.move(source.toPath(), tmpTarget.toPath())
            moves += tmpTarget to target
            return target.absolutePath.also { restoredPaths[entryName] = it }
        }

        val restoredItems = parsed.calorieItems.map { item ->
            val p = item.imageUrl
            if (!p.isNullOrBlank() && p.startsWith("images/")) {
                item.copy(imageUrl = restoreEntry(p, imageDir, imageTmpDir))
            } else if (!p.isNullOrBlank()) {
                // Absolute paths from another installation are not portable or trustworthy.
                item.copy(imageUrl = null)
            } else {
                item
            }
        }

        val restoredMessages = parsed.aiChatMessages.map { message ->
            val restoredUrls = message.imageUrl
                ?.split('|')
                ?.mapNotNull { entryName ->
                    if (entryName.startsWith("images/chat/")) {
                        restoreEntry(entryName, chatDir, chatTmpDir)?.let { Uri.fromFile(File(it)).toString() }
                    } else {
                        null
                    }
                }
                .orEmpty()
            message.copy(imageUrl = restoredUrls.takeIf { it.isNotEmpty() }?.joinToString("|"))
        }

        stagedIcon?.let { staged ->
            val tmpIcon = File(iconTmpDir, iconFile.name)
            Files.move(staged.toPath(), tmpIcon.toPath())
            moves += tmpIcon to iconFile
        }
        return RestoredBackup(
            parsed.copy(calorieItems = restoredItems, aiChatMessages = restoredMessages),
            PendingRestoreFiles(moves, tmpDirs)
        )
        } catch (error: Exception) {
            tmpDirs.forEach { it.deleteRecursively() }
            throw error
        }
    }

    /** 返回被同 ID 条目替换下来的本机旧图片路径，由调用方在提交后确认无人引用再删除。 */
    private suspend fun restoreData(backupData: BackupData): List<String> {
        val sanitized = sanitizeBackupData(backupData)
        val replacedImages = mutableListOf<String>()
        database.withTransaction {
            sanitized.userProfile?.let { profile ->
                recordDao.freezeLegacyMedicationSnapshots(MedicationPolicy.encode(userDao.getUserProfileSync()?.medicationCatalog().orEmpty()))
                userDao.insertUserProfile(profile.toEntity(userDao.getUserProfileSync()))
            }

            sanitized.dailyRecords.forEach { record ->
                val existing = recordDao.getDailyRecordSync(record.date)
                if (existing == null) {
                    recordDao.insertDailyRecord(record)
                } else {
                    // 不 REPLACE 父表：SQLite REPLACE 会触发级联删除，导致现有条目消失。
                    recordDao.updateWeightValue(record.date, record.weight)
                    recordDao.updateWaterValue(record.date, record.totalWater)
                    recordDao.updateSleepValue(record.date, record.sleepDuration)
                    recordDao.updateMedicationState(record.date, record.medicationTaken, record.medicationSnapshot)
                }
            }

            if (sanitized.calorieItems.isNotEmpty()) {
                val affectedDates = sanitized.calorieItems.mapTo(mutableSetOf()) { it.date }
                val merged = sanitized.calorieItems.map { incoming ->
                    val existing = recordDao.getItemById(incoming.id)
                    existing?.date?.let(affectedDates::add)
                    val existingImage = existing?.imageUrl?.takeIf { it.isNotBlank() }
                    when {
                        existingImage == null -> incoming
                        // 备份里没有图片（旧 JSON 或导出时图片缺失）时保留本机仍存在的图片。
                        incoming.imageUrl.isNullOrBlank() ->
                            if (File(existingImage).isFile) incoming.copy(imageUrl = existingImage) else incoming
                        incoming.imageUrl != existingImage -> incoming.also { replacedImages += existingImage }
                        else -> incoming
                    }
                }
                // 只有条目的日期以 IGNORE 补建日记录，已有日期的体重、饮水、睡眠保持不变。
                val snapshot = MedicationPolicy.encode(userDao.getUserProfileSync()?.medicationCatalog().orEmpty())
                affectedDates.forEach { date ->
                    recordDao.insertDailyRecord(DailyRecordEntity(date = date, medicationSnapshot = snapshot))
                }
                recordDao.insertCalorieItems(merged)
                recalculateDates(affectedDates)
            }
            if (sanitized.weeklySummaries.isNotEmpty()) analysisDao.insertSummaries(sanitized.weeklySummaries)
            sanitized.aiChatMessages.forEach { message ->
                // 幂等恢复：在同一对话范围内按 timestamp+role+原文判重，避免重复恢复时聊天记录翻倍
                if (!aiDao.messageExistsInScope(message.weekStartDate, message.timestamp, message.role, message.content)) {
                    aiDao.insertMessage(message.copy(id = 0))
                }
            }
            if (sanitized.foodTemplates.isNotEmpty()) foodTemplateDao.upsertTemplates(sanitized.foodTemplates)
        }

        val aiPrefs = context.getSharedPreferences("ai_prefs", android.content.Context.MODE_PRIVATE)
        val editor = aiPrefs.edit()
        mapOf("custom_chat_prompt" to sanitized.customChatPrompt,
            "custom_image_prompt" to sanitized.customImagePrompt,
            "custom_analysis_prompt" to sanitized.customAnalysisPrompt).forEach { (key, value) ->
            if (value != null) editor.putString(key, value)
            else if (sanitized.version >= 6) editor.remove(key)
        }
        editor.apply()
        return replacedImages
    }

    private suspend fun recalculateDates(dates: Set<String>) {
        dates.forEach { date -> recordDao.updateTotals(date, DailyTotals.from(recordDao.getItemsForDateSync(date))) }
    }

    /**
     * 合并恢复后清理没有任何记录引用的图片：被判为重复而未插入的对话所带的新图片，
     * 以及同 ID 条目换成恢复副本后留下的本机旧图。自定义图标等其他文件不处理。
     */
    private suspend fun removeUnreferencedImages(restoredTargets: List<File>, replacedImages: List<String>) {
        runCatching {
            val imageDir = ImageStorageUtils.getImageDir(context)
            val chatDir = AppImageStore.chatDirectory(context)
            restoredTargets.forEach { target ->
                val referenced = when {
                    AppImageStore.isChildOf(target, imageDir) -> recordDao.countItemsWithImage(target.absolutePath) > 0
                    AppImageStore.isChildOf(target, chatDir) ->
                        aiDao.countMessagesReferencingImage(Uri.fromFile(target).toString()) > 0
                    else -> true
                }
                if (!referenced) target.delete()
            }
            replacedImages.distinct().forEach { path ->
                if (recordDao.countItemsWithImage(path) == 0) ImageStorageUtils.deleteRecordImage(context, path)
            }
        }.onFailure { it.printStackTrace() }
    }

    fun getAutoBackupTime(): Long {
        val file = File(backupDir, "auto_backup.zip")
        return if (file.exists()) file.lastModified() else 0L
    }

    private fun clearDirectoryContents(directory: File): Boolean {
        if (!directory.exists()) return true
        val children = directory.listFiles() ?: return true
        var success = true
        children.forEach { child ->
            val deleted = if (child.isDirectory) child.deleteRecursively() else child.delete()
            if (!deleted) {
                success = false
            }
        }
        return success
    }

    suspend fun clearAllDataAndCache(): Boolean {
        return operationMutex.withLock { withContext(Dispatchers.IO) {
            // 清空后暂停自动备份，避免空数据覆盖下载目录中的旧备份；恢复成功或用户主动备份后解除。
            setAutoBackupSuspended(true)
            database.clearAllTables()
            val chatCleared = clearDirectoryContents(AppImageStore.chatDirectory(context))
            val imageDir = ImageStorageUtils.getImageDir(context)
            val cacheDir = context.cacheDir
            val externalCacheDir = context.externalCacheDir
            val backupCleared = clearDirectoryContents(backupDir)
            val imageCleared = clearDirectoryContents(imageDir)
            val cacheCleared = clearDirectoryContents(cacheDir)
            val externalCacheCleared = externalCacheDir?.let { clearDirectoryContents(it) } ?: true
            backupCleared && imageCleared && chatCleared && cacheCleared && externalCacheCleared
        } }
    }
}

package com.example.calorietracker.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.calorietracker.data.CalorieItemEntity
import com.example.calorietracker.data.CalorieRepository
import com.example.calorietracker.data.DailyRecordEntity
import com.example.calorietracker.data.FoodTemplateEntity
import com.example.calorietracker.data.RecordItemDraft
import com.example.calorietracker.data.UserProfileEntity
import com.example.calorietracker.data.medicationPresentation
import com.example.calorietracker.util.CalorieUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

import com.example.calorietracker.data.update.UpdateManager
import com.example.calorietracker.data.update.UpdateStatus
import com.example.calorietracker.data.update.ReleaseInfo

// Medication reminder state
data class MedicationReminderState(
    val show: Boolean = false,
    val medicationNames: List<String> = emptyList(),
    val date: String = "",
    val medicationIds: Set<String> = emptySet()
)

class MainViewModel(private val repository: CalorieRepository) : ViewModel() {

    private val errorEvents = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val errors = errorEvents.receiveAsFlow()
    private val writeErrorHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, error ->
        errorEvents.trySend(error.localizedMessage ?: "操作失败，请重试")
    }
    private val updateManager = UpdateManager()
    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    // Auto-update on startup
    private val _autoUpdateRelease = MutableStateFlow<ReleaseInfo?>(null)
    val autoUpdateRelease: StateFlow<ReleaseInfo?> = _autoUpdateRelease.asStateFlow()

    // Medication reminder
    private val _medicationReminder = MutableStateFlow(MedicationReminderState())
    val medicationReminder: StateFlow<MedicationReminderState> = _medicationReminder.asStateFlow()

    // Scroll offset for status bar blur effect (0f = not scrolled, 1f = fully scrolled)
    private val _scrollBlurAmount = MutableStateFlow(0f)
    val scrollBlurAmount: StateFlow<Float> = _scrollBlurAmount.asStateFlow()

    fun updateScrollBlur(amount: Float) {
        _scrollBlurAmount.value = amount.coerceIn(0f, 1f)
    }

    private val _selectedDate = MutableStateFlow(CalorieUtils.getTodayString())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    val userProfile: StateFlow<UserProfileEntity?> = repository.userProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Becomes true once the first profile value (null or not) arrives from DB,
    // so UI can avoid flashing the setup screen on cold start.
    val isProfileLoaded: StateFlow<Boolean> = repository.userProfile
        .map { true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val dailyRecord: StateFlow<DailyRecordEntity?> = _selectedDate
        .flatMapLatest { date -> repository.getDailyRecord(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val dailyItems: StateFlow<List<CalorieItemEntity>> = _selectedDate
        .flatMapLatest { date -> repository.getItemsForDate(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRecords: StateFlow<List<DailyRecordEntity>> = repository.getAllRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCalorieItems: StateFlow<List<CalorieItemEntity>> = repository.getAllCalorieItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val foodTemplates: StateFlow<List<FoodTemplateEntity>> = repository.getAllFoodTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setDate(date: String) {
        _selectedDate.value = date
    }

    suspend fun saveProfile(profile: UserProfileEntity): Result<Unit> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            try {
                repository.saveUserProfile(profile)
                Result.success(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }
        }

    fun addRecordItem(
        type: String, 
        name: String, 
        calories: Double, 
        carbs: Double = 0.0, 
        protein: Double = 0.0, 
        fat: Double = 0.0, 
        time: String = "", 
        mealCategory: String? = null,
        notes: String? = null, 
        imageUrl: String? = null,
        targetDate: String? = null
    ) {
        addRecordItems(
            drafts = listOf(
                RecordItemDraft(
                    type = type,
                    name = name,
                    calories = calories,
                    carbs = carbs,
                    protein = protein,
                    fat = fat,
                    time = time,
                    mealCategory = mealCategory,
                    notes = notes,
                    imageUrl = imageUrl
                )
            ),
            targetDate = targetDate
        )
    }

    fun addRecordItems(drafts: List<RecordItemDraft>, targetDate: String? = null) {
        if (drafts.isEmpty()) return
        viewModelScope.launch(writeErrorHandler) {
            saveRecordItems(drafts, targetDate).getOrThrow()
        }
    }

    suspend fun saveRecordItems(
        drafts: List<RecordItemDraft>,
        targetDate: String? = null
    ): Result<Unit> {
        if (drafts.isEmpty()) return Result.success(Unit)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { try {
            val date = targetDate ?: _selectedDate.value
            repository.addRecordItems(buildRecordItems(drafts, date))
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        } }
    }

    private fun buildRecordItems(drafts: List<RecordItemDraft>, date: String): List<CalorieItemEntity> {
        val nowTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date())
        val createdAt = java.time.Instant.now().toString()
        return drafts.map { draft ->
            CalorieItemEntity(
                id = CalorieUtils.generateId(),
                date = date,
                type = draft.type,
                name = draft.name,
                calories = draft.calories,
                carbs = draft.carbs,
                protein = draft.protein,
                fat = draft.fat,
                time = draft.time.ifEmpty { nowTime },
                mealCategory = draft.mealCategory,
                imageUrl = draft.imageUrl,
                notes = draft.notes,
                nutritionReferenceAmount = draft.nutritionReferenceAmount,
                nutritionActualAmount = draft.nutritionActualAmount,
                nutritionAmountUnit = draft.nutritionAmountUnit,
                nutritionReferenceEnergy = draft.nutritionReferenceEnergy,
                nutritionEnergyUnit = draft.nutritionEnergyUnit,
                nutritionReferenceCarbs = draft.nutritionReferenceCarbs,
                nutritionReferenceProtein = draft.nutritionReferenceProtein,
                nutritionReferenceFat = draft.nutritionReferenceFat,
                createdAt = createdAt
            )
        }
    }

    fun saveFoodTemplate(template: FoodTemplateEntity) {
        viewModelScope.launch(writeErrorHandler) { repository.saveFoodTemplate(template) }
    }

    fun deleteFoodTemplate(template: FoodTemplateEntity) {
        viewModelScope.launch(writeErrorHandler) { repository.deleteFoodTemplate(template) }
    }

    suspend fun updateRecordItem(item: CalorieItemEntity): Result<Unit> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            try { repository.updateItem(item); Result.success(Unit) }
            catch (error: Exception) { Result.failure(error) }
        }

    fun deleteItem(item: CalorieItemEntity) {
        viewModelScope.launch(writeErrorHandler) {
            repository.deleteItem(item)
        }
    }

    fun updateWeight(weight: Float, targetDate: String? = null) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateWeight(targetDate ?: _selectedDate.value, weight)
        }
    }

    fun updateExcludedExercises(exercises: String) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateExcludedExercises(exercises)
        }
    }

    fun updateShowMacros(show: Boolean) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateShowMacros(show)
        }
    }

    fun updateSleepGoal(value: Float) {
        viewModelScope.launch(writeErrorHandler) { repository.updateSleepGoal(value) }
    }

    fun updateTodayThemeIndex(index: Int) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateTodayThemeIndex(index)
        }
    }

    fun updateWeekStartDay(weekStartDay: Int) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateWeekStartDay(weekStartDay)
        }
    }

    fun updateWater(amount: Int, targetDate: String? = null) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateWater(targetDate ?: _selectedDate.value, amount)
        }
    }

    fun updateSleep(duration: Int, targetDate: String? = null) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateSleep(targetDate ?: _selectedDate.value, duration)
        }
    }

    fun updateMedicationEnabled(enabled: Boolean) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateMedicationEnabled(enabled)
        }
    }

    fun updateMedications(medications: String, medicationTimes: String = "") {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateMedications(medications, medicationTimes)
        }
    }

    fun updateMedicationTaken(date: String, taken: String) {
        viewModelScope.launch(writeErrorHandler) {
            repository.updateMedicationTaken(date, taken)
        }
    }

    fun checkForUpdate(currentVersion: String) {
        viewModelScope.launch(writeErrorHandler) {
            _updateStatus.value = UpdateStatus.Checking
            _updateStatus.value = updateManager.checkForUpdate(currentVersion)
        }
    }
    
    fun resetUpdateStatus() {
        _updateStatus.value = UpdateStatus.Idle
    }

    fun checkMedicationReminder() {
        viewModelScope.launch(writeErrorHandler) {
            try {
                val profile = repository.userProfile.first() ?: return@launch
                if (!profile.medicationEnabled || profile.medications.isBlank()) return@launch
                
                val meds = profile.medications.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val times = profile.medicationTimes.split(",").map { it.trim() }
                
                val today = CalorieUtils.getTodayString()
                val record = repository.getDailyRecord(today).first()
                val medicationState = medicationPresentation(profile, record, today)
                val taken = medicationState.taken.map { if (it) "1" else "0" }
                
                val now = java.util.Calendar.getInstance()
                val currentHour = now.get(java.util.Calendar.HOUR_OF_DAY)
                val currentMinute = now.get(java.util.Calendar.MINUTE)
                val currentTimeMinutes = currentHour * 60 + currentMinute
                
                val overdueNames = mutableListOf<String>()
                val overdueIndices = mutableListOf<Int>()
                
                for (i in meds.indices) {
                    val timeStr = times.getOrElse(i) { "" }
                    if (timeStr.isBlank()) continue
                    val parts = timeStr.split(":")
                    if (parts.size != 2) continue
                    val medHour = parts[0].toIntOrNull() ?: continue
                    val medMinute = parts[1].toIntOrNull() ?: continue
                    val medTimeMinutes = medHour * 60 + medMinute
                    
                    val isTaken = taken.getOrElse(i) { "0" } == "1"
                    
                    if (currentTimeMinutes >= medTimeMinutes && !isTaken) {
                        overdueNames.add(meds[i])
                        overdueIndices.add(i)
                    }
                }
                
                if (overdueNames.isNotEmpty()) {
                    _medicationReminder.value = MedicationReminderState(
                        show = true,
                        medicationNames = overdueNames,
                        date = today,
                        medicationIds = overdueIndices.map { medicationState.medicines[it].id }.toSet()
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                errorEvents.trySend(error.localizedMessage ?: "服药记录操作失败")
            }
        }
    }

    fun dismissMedicationReminder() {
        _medicationReminder.value = MedicationReminderState()
    }

    fun markMedicationsTaken() {
        val reminder = _medicationReminder.value
        if (reminder.date.isBlank()) return
        val reminderIds = reminder.medicationIds
        viewModelScope.launch(writeErrorHandler) {
            try {
                repository.markMedicationsTaken(reminder.date, reminderIds)
                _medicationReminder.value = MedicationReminderState()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                errorEvents.trySend(error.localizedMessage ?: "服药记录操作失败")
            }
        }
    }

    fun checkAutoUpdate(context: Context, currentVersion: String) {
        viewModelScope.launch(writeErrorHandler) {
            try {
                val prefs = context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
                val lastDismissed = prefs.getString("last_dismissed_version", "") ?: ""
                
                val status = updateManager.checkForUpdate(currentVersion)
                if (status is UpdateStatus.UpdateAvailable) {
                    val remoteVersion = status.release.tagName.removePrefix("v")
                    if (remoteVersion != lastDismissed) {
                        _autoUpdateRelease.value = status.release
                    }
                }
            } catch (_: Exception) {
                // Silently fail on auto-check - don't bother user
            }
        }
    }

    fun dismissAutoUpdate(context: Context) {
        val release = _autoUpdateRelease.value ?: return
        val version = release.tagName.removePrefix("v")
        context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("last_dismissed_version", version)
            .apply()
        _autoUpdateRelease.value = null
    }

    fun openUpdateInBrowser(context: Context) {
        val release = _autoUpdateRelease.value ?: return
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(release.htmlUrl))
        context.startActivity(intent)
        // Also dismiss this version
        dismissAutoUpdate(context)
    }
}

class MainViewModelFactory(private val repository: CalorieRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

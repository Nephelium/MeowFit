package com.example.calorietracker.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.calorietracker.CalorieTrackerApp
import com.example.calorietracker.data.AiChatMessageEntity
import com.example.calorietracker.data.ai.*
import com.example.calorietracker.domain.RequestGeneration
import com.example.calorietracker.domain.WeeklyChatDelivery
import com.example.calorietracker.domain.WeeklyChatTurn
import com.example.calorietracker.ui.screens.ChatMessage
import com.example.calorietracker.ui.screens.EntryItem
import com.example.calorietracker.util.AppImageStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class AiUiState {
    object Idle : AiUiState()
    object Loading : AiUiState()
    data class Success(val items: List<AiResponseItem>, val summary: String? = null) : AiUiState()
    data class Error(val message: String) : AiUiState()
}

class AiViewModel internal constructor(
    application: Application,
    private val aiService: AiService,
    private val repository: com.example.calorietracker.data.CalorieRepository
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, AiService(application), (application as CalorieTrackerApp).repository)
    private val session = RequestGeneration()
    private val messageMutex = Mutex()
    private var chatJob: Job? = null
    private var photoJob: Job? = null
    private var clearJob: Job? = null
    private val weeklyChats = mutableMapOf<String, WeeklyChatDelivery>()

    fun weeklyChat(week: String): WeeklyChatDelivery = weeklyChats.getOrPut(week) {
        WeeklyChatDelivery(
            scope = viewModelScope,
            load = { repository.getAiMessagesByWeek(week).first().map {
                WeeklyChatTurn(it.role, it.content, it.timestamp, it.id.toString(), it.imageUrl)
            } },
            save = { repository.saveWeeklyChatMessage(AiChatMessageEntity(
                role = it.role, content = it.content, timestamp = it.timestamp, weekStartDate = week, imageUrl = it.imageUrl
            )) },
            request = { context, history, weight ->
                aiService.sendPlainChat(listOf(mapOf("role" to "system", "content" to context)) +
                    history.map { mapOf("role" to it.role, "content" to it.content) }, weight)
            },
            checkConfiguration = { check(aiService.getConfig().apiKey.isNotBlank()) { "请先在设置中配置 AI API Key" } }
        )
    }

    suspend fun clearWeeklyChat(week: String) {
        weeklyChats.remove(week)?.close()
        repository.clearAiMessagesByWeek(week)
    }
    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState = _uiState.asStateFlow()
    private val _photoUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val photoUiState = _photoUiState.asStateFlow()
    private val _chatItemsFlow = MutableStateFlow<List<EntryItem>>(emptyList())
    val chatItemsFlow = _chatItemsFlow.asStateFlow()
    private val _photoItemsFlow = MutableStateFlow<List<EntryItem>>(emptyList())
    val photoItemsFlow = _photoItemsFlow.asStateFlow()

    val config = aiService.observeConfig().stateIn(viewModelScope, SharingStarted.Eagerly, aiService.getConfig())
    val chatMessages = repository.getAllAiMessages()
        .map { list -> list.map { ChatMessage(id = it.id.toString(), role = it.role, content = it.content, imageUrl = it.imageUrl) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateConfig(apiKey: String, provider: String, baseUrl: String, modelName: String, maxContext: Int, customChatPrompt: String? = null, customImagePrompt: String? = null, customAnalysisPrompt: String? = null) {
        val current = aiService.getConfig()
        aiService.saveConfig(AiConfig(apiKey, provider, baseUrl, modelName, maxContext,
            customChatPrompt ?: current.customChatPrompt,
            customImagePrompt ?: current.customImagePrompt,
            customAnalysisPrompt ?: current.customAnalysisPrompt))
    }

    suspend fun testConnection(apiKey: String, baseUrl: String, modelName: String): Boolean =
        aiService.testConnection(aiService.getConfig().copy(apiKey = apiKey, baseUrl = baseUrl, modelName = modelName))

    private fun AiResponse.toEntries() = items.map { EntryItem(type = it.type, name = it.name,
        calories = it.calories, carbs = it.carbs, protein = it.protein, fat = it.fat,
        time = it.time.orEmpty(), notes = it.notes.orEmpty()) }

    private fun errorState(error: Exception) = AiUiState.Error(
        if (error.message?.contains("429") == true) "AI 服务繁忙，请稍后重试"
        else error.localizedMessage ?: "请求失败，请重试")

    private fun launchPhoto(userWeight: Float, notes: String?, decode: suspend () -> List<Bitmap>) {
        if (photoJob?.isActive == true) return
        _photoUiState.value = AiUiState.Loading
        photoJob = viewModelScope.launch {
            try {
                val bitmaps = decode()
                require(bitmaps.isNotEmpty()) { "无法读取所选图片" }
                val response = aiService.analyzeImage(bitmaps, userWeight, notes)
                ensureActive()
                _photoItemsFlow.update { it + response.toEntries() }
                _photoUiState.value = AiUiState.Success(response.items, response.summary)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _photoUiState.value = errorState(error)
            } finally {
                if (_photoUiState.value is AiUiState.Loading) _photoUiState.value = AiUiState.Idle
            }
        }
    }

    fun analyzeImage(bitmaps: List<Bitmap>, userWeight: Float, notes: String? = null) = launchPhoto(userWeight, notes) { bitmaps }
    fun analyzeImageUris(imageUris: List<Uri>, userWeight: Float, notes: String? = null) = launchPhoto(userWeight, notes) {
        AppImageStore.decodeForAi(getApplication(), imageUris)
    }

    private fun launchChat(text: String, userWeight: Float, hasImages: Boolean, decode: suspend () -> List<Bitmap>) {
        if (_uiState.value is AiUiState.Loading || chatJob?.isActive == true) return
        val token = session.current()
        _uiState.value = AiUiState.Loading
        chatJob = viewModelScope.launch {
            val savedImages = mutableListOf<String>()
            var userMessageSaved = false
            try {
                val bitmaps = decode()
                require(!hasImages || bitmaps.isNotEmpty()) { "无法读取所选图片" }
                for (bitmap in bitmaps) {
                    savedImages += AppImageStore.saveChatBitmap(getApplication(), bitmap)
                        ?: error("图片保存失败，请检查剩余空间")
                }
                val history = messageMutex.withLock {
                    ensureActive()
                    check(session.accepts(token)) { "对话已清空" }
                    val previous = repository.getGlobalAiMessagesSync().map {
                        ChatMessage(id = it.id.toString(), role = it.role, content = it.content, imageUrl = it.imageUrl)
                    }
                    repository.addAiMessage(AiChatMessageEntity(role = "user",
                        content = (text + if (hasImages) " [图片]" else "").trim(),
                        imageUrl = savedImages.takeIf { it.isNotEmpty() }?.joinToString("|")))
                    userMessageSaved = true
                    previous
                }
                val response = aiService.sendMessageWithImage(text, bitmaps, userWeight, history)
                messageMutex.withLock {
                    ensureActive()
                    if (!session.accepts(token)) return@withLock
                    repository.addAiMessage(AiChatMessageEntity(role = "assistant", content = response.summary ?: "已识别 ${response.items.size} 条记录。"))
                    ensureActive()
                    if (session.accepts(token)) {
                        _chatItemsFlow.update { it + response.toEntries() }
                        _uiState.value = AiUiState.Success(response.items, response.summary)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (session.accepts(token)) _uiState.value = errorState(error)
            } finally {
                if (!userMessageSaved) withContext(NonCancellable) { AppImageStore.deleteChatImages(getApplication(), savedImages) }
                if (session.accepts(token) && _uiState.value is AiUiState.Loading) _uiState.value = AiUiState.Idle
            }
        }
    }

    fun sendMessage(text: String, userWeight: Float) = launchChat(text, userWeight, false) { emptyList() }
    fun sendMessageWithImage(text: String, bitmaps: List<Bitmap>, userWeight: Float) = launchChat(text, userWeight, true) { bitmaps }
    fun sendMessageWithImageUris(text: String, imageUris: List<Uri>, userWeight: Float) = launchChat(text, userWeight, true) {
        AppImageStore.decodeForAi(getApplication(), imageUris)
    }

    fun clearHistory() {
        if (clearJob?.isActive == true) return
        session.invalidate()
        chatJob?.cancel()
        _uiState.value = AiUiState.Loading
        clearJob = viewModelScope.launch {
            try {
                messageMutex.withLock {
                    val images = repository.getGlobalAiMessagesSync().map { it.imageUrl }
                    repository.clearAiMessages()
                    AppImageStore.deleteChatImages(getApplication(), images)
                    _chatItemsFlow.value = emptyList()
                }
                _uiState.value = AiUiState.Idle
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _uiState.value = errorState(error) }
        }
    }

    fun clearState() { if (chatJob?.isActive != true && clearJob?.isActive != true) _uiState.value = AiUiState.Idle }
    fun clearPhotoState() { if (photoJob?.isActive != true) _photoUiState.value = AiUiState.Idle }
    fun removeChatItem(index: Int) { _chatItemsFlow.update { it.filterIndexed { i, _ -> i != index } } }
    fun updateChatItem(index: Int, item: EntryItem) { _chatItemsFlow.update { list -> list.mapIndexed { i, old -> if (i == index) item.copy(id = old.id) else old } } }
    fun clearChatItems() { _chatItemsFlow.value = emptyList() }
    fun consumeChatItems(ids: Set<String>) { _chatItemsFlow.update { it.filterNot { item -> item.id in ids } } }
    fun removePhotoItem(index: Int) { _photoItemsFlow.update { it.filterIndexed { i, _ -> i != index } } }
    fun updatePhotoItem(index: Int, item: EntryItem) { _photoItemsFlow.update { list -> list.mapIndexed { i, old -> if (i == index) item.copy(id = old.id) else old } } }
    fun clearPhotoItems() { _photoItemsFlow.value = emptyList() }
    fun consumePhotoItems(ids: Set<String>) { _photoItemsFlow.update { it.filterNot { item -> item.id in ids } } }
}

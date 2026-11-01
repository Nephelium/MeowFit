package com.example.calorietracker.domain

import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WeeklyChatTurn(
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val id: String = UUID.randomUUID().toString(),
    val imageUrl: String? = null
)

enum class WeeklyChatFailure { LOAD, CONFIG, USER_SAVE, REQUEST, REPLY_SAVE }

data class WeeklyChatState(
    val messages: List<WeeklyChatTurn> = emptyList(),
    val draft: String = "",
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val failure: WeeklyChatFailure? = null,
    val error: String? = null,
    val pendingReply: WeeklyChatTurn? = null
)

/** 请求与持久化分开重试；由 ViewModel 的 scope 持有，离开页面后仍完成保存。 */
class WeeklyChatDelivery(
    private val scope: CoroutineScope,
    private val load: suspend () -> List<WeeklyChatTurn>,
    private val save: suspend (WeeklyChatTurn) -> Unit,
    private val request: suspend (String, List<WeeklyChatTurn>, Float) -> String,
    private val checkConfiguration: () -> Unit = {}
) {
    private val mutableState = MutableStateFlow(WeeklyChatState())
    val state = mutableState.asStateFlow()
    private data class Request(val context: String, val history: List<WeeklyChatTurn>, val weight: Float)
    private var pendingRequest: Request? = null
    private var activeJob: Job? = null
    private var closed = false

    init { reload() }

    fun updateDraft(text: String) { mutableState.update { it.copy(draft = text) } }

    suspend fun close() {
        closed = true
        activeJob?.cancelAndJoin()
    }

    fun refresh() {
        val current = state.value
        if (closed || current.busy || current.pendingReply != null || current.failure != null) return
        mutableState.update { it.copy(loaded = false) }
        reload()
    }

    fun reload() {
        if (closed || state.value.busy || state.value.loaded) return
        mutableState.update { it.copy(busy = true, error = null, failure = null) }
        activeJob = scope.launch {
            try {
                val messages = load()
                ensureActive()
                mutableState.update { it.copy(messages = messages, loaded = true) }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { fail(WeeklyChatFailure.LOAD, "对话加载失败", error) }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    fun send(context: String, weight: Float) {
        val initial = state.value
        val input = initial.draft.trim()
        if (closed || !initial.loaded || initial.busy || initial.pendingReply != null || input.isEmpty()) return
        mutableState.update { it.copy(busy = true, error = null, failure = null) }
        activeJob = scope.launch {
            var stage = WeeklyChatFailure.CONFIG
            try {
                checkConfiguration()
                stage = WeeklyChatFailure.USER_SAVE
                val user = WeeklyChatTurn("user", input)
                save(user)
                mutableState.update {
                    it.copy(messages = it.messages + user, draft = if (it.draft == initial.draft) "" else it.draft)
                }
                stage = WeeklyChatFailure.REQUEST
                val payload = Request(context, initial.messages + user, weight)
                pendingRequest = payload
                requestAndSave(payload)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                val failure = if (state.value.pendingReply != null) WeeklyChatFailure.REPLY_SAVE else stage
                fail(failure, when (failure) {
                    WeeklyChatFailure.USER_SAVE -> "消息保存失败"
                    WeeklyChatFailure.REPLY_SAVE -> "回复尚未保存"
                    WeeklyChatFailure.CONFIG -> "无法发送"
                    else -> "请求失败"
                }, error)
            } finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    private suspend fun requestAndSave(payload: Request) {
        val content = request(payload.context, payload.history, payload.weight)
        currentCoroutineContext().ensureActive()
        // 空白回复不能落库：它对用户没有意义，且会让备份中的对话记录无效。
        check(content.isNotBlank()) { "AI 返回了空回复，请重试" }
        val reply = WeeklyChatTurn("assistant", content)
        pendingRequest = null
        mutableState.update { it.copy(messages = it.messages + reply, pendingReply = reply) }
        save(reply)
        mutableState.update { it.copy(pendingReply = null, error = null, failure = null) }
    }

    fun retryRequest() {
        val payload = pendingRequest ?: return
        if (closed || state.value.busy || state.value.pendingReply != null) return
        mutableState.update { it.copy(busy = true, error = null, failure = null) }
        activeJob = scope.launch {
            try {
                checkConfiguration()
                requestAndSave(payload)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                val failure = if (state.value.pendingReply != null) WeeklyChatFailure.REPLY_SAVE else WeeklyChatFailure.REQUEST
                fail(failure, if (failure == WeeklyChatFailure.REPLY_SAVE) "回复尚未保存" else "请求失败", error)
            } finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    fun retrySave() {
        val reply = state.value.pendingReply ?: return
        if (closed || state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null, failure = null) }
        activeJob = scope.launch {
            try {
                save(reply)
                mutableState.update { it.copy(pendingReply = null, error = null, failure = null) }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { fail(WeeklyChatFailure.REPLY_SAVE, "回复尚未保存", error) }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    private fun fail(stage: WeeklyChatFailure, prefix: String, error: Exception) {
        mutableState.update { it.copy(failure = stage, error = "$prefix：${error.localizedMessage ?: "请重试"}") }
    }
}

package com.example.calorietracker.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModelStore
import com.example.calorietracker.data.*
import com.example.calorietracker.data.ai.*
import com.example.calorietracker.ui.screens.ChatMessage
import kotlinx.coroutines.*
import org.junit.Test
import org.junit.Assert.*

class AiSessionCancellationTest {
    @Test fun lateResponseAfterClearCannotRecreateMessagesOrPendingCards() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java).build()
        val repo = CalorieRepository(db, application)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val service = object : AiService(application) {
            override suspend fun sendMessageWithImage(text: String, bitmaps: List<Bitmap>, userWeight: Float, history: List<ChatMessage>): AiResponse {
                started.complete(Unit)
                return withContext(NonCancellable) {
                    release.await()
                    finished.complete(Unit)
                    AiResponse(emptyList(), "late response")
                }
            }
        }
        val store = ViewModelStore()
        try {
            val vm = withContext(Dispatchers.Main) { AiViewModel(application, service, repo).also { store.put("test", it); it.sendMessage("hello", 60f) } }
            withTimeout(5000) { started.await() }
            assertEquals(1, repo.getGlobalAiMessagesSync().size)
            withContext(Dispatchers.Main) { vm.clearHistory() }
            withTimeout(5000) { while(vm.uiState.value !is AiUiState.Idle) delay(10) }
            release.complete(Unit)
            withTimeout(5000) { finished.await() }
            withContext(Dispatchers.Main) { yield() }
            assertTrue(repo.getGlobalAiMessagesSync().isEmpty())
            assertTrue(vm.chatItemsFlow.value.isEmpty())
            assertTrue(vm.uiState.value is AiUiState.Idle)
        } finally { release.complete(Unit); withContext(Dispatchers.Main) { store.clear() }; db.close() }
    }
}

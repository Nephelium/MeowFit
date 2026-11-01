package com.example.calorietracker.domain

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class WeeklyChatDeliveryTest {
    @Test fun refreshedPageReadsChangedHistoryWithoutLosingDraft() = runBlocking {
        var history = listOf(WeeklyChatTurn("assistant", "old"))
        val chat = delivery(load = { history })
        yield()
        chat.updateDraft("draft")
        history = emptyList()
        chat.refresh()
        yield()
        assertTrue(chat.state.value.messages.isEmpty())
        assertEquals("draft", chat.state.value.draft)
    }

    @Test fun closedConversationRejectsLateRepliesAndNewSends() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val stored = mutableListOf<WeeklyChatTurn>()
        val chat = delivery(save = { stored += it }, request = { _, _, _ ->
            started.complete(Unit)
            withContext(NonCancellable) { release.await(); "late" }
        })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        started.await()
        val closing = launch { chat.close() }
        yield()
        release.complete(Unit)
        closing.join()
        chat.updateDraft("another")
        chat.send("context", 60f)
        yield()
        assertEquals(listOf("user"), stored.map { it.role })
    }

    private fun CoroutineScope.delivery(
        load: suspend () -> List<WeeklyChatTurn> = { emptyList() },
        save: suspend (WeeklyChatTurn) -> Unit = {},
        request: suspend (String, List<WeeklyChatTurn>, Float) -> String = { _, _, _ -> "reply" },
        check: () -> Unit = {}
    ) = WeeklyChatDelivery(this, load, save, request, check)

    @Test fun failedUserSaveRetainsDraftAndDoesNotCallAi() = runBlocking {
        var requests = 0
        val chat = delivery(save = { error("disk full") }, request = { _, _, _ -> requests++; "reply" })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        yield()
        assertEquals("hello", chat.state.value.draft)
        assertTrue(chat.state.value.messages.isEmpty())
        assertEquals(0, requests)
        assertEquals(WeeklyChatFailure.USER_SAVE, chat.state.value.failure)
    }

    @Test fun failedReplySaveRetriesSameReplyWithoutCallingAiAgain() = runBlocking {
        val stored = mutableListOf<WeeklyChatTurn>()
        var failReply = true
        var requests = 0
        val chat = delivery(save = {
            if (it.role == "assistant" && failReply) error("disk full")
            stored += it
        }, request = { _, _, _ -> requests++; "answer" })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        yield()
        val reply = chat.state.value.pendingReply!!
        assertEquals("answer", chat.state.value.messages.last().content)
        assertEquals(WeeklyChatFailure.REPLY_SAVE, chat.state.value.failure)
        chat.updateDraft("next draft")
        chat.send("context", 60f)
        assertEquals(1, requests)
        failReply = false
        chat.retrySave()
        yield()
        assertEquals(1, requests)
        assertEquals(reply, stored.last())
        assertEquals(2, chat.state.value.messages.size)
        assertEquals("next draft", chat.state.value.draft)
        assertNull(chat.state.value.pendingReply)
        assertNull(chat.state.value.error)
    }

    @Test fun duplicateTapWhileSavingSubmitsOnlyOnceAndPreservesNewDraft() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var saves = 0
        val chat = delivery(save = { saves++; if (it.role == "user") gate.await() })
        yield()
        chat.updateDraft("first")
        chat.send("context", 60f)
        chat.send("context", 60f)
        yield()
        chat.updateDraft("second")
        gate.complete(Unit)
        yield()
        assertEquals(2, saves)
        assertEquals("second", chat.state.value.draft)
        assertEquals(2, chat.state.value.messages.size)
    }

    @Test fun failedRequestRetriesWithoutDuplicatingUserMessage() = runBlocking {
        var requests = 0
        val stored = mutableListOf<WeeklyChatTurn>()
        val chat = delivery(save = { stored += it }, request = { _, history, _ ->
            assertEquals(listOf("hello"), history.map { it.content })
            if (++requests == 1) error("offline")
            "answer"
        })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        yield()
        assertEquals(WeeklyChatFailure.REQUEST, chat.state.value.failure)
        chat.retryRequest()
        yield()
        assertEquals(listOf("user", "assistant"), stored.map { it.role })
        assertEquals(2, requests)
    }

    @Test fun blankReplyIsNotSavedAndCanBeRequestedAgain() = runBlocking {
        var requests = 0
        val stored = mutableListOf<WeeklyChatTurn>()
        val chat = delivery(save = { stored += it }, request = { _, _, _ -> if (++requests == 1) "  \n" else "answer" })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        yield()
        assertEquals(listOf("user"), stored.map { it.role })
        assertEquals(WeeklyChatFailure.REQUEST, chat.state.value.failure)
        assertNull(chat.state.value.pendingReply)
        chat.retryRequest()
        yield()
        assertEquals(listOf("user", "assistant"), stored.map { it.role })
        assertEquals("answer", stored.last().content)
    }

    @Test fun failedLoadBlocksSendingUntilReloadSucceeds() = runBlocking {
        var failed = true
        var requests = 0
        val history = listOf(WeeklyChatTurn("user", "old"))
        val chat = delivery(load = { if (failed) error("db unavailable") else history },
            request = { _, _, _ -> requests++; "reply" })
        yield()
        chat.updateDraft("new")
        chat.send("context", 60f)
        assertEquals(0, requests)
        assertFalse(chat.state.value.loaded)
        failed = false
        chat.reload()
        yield()
        assertTrue(chat.state.value.loaded)
        assertEquals(history, chat.state.value.messages)
    }

    @Test fun missingConfigurationRetainsDraftWithoutSaving() = runBlocking {
        var saves = 0
        val chat = delivery(save = { saves++ }, check = { error("configure API") })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        yield()
        assertEquals(0, saves)
        assertEquals("hello", chat.state.value.draft)
        assertEquals(WeeklyChatFailure.CONFIG, chat.state.value.failure)
    }

    @Test fun cancellationDoesNotTurnIntoAnErrorReply() = runBlocking {
        val requestStarted = CompletableDeferred<Unit>()
        val job = SupervisorJob()
        val scope = CoroutineScope(coroutineContext + job)
        val chat = scope.delivery(request = { _, _, _ -> requestStarted.complete(Unit); awaitCancellation() })
        yield()
        chat.updateDraft("hello")
        chat.send("context", 60f)
        requestStarted.await()
        job.cancelAndJoin()
        assertEquals(listOf("user"), chat.state.value.messages.map { it.role })
        assertNull(chat.state.value.error)
    }
}

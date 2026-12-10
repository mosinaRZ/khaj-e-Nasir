package com.example.andisheh.feature.comms.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.comms.ui.state.ChatState
import com.example.andisheh.feature.comms.ui.state.MessagesState
import com.example.andisheh.feature.comms.ui.state.NotificationsState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

internal class MessagesViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<MessagesState> = forStudent { ctx ->
        combine(
            container.messaging.observeThreads(ctx.actorId),
            container.announcements.observe(ctx.actorId),
            container.messaging.observeContacts(ctx.studentId),
            container.notifications.observe(ctx.actorId),
            container.clock.ticker(60_000L),
        ) { threads, announcements, contacts, notifications, now ->
            MessagesState(
                isLoading = false,
                readOnly = ctx.readOnly,
                threads = threads,
                announcements = announcements,
                contacts = contacts,
                unreadNotifications = notifications.count { !it.read },
                now = now,
            )
        }
    }.asState(MessagesState())

    fun markAnnouncementRead(id: String) {
        val ctx = currentContext ?: return
        viewModelScope.launch { container.announcements.markRead(ctx.actorId, id) }
    }

    /** گفتگوی خصوصی با استاد/مدیر؛ [onReady] با شناسه‌ی thread و [onError] با پیام خطا */
    fun startChat(contactId: String, onReady: (String) -> Unit, onError: (String) -> Unit) {
        val ctx = currentContext ?: return
        viewModelScope.launch {
            when (val r = container.messaging.startDirect(ctx, contactId)) {
                is Outcome.Ok -> onReady(r.value)
                is Outcome.Fail -> onError(r.message)
            }
        }
    }
}

internal class ChatViewModel(container: AppContainer, private val threadId: String) : StudentScopedViewModel(container) {

    val state: StateFlow<ChatState> = forStudent { ctx ->
        combine(
            container.messaging.observeMessages(ctx.actorId, threadId),
            container.messaging.observeThreads(ctx.actorId),
            container.clock.ticker(60_000L),
        ) { messages, threads, now ->
            val t = threads.firstOrNull { it.id == threadId }
            ChatState(
                isLoading = false,
                title = t?.title.orEmpty(),
                subtitle = t?.subtitle.orEmpty(),
                messages = messages,
                readOnly = ctx.readOnly,
                now = now,
            )
        }.onEach { container.messaging.markRead(ctx.actorId, threadId) }
    }.asState(ChatState())

    fun send(text: String, onResult: (error: String?) -> Unit) {
        val ctx = currentContext ?: return
        viewModelScope.launch {
            when (val r = container.messaging.send(ctx, threadId, text)) {
                is Outcome.Ok -> onResult(null)
                is Outcome.Fail -> onResult(r.message)
            }
        }
    }
}

internal class NotificationsViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<NotificationsState> = forStudent { ctx ->
        combine(container.notifications.observe(ctx.actorId), container.clock.ticker(60_000L)) { items, now ->
            NotificationsState(isLoading = false, items = items, now = now)
        }
    }.asState(NotificationsState())

    fun markRead(id: String) {
        val ctx = currentContext ?: return
        viewModelScope.launch { container.notifications.markRead(ctx.actorId, id) }
    }

    fun markAllRead() {
        val ctx = currentContext ?: return
        viewModelScope.launch { container.notifications.markAllRead(ctx.actorId) }
    }
}

/** شمارنده‌ی نشان تبِ «پیام‌ها»: گفتگوهای نخوانده + اعلان‌های نخوانده */
internal class MessagesBadgeViewModel(container: AppContainer) : StudentScopedViewModel(container) {
    val unread: StateFlow<Int> = forStudent { ctx ->
        combine(
            container.messaging.observeThreads(ctx.actorId),
            container.notifications.observe(ctx.actorId),
        ) { threads, notifications -> threads.sumOf { it.unread } + notifications.count { !it.read } }
    }.asState(0)
}

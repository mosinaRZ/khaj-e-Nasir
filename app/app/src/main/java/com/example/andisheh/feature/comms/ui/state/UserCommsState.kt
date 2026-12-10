package com.example.andisheh.feature.comms.ui.state

import com.example.andisheh.feature.comms.domain.model.AnnouncementItem
import com.example.andisheh.feature.comms.domain.model.ChatBubble
import com.example.andisheh.feature.comms.domain.model.Contact
import com.example.andisheh.feature.comms.domain.model.InAppNotification
import com.example.andisheh.feature.comms.domain.model.ThreadSummary
import java.time.LocalDateTime

internal data class MessagesState(
    val isLoading: Boolean = true,
    val readOnly: Boolean = false,
    val threads: List<ThreadSummary> = emptyList(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val unreadNotifications: Int = 0,
    val now: LocalDateTime = LocalDateTime.now(),
) {
    val unreadAnnouncements: Int get() = announcements.count { !it.read }
    val unreadThreads: Int get() = threads.sumOf { it.unread }
}

internal data class ChatState(
    val isLoading: Boolean = true,
    val title: String = "",
    val subtitle: String = "",
    val messages: List<ChatBubble> = emptyList(),
    val readOnly: Boolean = false,
    val now: LocalDateTime = LocalDateTime.now(),
)

internal data class NotificationsState(
    val isLoading: Boolean = true,
    val items: List<InAppNotification> = emptyList(),
    val now: LocalDateTime = LocalDateTime.now(),
) {
    val unread: Int get() = items.count { !it.read }
}

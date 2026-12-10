package com.example.andisheh.feature.comms.domain.repository

import com.example.andisheh.core.common.Outcome
import com.example.andisheh.feature.account.domain.model.StudentContext
import com.example.andisheh.feature.comms.domain.model.AdPoster
import com.example.andisheh.feature.comms.domain.model.AnnouncementItem
import com.example.andisheh.feature.comms.domain.model.ChatBubble
import com.example.andisheh.feature.comms.domain.model.Contact
import com.example.andisheh.feature.comms.domain.model.InAppNotification
import com.example.andisheh.feature.comms.domain.model.ThreadSummary
import kotlinx.coroutines.flow.Flow

internal interface MessagingRepository {
    /** گفت‌وگوهای حساب واردشده (دانشجو یا والد)؛ جدیدترین اول */
    fun observeThreads(actorId: String): Flow<List<ThreadSummary>>
    fun observeMessages(actorId: String, threadId: String): Flow<List<ChatBubble>>
    /** استادهای دوره‌های دانشجو + مدیر */
    fun observeContacts(studentId: String): Flow<List<Contact>>
    suspend fun send(ctx: StudentContext, threadId: String, text: String): Outcome<ChatBubble>
    /** گفت‌وگوی خصوصی موجود را برمی‌گرداند یا می‌سازد؛ مقدار = شناسه‌ی thread */
    suspend fun startDirect(ctx: StudentContext, contactId: String): Outcome<String>
    suspend fun markRead(actorId: String, threadId: String)
}

internal interface AnnouncementRepository {
    /** اطلاعیه‌های منتشرشده و منقضی‌نشده برای نقش‌های حساب؛ سنجاق‌شده‌ها اول */
    fun observe(actorId: String): Flow<List<AnnouncementItem>>
    suspend fun markRead(actorId: String, id: String)
}

internal interface NotificationRepository {
    fun observe(actorId: String): Flow<List<InAppNotification>>
    suspend fun markRead(actorId: String, id: String)
    suspend fun markAllRead(actorId: String)
}

internal interface PosterRepository {
    /** پوسترهای در حال نمایش امروز */
    fun observeActive(): Flow<List<AdPoster>>
}

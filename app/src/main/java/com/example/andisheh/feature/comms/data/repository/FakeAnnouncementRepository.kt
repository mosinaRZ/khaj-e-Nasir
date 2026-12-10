package com.example.andisheh.feature.comms.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.comms.domain.model.AnnouncementItem
import com.example.andisheh.feature.comms.domain.model.AnnouncementPriority
import com.example.andisheh.feature.comms.domain.repository.AnnouncementRepository
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.NoticePriority
import com.example.andisheh.feature.comms.model.NoticeStatus
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** اطلاعیه‌های منتشرشده‌ی پنل مدیریت برای نقش‌های حساب؛ وضعیت «خوانده‌شده» در حافظه نگه داشته می‌شود */
internal class FakeAnnouncementRepository(
    private val school: SchoolStore,
    private val comms: CommsStore,
    private val clock: AppClock,
) : AnnouncementRepository {

    private val reads = MutableStateFlow<Set<String>>(emptySet())

    override fun observe(actorId: String): Flow<List<AnnouncementItem>> {
        val visible = snapshotFlow {
            val today = clock.today()
            val roles = school.user(actorId)?.roles.orEmpty()
            comms.notices
                .filter { it.status == NoticeStatus.PUBLISHED && it.active(today) && (it.roles.isEmpty() || it.roles.any { r -> r in roles }) }
                .map {
                    AnnouncementItem(
                        id = it.id,
                        title = it.title,
                        body = it.body,
                        priority = when (it.priority) {
                            NoticePriority.NORMAL -> AnnouncementPriority.NORMAL
                            NoticePriority.IMPORTANT -> AnnouncementPriority.IMPORTANT
                            NoticePriority.URGENT -> AnnouncementPriority.URGENT
                        },
                        pinned = it.pinned,
                        publishedAt = it.publishedAt,
                        expiresOn = it.expiresOn,
                        read = false,
                    )
                }
        }
        return combine(visible, reads) { list, readSet ->
            list.map { it.copy(read = "$actorId|${it.id}" in readSet) }
                .sortedWith(compareByDescending<AnnouncementItem> { it.pinned }.thenByDescending { it.publishedAt ?: LocalDateTime.MIN })
        }
    }

    override suspend fun markRead(actorId: String, id: String) {
        reads.update { it + "$actorId|$id" }
    }
}

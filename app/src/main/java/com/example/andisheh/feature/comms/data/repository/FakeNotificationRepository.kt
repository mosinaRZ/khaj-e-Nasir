package com.example.andisheh.feature.comms.data.repository

import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.comms.domain.model.DeepLink
import com.example.andisheh.feature.comms.domain.model.InAppNotification
import com.example.andisheh.feature.comms.domain.model.LinkTarget
import com.example.andisheh.feature.comms.domain.model.NotificationKind
import com.example.andisheh.feature.comms.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** اعلان‌های درون‌برنامه‌ای نمونه (قطعی)؛ حدود یک‌سوم نخوانده‌اند */
internal class FakeNotificationRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : NotificationRepository {

    private val extraRead = MutableStateFlow<Set<String>>(emptySet())

    private data class Seed(val id: String, val item: InAppNotification, val unread: Boolean)

    private fun build(actorId: String): List<Seed> {
        val now = clock.now()
        val me = school.user(actorId)
        val studentId = me?.takeIf { "student" in it.roles }?.id
            ?: me?.familyIds?.firstOrNull { school.user(it)?.roles?.contains("student") == true }
        val course = studentId?.let { school.coursesOf(it).firstOrNull() }
        val title = course?.title ?: "دوره"
        val cid = course?.id
        fun n(i: Int, kind: NotificationKind, t: String, b: String, minAgo: Long, link: DeepLink?): Seed {
            val id = "ntf-$actorId-$i"
            return Seed(id, InAppNotification(id, kind, t, b, now.minusMinutes(minAgo), false, link), demoInt("nr-$id", 3) == 0 || i == 0)
        }
        return listOf(
            n(0, NotificationKind.SESSION, "یادآوری جلسه", "جلسه‌ی بعدی دوره‌ی «$title» نزدیک است.", 25, DeepLink(LinkTarget.CLASS, cid)),
            n(1, NotificationKind.EXAM, "آزمون ۲۴ ساعت دیگر", "آزمون حضوری «$title» فردا برگزار می‌شود؛ مباحث و وسایل لازم را ببینید.", 190, DeepLink(LinkTarget.EXAM)),
            n(2, NotificationKind.ASSIGNMENT, "مهلت تکلیف", "مهلت تکلیف جدید دوره‌ی «$title» تا پنجشنبه است.", 60L * 8, DeepLink(LinkTarget.ASSIGNMENTS)),
            n(3, NotificationKind.GRADE, "نمره ثبت شد", "نمره‌ی جدید شما در دوره‌ی «$title» ثبت شد.", 60L * 27, DeepLink(LinkTarget.GRADES)),
            n(4, NotificationKind.SCORE, "امتیاز جدید", "برای حضور به‌موقع امتیاز گرفتید.", 60L * 50, DeepLink(LinkTarget.SCORES)),
            n(5, NotificationKind.FINANCE, "سررسید قسط", "سررسید قسط بعدی شهریه نزدیک است.", 60L * 74, DeepLink(LinkTarget.FINANCE)),
            n(6, NotificationKind.ANNOUNCEMENT, "اطلاعیه‌ی جدید", "اطلاعیه‌ی تازه‌ای از آموزشگاه منتشر شد.", 60L * 100, DeepLink(LinkTarget.ANNOUNCEMENT)),
            n(7, NotificationKind.SYSTEM, "به‌روزرسانی برنامه", "نسخه‌ی جدید «خواجه نصیر من» آماده است.", 60L * 24 * 6, null),
        )
    }

    override fun observe(actorId: String): Flow<List<InAppNotification>> =
        extraRead.map { extra ->
            build(actorId).map { s -> s.item.copy(read = !s.unread || s.id in extra) }
        }

    override suspend fun markRead(actorId: String, id: String) {
        extraRead.update { it + id }
    }

    override suspend fun markAllRead(actorId: String) {
        val ids = build(actorId).map { it.id }
        extraRead.update { it + ids }
    }
}

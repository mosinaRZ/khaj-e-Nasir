package com.example.andisheh.feature.comms.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.account.domain.model.StudentContext
import com.example.andisheh.feature.comms.domain.model.ChatBubble
import com.example.andisheh.feature.comms.domain.model.Contact
import com.example.andisheh.feature.comms.domain.model.ThreadKind
import com.example.andisheh.feature.comms.domain.model.ThreadSummary
import com.example.andisheh.feature.comms.domain.repository.MessagingRepository
import com.example.andisheh.feature.comms.model.ChatMessage
import com.example.andisheh.feature.comms.model.ChatThread
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.ThreadKind as StoreKind
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * چت کاربر روی همان CommsStore.threads پنل مدیریت (پس «نظارت بر گفت‌وگوها» پیام‌های کاربر را می‌بیند).
 * قانون spec §۵.۷: کاربر فقط به استاد و مدیر پیام می‌دهد.
 */
internal class FakeMessagingRepository(
    private val school: SchoolStore,
    private val comms: CommsStore,
    private val clock: AppClock,
) : MessagingRepository {

    private val lastRead = MutableStateFlow<Map<String, LocalDateTime>>(emptyMap())
    private val onBehalf = MutableStateFlow<Map<String, String>>(emptyMap())
    private var seq = 1

    private fun nameOf(id: String): String = if (id == MANAGER_ID) "مدیر آموزشگاه" else school.user(id)?.name ?: id
    private fun roleOf(id: String): String =
        if (id == MANAGER_ID) "مدیریت" else school.user(id)?.roles?.firstOrNull()?.let { roleLabel(it) }.orEmpty()

    private fun threadsOf(actorId: String): List<ChatThread> = comms.threads.filter { actorId in it.memberIds }

    override fun observeThreads(actorId: String): Flow<List<ThreadSummary>> =
        combine(snapshotFlow { threadsOf(actorId) }, lastRead) { threads, reads ->
            val now = clock.now()
            threads.map { t ->
                val visible = t.messages.filter { !it.hidden }
                val last = visible.lastOrNull()
                val threshold = reads["$actorId|${t.id}"] ?: defaultRead(actorId, visible, now)
                val other = t.memberIds.firstOrNull { it != actorId }.orEmpty()
                ThreadSummary(
                    id = t.id,
                    kind = if (t.kind == StoreKind.COURSE) ThreadKind.COURSE else ThreadKind.DIRECT,
                    title = if (t.kind == StoreKind.COURSE) school.course(t.courseId)?.title ?: "گروه دوره" else nameOf(other),
                    subtitle = if (t.kind == StoreKind.COURSE) "گروه دوره" else roleOf(other),
                    lastText = last?.text,
                    lastAt = last?.time,
                    unread = visible.count { it.senderId != actorId && it.time.isAfter(threshold) },
                    muted = t.muted,
                )
            }.sortedByDescending { it.lastAt ?: LocalDateTime.MIN }
        }

    /** پیش‌فرض: فقط اگر آخرین پیام از دیگری و تازه باشد، یک پیام نخوانده است */
    private fun defaultRead(actorId: String, msgs: List<ChatMessage>, now: LocalDateTime): LocalDateTime {
        val last = msgs.lastOrNull() ?: return LocalDateTime.MAX
        val fresh = last.senderId != actorId && last.time.isAfter(now.minusHours(6))
        return if (fresh) last.time.minusSeconds(1) else LocalDateTime.MAX
    }

    override fun observeMessages(actorId: String, threadId: String): Flow<List<ChatBubble>> =
        combine(snapshotFlow { comms.threads.firstOrNull { it.id == threadId } }, onBehalf) { thread, behalf ->
            thread?.messages.orEmpty().filter { !it.hidden }.map { m ->
                ChatBubble(
                    id = m.id,
                    threadId = threadId,
                    senderId = m.senderId,
                    senderName = nameOf(m.senderId),
                    senderRole = roleOf(m.senderId),
                    onBehalfOf = behalf[m.id],
                    text = m.text,
                    at = m.time,
                    mine = m.senderId == actorId,
                )
            }
        }

    override fun observeContacts(studentId: String): Flow<List<Contact>> = snapshotFlow {
        val teachers = school.coursesOf(studentId)
            .groupBy { it.teacherId }
            .map { (tid, courses) -> Contact(tid, nameOf(tid), "استاد", courses.map { it.title }) }
        teachers + Contact(MANAGER_ID, "مدیر آموزشگاه", "مدیریت", emptyList())
    }

    override suspend fun send(ctx: StudentContext, threadId: String, text: String): Outcome<ChatBubble> {
        if (ctx.readOnly) return Outcome.Fail("در حالت «ورود به‌جای کاربر» ارسال پیام ممکن نیست")
        val t = text.trim()
        if (t.isEmpty()) return Outcome.Fail("متن پیام خالی است")
        if (t.length > 1000) return Outcome.Fail("پیام حداکثر ۱۰۰۰ حرف می‌تواند باشد")
        val idx = comms.threads.indexOfFirst { it.id == threadId }
        if (idx < 0) return Outcome.Fail("گفتگو پیدا نشد")
        val thread = comms.threads[idx]
        if (ctx.actorId !in thread.memberIds) return Outcome.Fail("شما عضو این گفتگو نیستید")
        val now = clock.now()
        val msg = ChatMessage("um-${seq++}-${now.nano}", ctx.actorId, t, now)
        comms.threads[idx] = thread.copy(messages = thread.messages + msg)
        if (ctx.viaParent) onBehalf.update { it + (msg.id to ctx.studentName) }
        lastRead.update { it + ("${ctx.actorId}|$threadId" to now.plusSeconds(1)) }
        return Outcome.Ok(
            ChatBubble(msg.id, threadId, ctx.actorId, nameOf(ctx.actorId), roleOf(ctx.actorId), if (ctx.viaParent) ctx.studentName else null, t, now, true),
        )
    }

    override suspend fun startDirect(ctx: StudentContext, contactId: String): Outcome<String> {
        if (ctx.readOnly) return Outcome.Fail("در حالت «ورود به‌جای کاربر» شروع گفتگو ممکن نیست")
        val allowed = contactId == MANAGER_ID || school.user(contactId)?.roles?.contains("teacher") == true
        if (!allowed) return Outcome.Fail("فقط با استاد و مدیر می‌توانید گفتگو کنید")
        val existing = comms.threads.firstOrNull {
            it.kind == StoreKind.DIRECT && ctx.actorId in it.memberIds && contactId in it.memberIds
        }
        if (existing != null) return Outcome.Ok(existing.id)
        val id = "th-u${seq++}"
        comms.threads.add(0, ChatThread(id, StoreKind.DIRECT, listOf(ctx.actorId, contactId), null, emptyList()))
        return Outcome.Ok(id)
    }

    override suspend fun markRead(actorId: String, threadId: String) {
        lastRead.update { it + ("$actorId|$threadId" to clock.now().plusSeconds(1)) }
    }

    private companion object {
        const val MANAGER_ID = "manager"
    }
}

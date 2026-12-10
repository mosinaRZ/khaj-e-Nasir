package com.example.andisheh.feature.live.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.andisheh.core.access.AttentionItem
import com.example.andisheh.core.access.AttentionSource
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffAudit
import com.example.andisheh.core.access.StaffCtx
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.sessions.model.SessionMode
import com.example.andisheh.feature.sessions.model.SessionState
import com.example.andisheh.feature.sessions.model.SessionStore
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/* ═════════════════════════ Live classes ═════════════════════════
 * کلاس آنلاین، ضبط‌ها و بن (spec §۵.۶، پیوست الف-۸).
 *  • ضبط خودکار RoomComposite با اعلان واضح هنگام ورود؛ ورود فقط با توکن (که بن را بررسی می‌کند).
 *  • بن: عدم صدور توکن + اخراج فوری وسط جلسه؛ برای «چند جلسه» یا «تا تاریخ».
 *  • ضبط‌ها تا یک هفته پس از آخرین جلسه‌ی دوره می‌مانند؛ سپس فقط فایل پاک می‌شود (وضعیت PURGED، رکورد می‌ماند).
 * این نسخه‌ی نمونه هیچ اتصال رسانه‌ای (LiveKit) ندارد؛ ورود شرکت‌کنندگان شبیه‌سازی می‌شود.
 */

internal const val RECORDING_RETENTION_DAYS = 7L

internal enum class LivePhase(val label: String) { LOBBY("لابی"), LIVE("در حال برگزاری") }

internal data class Participant(
    val id: String,
    val userId: String,
    val name: String,
    val isHost: Boolean,
    val mic: Boolean,
    val cam: Boolean,
    val hand: Boolean,
    val joinedAt: LocalDateTime,
    /** کیفیت اتصال ۱ تا ۳ */
    val quality: Int,
)

internal data class LiveRoom(
    val courseId: String,
    val sessionId: String,
    val title: String,
    val phase: LivePhase,
    val hostName: String,
    val createdAt: LocalDateTime,
    val startedAt: LocalDateTime?,
    val participants: List<Participant>,
    val expected: Int,
)

internal enum class BanKind(val label: String) { SESSIONS("تعداد جلسه"), UNTIL("تا تاریخ") }

internal data class BanRecord(
    val id: String,
    val userId: String,
    val name: String,
    val courseId: String,
    val kind: BanKind,
    val untilDate: LocalDate?,
    val sessionsLeft: Int,
    val reason: String,
    val byName: String,
    val at: LocalDateTime,
    val active: Boolean = true,
    val liftedBy: String = "",
    val liftReason: String = "",
) {
    fun inForce(today: LocalDate): Boolean = active && when (kind) {
        BanKind.UNTIL -> untilDate == null || !today.isAfter(untilDate)
        BanKind.SESSIONS -> sessionsLeft > 0
    }
}

internal enum class RecordingStatus(val label: String, val tone: Tone) {
    PROCESSING("در حال پردازش", Tone.Caution),
    READY("آماده", Tone.Positive),
    PURGED("فایل پاک شد", Tone.Neutral),
}

internal data class Recording(
    val id: String,
    val courseId: String,
    val sessionId: String,
    val title: String,
    val durationMin: Int,
    val sizeMb: Int,
    val recordedAt: LocalDate,
    val status: RecordingStatus,
    /** تاریخ پاک‌سازی خودکار = آخرین جلسه‌ی دوره + ۷ روز */
    val purgeOn: LocalDate,
    val purgedBy: String = "",
    val purgeReason: String = "",
) {
    fun daysLeft(today: LocalDate): Int = ChronoUnit.DAYS.between(today, purgeOn).toInt()

    /** نسبت زمان سپری‌شده‌ی نگهداری (۰ تا ۱) */
    fun retentionRatio(today: LocalDate): Float {
        val total = ChronoUnit.DAYS.between(recordedAt, purgeOn).coerceAtLeast(1)
        val used = ChronoUnit.DAYS.between(recordedAt, today).coerceAtLeast(0)
        return (used.toFloat() / total).coerceIn(0f, 1f)
    }
}

internal fun fmtSize(mb: Int): String = if (mb >= 1024) "${(mb / 1024.0).let { String.format(java.util.Locale.US, "%.1f", it) }.replace('.', '٫').let { s -> s.map { c -> if (c in '0'..'9') '۰' + (c - '0') else c }.joinToString("") }} گیگابایت" else "${mb.fa()} مگابایت"

/* ═════════════════════════ Store ═════════════════════════ */

internal class LiveStore(
    private val school: SchoolStore,
    private val sessions: SessionStore,
    private val audit: StaffAudit,
) : AttentionSource {

    /** هر زمان حداکثر یک اتاق فعال (سرور نمونه) */
    var room by mutableStateOf<LiveRoom?>(null)
        private set

    val bans = mutableStateListOf<BanRecord>()
    val recordings = mutableStateListOf<Recording>()

    private var seq = 9000
    private fun nid(p: String) = "$p${seq++}"
    private var joinCursor = 0

    init { seed() }

    /* ── queries ── */

    fun isBanned(userId: String, courseId: String, today: LocalDate = LocalDate.now()): Boolean =
        bans.any { it.userId == userId && it.courseId == courseId && it.inForce(today) }

    fun activeBans(): List<BanRecord> = bans.filter { it.inForce(LocalDate.now()) }

    fun purgeDateFor(course: Course): LocalDate = course.lastDate.plusDays(RECORDING_RETENTION_DAYS)

    fun recordingsOf(courseIds: Set<String>): List<Recording> =
        recordings.filter { it.courseId in courseIds }.sortedByDescending { it.recordedAt }

    /** دانشجویانی که هنوز وارد نشده‌اند و بن نیستند */
    fun waitingFor(r: LiveRoom): List<String> {
        val c = school.course(r.courseId) ?: return emptyList()
        val inside = r.participants.map { it.userId }.toSet()
        return c.studentIds.filter { it !in inside && !isBanned(it, c.id) }
    }

    /* ── room lifecycle ── */

    fun openLobby(courseId: String, sessionId: String, hostName: String): String? {
        if (room != null) return "کلاس دیگری در حال برگزاری است؛ ابتدا آن را پایان دهید"
        val o = sessions.occurrence(courseId, sessionId) ?: return "جلسه پیدا نشد"
        if (o.mode != SessionMode.ONLINE) return "این جلسه حضوری است"
        if (o.state != SessionState.PLANNED && o.state != SessionState.IN_PROGRESS) return "این جلسه قابل برگزاری نیست (${o.state.label})"
        val now = LocalDateTime.now()
        room = LiveRoom(
            courseId, sessionId, "${o.course.title} · ${o.title}", LivePhase.LOBBY, hostName, now, null,
            listOf(Participant(nid("p"), "host", hostName, true, true, true, false, now, 3)),
            o.course.studentIds.size,
        )
        joinCursor = 0
        audit.log(AuditCategory.COURSE, "باز کردن لابی کلاس آنلاین", o.course.title)
        return null
    }

    fun cancelLobby() {
        val r = room ?: return
        if (r.phase != LivePhase.LOBBY) return
        room = null
    }

    fun start(): String? {
        val r = room ?: return "اتاقی باز نیست"
        if (r.phase != LivePhase.LOBBY) return "کلاس قبلاً شروع شده است"
        room = r.copy(phase = LivePhase.LIVE, startedAt = LocalDateTime.now())
        audit.log(AuditCategory.COURSE, "شروع کلاس آنلاین و ضبط خودکار", r.title)
        return null
    }

    /** ورود بعدیِ شبیه‌سازی‌شده؛ نام دانشجو یا null (همه وارد شده‌اند) */
    fun simulateJoin(): String? {
        val r = room ?: return null
        val next = waitingFor(r).firstOrNull() ?: return null
        val u = school.user(next) ?: return null
        joinCursor++
        val p = Participant(nid("p"), u.id, u.name, false, joinCursor % 3 != 0, joinCursor % 2 == 0, false, LocalDateTime.now(), 1 + joinCursor % 3)
        room = r.copy(participants = r.participants + p)
        return u.name
    }

    /** بلندکردن دست توسط یک شرکت‌کننده‌ی شبیه‌سازی‌شده */
    fun simulateHand() {
        val r = room ?: return
        val cand = r.participants.filter { !it.isHost && !it.hand }
        if (cand.isEmpty()) return
        val pick = cand[(joinCursor + r.participants.size) % cand.size]
        update(pick.id) { it.copy(hand = true) }
    }

    private fun update(pid: String, f: (Participant) -> Participant) {
        val r = room ?: return
        room = r.copy(participants = r.participants.map { if (it.id == pid) f(it) else it })
    }

    fun toggleMic(pid: String) = update(pid) { it.copy(mic = !it.mic) }
    fun toggleCam(pid: String) = update(pid) { it.copy(cam = !it.cam) }
    fun lowerHand(pid: String) = update(pid) { it.copy(hand = false) }

    fun muteAll() {
        val r = room ?: return
        room = r.copy(participants = r.participants.map { if (it.isHost) it else it.copy(mic = false) })
    }

    fun kick(pid: String) {
        val r = room ?: return
        val p = r.participants.firstOrNull { it.id == pid && !it.isHost } ?: return
        room = r.copy(participants = r.participants.filter { it.id != pid })
        audit.log(AuditCategory.COURSE, "اخراج از کلاس آنلاین", "${p.name} — ${r.title}", Tone.Caution)
    }

    /** بن + اخراج فوری وسط جلسه (spec §۵.۶) */
    fun ban(userId: String, courseId: String, kind: BanKind, untilDate: LocalDate?, sessionsCount: Int, reason: String, byName: String): String? {
        val u = school.user(userId) ?: return "کاربر پیدا نشد"
        if (reason.trim().length < 4) return "دلیل بن را بنویسید (حداقل ۴ حرف)"
        if (kind == BanKind.UNTIL) {
            if (untilDate == null) return "تاریخ پایان بن را وارد کنید"
            if (untilDate.isBefore(LocalDate.now())) return "تاریخ پایان بن نباید گذشته باشد"
        } else if (sessionsCount <= 0) return "تعداد جلسه باید بیشتر از صفر باشد"
        if (isBanned(userId, courseId)) return "این کاربر هم‌اکنون بن است"
        bans.add(0, BanRecord(nid("b"), userId, u.name, courseId, kind, untilDate, if (kind == BanKind.SESSIONS) sessionsCount else 0, reason.trim(), byName, LocalDateTime.now()))
        val r = room
        if (r != null && r.courseId == courseId) room = r.copy(participants = r.participants.filter { it.userId != userId })
        audit.log(
            AuditCategory.COURSE, "بن از کلاس آنلاین",
            "${u.name} — ${school.course(courseId)?.title ?: courseId} — " + if (kind == BanKind.UNTIL && untilDate != null) "تا ${Jalali.format(untilDate)}" else "${sessionsCount.fa()} جلسه",
            Tone.Caution,
        )
        return null
    }

    fun lift(banId: String, reason: String, byName: String): String? {
        val i = bans.indexOfFirst { it.id == banId }
        if (i < 0) return "بن پیدا نشد"
        val b = bans[i]
        if (!b.active) return "این بن قبلاً برداشته شده است"
        if (reason.trim().length < 4) return "دلیل رفع بن را بنویسید (حداقل ۴ حرف)"
        bans[i] = b.copy(active = false, liftedBy = byName, liftReason = reason.trim())
        audit.log(AuditCategory.COURSE, "رفع بن از کلاس آنلاین", b.name, Tone.Positive)
        return null
    }

    /** پایان کلاس ← رکورد ضبط «در حال پردازش» */
    fun end(byName: String): Recording? {
        val r = room ?: return null
        val started = r.startedAt ?: return null
        val c = school.course(r.courseId)
        val mins = Duration.between(started, LocalDateTime.now()).toMinutes().toInt().coerceAtLeast(1)
        val rec = Recording(
            nid("rec"), r.courseId, r.sessionId, r.title, mins, (mins * 11).coerceAtLeast(5), LocalDate.now(),
            RecordingStatus.PROCESSING, if (c != null) purgeDateFor(c) else LocalDate.now().plusDays(RECORDING_RETENTION_DAYS),
        )
        recordings.add(0, rec)
        // یک جلسه از بن‌های «تعدادی» کم می‌شود
        for (i in bans.indices) {
            val b = bans[i]
            if (b.courseId == r.courseId && b.active && b.kind == BanKind.SESSIONS && b.sessionsLeft > 0) bans[i] = b.copy(sessionsLeft = b.sessionsLeft - 1)
        }
        room = null
        audit.log(AuditCategory.COURSE, "پایان کلاس آنلاین", "${r.title} — $byName")
        return rec
    }

    /* ── recordings ── */

    fun finishProcessing(id: String) {
        val i = recordings.indexOfFirst { it.id == id }
        if (i >= 0 && recordings[i].status == RecordingStatus.PROCESSING) recordings[i] = recordings[i].copy(status = RecordingStatus.READY)
    }

    /** پاک‌سازی دستی (recordings.purge؛ حساس)؛ فقط فایل پاک می‌شود، رکورد با وضعیت PURGED می‌ماند */
    fun purge(id: String, reason: String, byName: String): String? {
        val i = recordings.indexOfFirst { it.id == id }
        if (i < 0) return "ضبط پیدا نشد"
        val r = recordings[i]
        if (r.status != RecordingStatus.READY) return "فقط ضبط آماده را می‌توان پاک کرد"
        if (reason.trim().length < 4) return "دلیل پاک‌سازی را بنویسید (حداقل ۴ حرف)"
        recordings[i] = r.copy(status = RecordingStatus.PURGED, purgedBy = byName, purgeReason = reason.trim())
        audit.log(AuditCategory.COURSE, "پاک‌سازی دستی ضبط", "${r.title} — ${reason.trim()}", Tone.Negative)
        return null
    }

    /* ── AttentionSource ── */

    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val p = ctx.policy
        if (!p.has(Perm.RECORDINGS_VIEW)) return emptyList()
        val today = LocalDate.now()
        val soon = recordings.filter { it.status == RecordingStatus.READY && p.can(Perm.RECORDINGS_VIEW, it.courseId) && it.daysLeft(today) in 0..3 }
        if (soon.isEmpty()) return emptyList()
        return listOf(
            AttentionItem(
                "live-purge", "ضبط‌ها رو به پاک‌سازی",
                "${soon.size.fa()} ضبط تا ۳ روز دیگر پاک می‌شود؛ در صورت نیاز دانلود کنید",
                Tone.Caution, soon.size, StaffRoute(Routes.LIVE, tab = "recordings"),
            )
        )
    }

    /* ── seed ── */

    private fun seed() {
        val today = LocalDate.now()
        // ضبط جلسه‌های برگزارشده‌ی دوره‌های آنلاین/ترکیبی
        listOf("c2", "c1", "c3").forEach { cid ->
            val c = school.course(cid) ?: return@forEach
            val done = sessions.occurrencesOf(c).filter { it.state == SessionState.HELD && (it.mode == SessionMode.ONLINE || cid == "c1") }
            done.takeLast(3).forEachIndexed { k, o ->
                val mins = 70 + (k * 13) % 25
                recordings.add(
                    Recording(
                        nid("rec"), cid, o.id, "${c.title} · ${o.title}", mins, mins * 9 + 40 * k, o.date,
                        RecordingStatus.READY, purgeDateFor(c),
                    )
                )
            }
        }
        // نمونه‌ی ضبط پاک‌شده (رکورد می‌ماند)
        school.courses.firstOrNull { it.id == "c5" }?.let { c ->
            val past = c.sessions.filter { it.status == SessionStatus.DONE }.maxByOrNull { it.date }
            if (past != null) recordings.add(
                Recording(nid("rec"), c.id, past.id, "${c.title} · جلسه‌ی پایانی", 88, 790, past.date, RecordingStatus.PURGED, today.minusDays(3), "سیستم", "پایان نگهداری یک‌هفته‌ای")
            )
        }
        // بن‌های نمونه
        val c2 = school.course("c2")
        val victim = c2?.studentIds?.lastOrNull()
        if (c2 != null && victim != null) {
            bans.add(BanRecord(nid("b"), victim, school.user(victim)?.name ?: victim, c2.id, BanKind.SESSIONS, null, 2, "اختلال مکرر در جلسه با میکروفون باز", "دکتر آرش منصوری", LocalDateTime.now().minusDays(2)))
        }
        val c1 = school.course("c1")
        val old = c1?.studentIds?.firstOrNull { it != "u1" }
        if (c1 != null && old != null) {
            bans.add(BanRecord(nid("b"), old, school.user(old)?.name ?: old, c1.id, BanKind.UNTIL, today.minusDays(5), 0, "ارسال پیام نامناسب در چت کلاس", "دکتر نادری", LocalDateTime.now().minusDays(12)))
        }
    }
}

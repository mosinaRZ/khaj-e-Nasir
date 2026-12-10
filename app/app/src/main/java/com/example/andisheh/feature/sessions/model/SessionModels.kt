package com.example.andisheh.feature.sessions.model

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import com.example.andisheh.core.access.AttentionItem
import com.example.andisheh.core.access.AttentionSource
import com.example.andisheh.core.access.CalEvent
import com.example.andisheh.core.access.CalKind
import com.example.andisheh.core.access.CalendarSource
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffAudit
import com.example.andisheh.core.access.StaffCtx
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.fmtHm
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.Session
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.TimeSlot
import com.example.andisheh.core.model.log
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.settings.model.Holiday
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/* ═════════════════════════ Models ═════════════════════════
 * وضعیت‌های جلسه مطابق spec §۴.۲: planned → in_progress → held؛ و suspended / cancelled / not_held.
 * مدل هسته (core.model.Session) فقط سه وضعیت دارد؛ جزئیات اضافه (سرفصل، نوع حضوری/آنلاین، دلیل، تقصیر،
 * جابه‌جایی) در «لایه‌ی روکش» SessionMeta نگه داشته می‌شود تا کد صفحه‌های رییس دست‌نخورده بماند.
 */

internal enum class SessionState(val label: String, val tone: Tone) {
    PLANNED("برنامه‌ریزی‌شده", Tone.Neutral),
    IN_PROGRESS("در حال برگزاری", Tone.Accent),
    HELD("برگزار شد", Tone.Positive),
    SUSPENDED("تعلیق", Tone.Caution),
    CANCELLED("لغو شد", Tone.Negative),
    NOT_HELD("تشکیل نشد", Tone.Negative),
}

internal enum class SessionMode(val label: String) { INPERSON("حضوری"), ONLINE("آنلاین") }

internal enum class NotHeldFault(val label: String) {
    TEACHER("تقصیر استاد"),
    INSTITUTE("تقصیر آموزشگاه"),
}

internal data class SessionMeta(
    val topic: String = "",
    val mode: SessionMode = SessionMode.INPERSON,
    /** غیر null = وضعیتی که صراحتاً ثبت شده (تعلیق/لغو/تشکیل‌نشده) */
    val state: SessionState? = null,
    val reason: String = "",
    val fault: NotHeldFault? = null,
    val date: LocalDate? = null,
    val slot: TimeSlot? = null,
    val room: String? = null,
    val makeupOf: String? = null,
)

/** یک جلسه با همه‌ی مقادیر «مؤثر» (هسته + روکش) */
internal data class Occurrence(
    val course: Course,
    val session: Session,
    /** شماره‌ی n‌ام جلسه‌ی عادی (۰ برای جبرانی) */
    val index: Int,
    val total: Int,
    val date: LocalDate,
    val slot: TimeSlot,
    val room: String,
    val state: SessionState,
    val mode: SessionMode,
    val topic: String,
    val reason: String,
    val fault: NotHeldFault?,
    val makeupOf: String?,
) {
    val id: String get() = session.id
    val isMakeup: Boolean get() = session.makeup
    val title: String get() = if (isMakeup) "جلسه‌ی جبرانی" else "جلسه‌ی ${index.fa()} از ${total.fa()}"
    val startsAt: LocalDateTime get() = LocalDateTime.of(date, LocalTime.of(slot.startMin / 60, slot.startMin % 60))
    val endsAt: LocalDateTime get() = LocalDateTime.of(date, LocalTime.of(slot.endMin / 60, slot.endMin % 60))

    /** جلسه‌ای که هنوز می‌تواند برگزار شود (برای ثبت حضور و غیاب) */
    val open: Boolean get() = state == SessionState.PLANNED || state == SessionState.IN_PROGRESS || state == SessionState.HELD
}

internal enum class RequestKind(val label: String) { SUSPEND("تعلیق"), CANCEL("لغو") }

internal enum class RequestStatus(val label: String, val tone: Tone) {
    PENDING("در انتظار تصمیم", Tone.Caution),
    APPROVED("تأیید شد", Tone.Positive),
    REJECTED("رد شد", Tone.Negative),
}

/** «تعلیق/لغو با درخواست» استاد؛ تصمیم با دارنده‌ی sessions.suspend / sessions.cancel */
internal data class SessionRequest(
    val id: String,
    val courseId: String,
    val sessionId: String,
    val kind: RequestKind,
    val reason: String,
    val byName: String,
    val at: LocalDateTime,
    val status: RequestStatus = RequestStatus.PENDING,
    val decidedBy: String = "",
)

internal data class ConflictReport(val blocking: List<String>, val warnings: List<String>) {
    val clean: Boolean get() = blocking.isEmpty() && warnings.isEmpty()
}

/* ═════════════════════════ Store ═════════════════════════ */

internal class SessionStore(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    private val audit: StaffAudit,
) : CalendarSource, AttentionSource {

    val meta = mutableStateMapOf<String, SessionMeta>()
    val requests = mutableStateListOf<SessionRequest>()

    private var seq = 7000
    private fun nid(p: String) = "$p${seq++}"

    init { seed() }

    /* ── read ── */

    fun meta(sessionId: String): SessionMeta = meta[sessionId] ?: SessionMeta()

    fun occurrencesOf(course: Course): List<Occurrence> {
        val regular = course.sessions.filter { !it.makeup }.map { s -> s to effectiveDate(s) }.sortedBy { it.second }
        val total = regular.size
        val indexOf = regular.mapIndexed { i, p -> p.first.id to (i + 1) }.toMap()
        return course.sessions.map { s -> build(course, s, indexOf[s.id] ?: 0, total) }.sortedWith(compareBy({ it.date }, { it.slot.startMin }))
    }

    fun occurrence(courseId: String, sessionId: String): Occurrence? {
        val c = school.course(courseId) ?: return null
        return occurrencesOf(c).firstOrNull { it.id == sessionId }
    }

    /** جلسه‌های یک روز برای فهرستی از دوره‌ها (مرتب بر اساس ساعت شروع) */
    fun occurrencesOn(date: LocalDate, courses: List<Course>): List<Occurrence> =
        courses.flatMap { occurrencesOf(it) }.filter { it.date == date }.sortedBy { it.slot.startMin }

    /** نزدیک‌ترین جلسه‌ی «در حال برگزاری» یا بعدی (فقط وضعیت‌های قابل برگزاری) */
    fun nextOf(courses: List<Course>, now: LocalDateTime = LocalDateTime.now()): Occurrence? =
        courses.flatMap { occurrencesOf(it) }
            .filter { it.state == SessionState.IN_PROGRESS || (it.state == SessionState.PLANNED && it.endsAt.isAfter(now)) }
            .minByOrNull { it.startsAt }

    fun holidayOn(date: LocalDate): Holiday? = settings.holidays.firstOrNull { it.date == date }

    /** جلسه‌های برنامه‌ریزی‌شده‌ای که در روز تعطیل افتاده‌اند (پیشنهاد تعلیق؛ تعلیق خودکار نیست) */
    fun holidayClashes(course: Course): List<Occurrence> =
        occurrencesOf(course).filter { it.state == SessionState.PLANNED && !it.date.isBefore(LocalDate.now()) && holidayOn(it.date) != null }

    fun stateOf(course: Course, s: Session): SessionState {
        val m = meta(s.id)
        m.state?.let { return it }
        return when (s.status) {
            SessionStatus.DONE -> SessionState.HELD
            SessionStatus.CANCELLED -> SessionState.CANCELLED
            SessionStatus.PLANNED -> {
                val date = m.date ?: s.date
                val slot = m.slot ?: course.slot
                val now = LocalDateTime.now()
                val start = LocalDateTime.of(date, LocalTime.of(slot.startMin / 60, slot.startMin % 60))
                val end = LocalDateTime.of(date, LocalTime.of(slot.endMin / 60, slot.endMin % 60))
                if (!now.isBefore(start) && now.isBefore(end)) SessionState.IN_PROGRESS else SessionState.PLANNED
            }
        }
    }

    private fun effectiveDate(s: Session): LocalDate = meta(s.id).date ?: s.date

    private fun build(c: Course, s: Session, index: Int, total: Int): Occurrence {
        val m = meta(s.id)
        return Occurrence(
            course = c, session = s, index = index, total = total,
            date = m.date ?: s.date, slot = m.slot ?: c.slot, room = m.room ?: c.room,
            state = stateOf(c, s), mode = m.mode, topic = m.topic, reason = m.reason, fault = m.fault, makeupOf = m.makeupOf,
        )
    }

    /* ── conflicts (spec §۵.۳: اتاق/استاد = مانع، دانشجو = هشدار) ── */

    fun conflictsFor(courseId: String, sessionId: String?, date: LocalDate, slot: TimeSlot, room: String): ConflictReport {
        val c = school.course(courseId) ?: return ConflictReport(emptyList(), emptyList())
        val blocking = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val studentHits = mutableSetOf<String>()
        school.courses.filter { it.id != courseId }.forEach { oc ->
            occurrencesOf(oc).filter { it.date == date && it.open && it.slot.overlaps(slot) }.forEach { o ->
                if (o.course.teacherId == c.teacherId) blocking.add("تداخل استاد با «${o.course.title}» (${o.slot.format()})")
                if (o.room == room) blocking.add("تداخل اتاق «$room» با «${o.course.title}» (${o.slot.format()})")
                o.course.studentIds.filter { it in c.studentIds }.forEach { studentHits.add(it) }
            }
        }
        // هم‌پوشانی با جلسه‌ی دیگرِ همین دوره
        occurrencesOf(c).filter { it.id != sessionId && it.date == date && it.open && it.slot.overlaps(slot) }.forEach {
            blocking.add("هم‌پوشانی با ${it.title} همین دوره")
        }
        if (studentHits.isNotEmpty()) warnings.add("${studentHits.size.fa()} دانشجو هم‌زمان در کلاس دیگری هستند")
        holidayOn(date)?.let { warnings.add("این روز تعطیل است: ${it.title}") }
        return ConflictReport(blocking.distinct(), warnings)
    }

    /* ── mutations: همه String? برمی‌گردانند (null = موفق) ── */

    private fun put(sessionId: String, f: (SessionMeta) -> SessionMeta) {
        meta[sessionId] = f(meta(sessionId))
    }

    private fun courseSession(courseId: String, sessionId: String): Pair<Course, Session>? {
        val c = school.course(courseId) ?: return null
        val s = c.sessions.firstOrNull { it.id == sessionId } ?: return null
        return c to s
    }

    private fun coreStatus(courseId: String, sessionId: String, st: SessionStatus) {
        school.updateCourse(courseId) { cur ->
            cur.copy(sessions = cur.sessions.map { if (it.id == sessionId) it.copy(status = st) else it })
        }
    }

    fun setTopic(courseId: String, sessionId: String, topic: String): String? {
        courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        put(sessionId) { it.copy(topic = topic.trim()) }
        audit.log(AuditCategory.COURSE, "ثبت سرفصل جلسه", "${school.course(courseId)?.title ?: courseId} — ${topic.trim()}")
        return null
    }

    fun setMode(courseId: String, sessionId: String, mode: SessionMode): String? {
        courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        put(sessionId) { it.copy(mode = mode) }
        audit.log(AuditCategory.COURSE, "تغییر نوع جلسه ← ${mode.label}", school.course(courseId)?.title ?: courseId)
        return null
    }

    /** [force]: عبور از مانع تداخل (فقط با courses.conflict.override؛ بررسی مجوز با UI/سرور است) */
    fun reschedule(
        courseId: String, sessionId: String, date: LocalDate, slot: TimeSlot, room: String,
        mode: SessionMode, force: Boolean = false,
    ): String? {
        val (c, s) = courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        if (s.status == SessionStatus.DONE) return "جلسه‌ی برگزارشده قابل جابه‌جایی نیست"
        val rep = conflictsFor(courseId, sessionId, date, slot, room)
        if (rep.blocking.isNotEmpty() && !force) return rep.blocking.first()
        put(sessionId) { it.copy(date = date, slot = slot, room = room, mode = mode) }
        audit.log(
            AuditCategory.COURSE, "جابه‌جایی جلسه", "${c.title} ← ${Jalali.format(date)} ${slot.format()}",
            if (rep.blocking.isNotEmpty()) Tone.Caution else Tone.Neutral,
        )
        return null
    }

    private fun blockState(courseId: String, sessionId: String, st: SessionState, reason: String, fault: NotHeldFault?, verb: String): String? {
        val (c, s) = courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        if (s.status == SessionStatus.DONE) return "جلسه‌ی برگزارشده را نمی‌توان $verb کرد"
        if (reason.trim().length < 4) return "دلیل را بنویسید (حداقل ۴ حرف)"
        put(sessionId) { it.copy(state = st, reason = reason.trim(), fault = fault) }
        coreStatus(courseId, sessionId, SessionStatus.CANCELLED)
        school.updateCourse(courseId) { it.log("$verb جلسه ${Jalali.format(s.date)} — ${reason.trim()} • هم‌اکنون") }
        audit.log(AuditCategory.COURSE, "$verb جلسه", "${c.title} — ${reason.trim()}", Tone.Caution)
        return null
    }

    fun suspend(courseId: String, sessionId: String, reason: String): String? =
        blockState(courseId, sessionId, SessionState.SUSPENDED, reason, null, "تعلیق")

    fun cancel(courseId: String, sessionId: String, reason: String): String? =
        blockState(courseId, sessionId, SessionState.CANCELLED, reason, null, "لغو")

    fun markNotHeld(courseId: String, sessionId: String, reason: String, fault: NotHeldFault): String? =
        blockState(courseId, sessionId, SessionState.NOT_HELD, reason, fault, "ثبت «تشکیل‌نشده» برای")

    /** بازگرداندن جلسه‌ی معلق به «برنامه‌ریزی‌شده» */
    fun restore(courseId: String, sessionId: String): String? {
        val (c, _) = courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        if (meta(sessionId).state != SessionState.SUSPENDED) return "فقط جلسه‌ی معلق قابل بازگرداندن است"
        put(sessionId) { it.copy(state = null, reason = "", fault = null) }
        coreStatus(courseId, sessionId, SessionStatus.PLANNED)
        audit.log(AuditCategory.COURSE, "رفع تعلیق جلسه", c.title)
        return null
    }

    /** جلسه‌ی جبرانی مرتبط با جلسه‌ی تعلیق/لغو/تشکیل‌نشده */
    fun createMakeup(courseId: String, originalId: String, date: LocalDate, slot: TimeSlot, room: String, mode: SessionMode, force: Boolean = false): String? {
        val (c, orig) = courseSession(courseId, originalId) ?: return "جلسه‌ی اصلی پیدا نشد"
        val st = stateOf(c, orig)
        if (st != SessionState.SUSPENDED && st != SessionState.CANCELLED && st != SessionState.NOT_HELD) {
            return "فقط برای جلسه‌ی تعلیق/لغو/تشکیل‌نشده می‌توان جبرانی ساخت"
        }
        if (meta.values.any { it.makeupOf == originalId }) return "برای این جلسه قبلاً جبرانی ساخته شده است"
        val rep = conflictsFor(courseId, null, date, slot, room)
        if (rep.blocking.isNotEmpty() && !force) return rep.blocking.first()
        val id = "$courseId-m${seq++}"
        school.updateCourse(courseId) { cur ->
            cur.copy(sessions = (cur.sessions + Session(id, date, SessionStatus.PLANNED, makeup = true, note = "جبرانی")).sortedBy { it.date })
                .log("ساخت جلسه‌ی جبرانی ${Jalali.format(date)} • هم‌اکنون")
        }
        meta[id] = SessionMeta(mode = mode, slot = slot, room = room, makeupOf = originalId, date = date)
        audit.log(AuditCategory.COURSE, "ساخت جلسه‌ی جبرانی", "${c.title} — ${Jalali.format(date)}")
        return null
    }

    /* ── requests (استاد ← مدیر) ── */

    fun request(courseId: String, sessionId: String, kind: RequestKind, reason: String, byName: String): String? {
        val (c, _) = courseSession(courseId, sessionId) ?: return "جلسه پیدا نشد"
        if (reason.trim().length < 4) return "دلیل را بنویسید (حداقل ۴ حرف)"
        if (requests.any { it.sessionId == sessionId && it.status == RequestStatus.PENDING }) return "برای این جلسه درخواست باز وجود دارد"
        requests.add(0, SessionRequest(nid("rq"), courseId, sessionId, kind, reason.trim(), byName, LocalDateTime.now()))
        audit.log(AuditCategory.COURSE, "درخواست ${kind.label} جلسه", "${c.title} — ${reason.trim()}")
        return null
    }

    fun pendingRequests(): List<SessionRequest> = requests.filter { it.status == RequestStatus.PENDING }

    fun resolve(requestId: String, approve: Boolean, actorName: String): String? {
        val i = requests.indexOfFirst { it.id == requestId }
        if (i < 0) return "درخواست پیدا نشد"
        val r = requests[i]
        if (r.status != RequestStatus.PENDING) return "این درخواست قبلاً بررسی شده است"
        if (approve) {
            val err = when (r.kind) {
                RequestKind.SUSPEND -> suspend(r.courseId, r.sessionId, r.reason)
                RequestKind.CANCEL -> cancel(r.courseId, r.sessionId, r.reason)
            }
            if (err != null) return err
        }
        requests[i] = r.copy(status = if (approve) RequestStatus.APPROVED else RequestStatus.REJECTED, decidedBy = actorName)
        audit.log(AuditCategory.COURSE, if (approve) "تأیید درخواست ${r.kind.label}" else "رد درخواست ${r.kind.label}", r.byName)
        return null
    }

    /* ── CalendarSource ── */

    override fun events(from: LocalDate, to: LocalDate, ctx: StaffCtx): List<CalEvent> {
        val out = mutableListOf<CalEvent>()
        val courses = ctx.courses(school, Perm.COURSES_VIEW, Perm.ATTENDANCE_VIEW)
        courses.forEach { c ->
            occurrencesOf(c).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.forEach { o ->
                val tone = when (o.state) {
                    SessionState.HELD -> Tone.Positive
                    SessionState.IN_PROGRESS -> Tone.Accent
                    SessionState.SUSPENDED -> Tone.Caution
                    SessionState.CANCELLED, SessionState.NOT_HELD -> Tone.Negative
                    SessionState.PLANNED -> Tone.Accent
                }
                out.add(
                    CalEvent(
                        id = "ses-${o.id}", date = o.date, startMin = o.slot.startMin, endMin = o.slot.endMin,
                        title = c.title,
                        subtitle = "${o.title} · ${o.room} · ${o.mode.label}" + if (o.state == SessionState.PLANNED) "" else " · ${o.state.label}",
                        kind = CalKind.SESSION, tone = tone,
                        route = StaffRoute(Routes.CLASS_DETAIL, courseId = c.id, sessionId = o.id),
                    )
                )
            }
        }
        settings.holidays.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.forEach { h ->
            out.add(CalEvent("hol-${h.id}", h.date, null, null, h.title, "تعطیل رسمی", CalKind.HOLIDAY, Tone.Neutral, null))
        }
        return out
    }

    /* ── AttentionSource ── */

    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val out = mutableListOf<AttentionItem>()
        val p = ctx.policy
        if (p.hasOrg(Perm.SESSIONS_SUSPEND) || p.hasOrg(Perm.SESSIONS_CANCEL)) {
            val n = pendingRequests().size
            if (n > 0) out.add(AttentionItem("ses-req", "درخواست تعلیق/لغو جلسه", "${n.fa()} درخواست منتظر تصمیم شماست", Tone.Caution, n, StaffRoute(Routes.SESSIONS, tab = "requests")))
        }
        if (p.hasAnyWide(Perm.SESSIONS_SUSPEND, Perm.SESSIONS_CANCEL)) {
            val visible = school.courses.filter { p.can(Perm.SESSIONS_SUSPEND, it.id) || p.can(Perm.SESSIONS_CANCEL, it.id) }
            val n = visible.sumOf { holidayClashes(it).size }
            if (n > 0) out.add(AttentionItem("ses-hol", "جلسه در روز تعطیل", "${n.fa()} جلسه روی تعطیلات افتاده؛ تعلیق را بررسی کنید", Tone.Caution, n, StaffRoute(Routes.SESSIONS, tab = "holiday")))
        }
        return out
    }

    /* ── seed ── */

    private fun seed() {
        val today = LocalDate.now()
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }

        // سرفصل‌های نمونه برای چند جلسه‌ی ابتدای دوره‌ها
        val topics = mapOf(
            "c1" to listOf("حد و پیوستگی", "مشتق و کاربردها", "انتگرال نامعین", "انتگرال معین", "دنباله و سری", "سری توانی", "معادلات دیفرانسیل مرتبه‌ی اول", "معادلات خطی", "تبدیل لاپلاس", "مرور و حل مسئله"),
            "c2" to listOf("سینماتیک", "دینامیک", "کار و انرژی", "اندازه‌ی حرکت", "نوسان", "موج", "نور هندسی", "الکتروستاتیک"),
            "c3" to listOf("متغیر و نوع داده", "شرط‌ها", "حلقه‌ها", "تابع", "فهرست و دیکشنری", "فایل", "کلاس و شیء", "ماژول‌ها", "استثنا", "پروژه‌ی پایانی"),
        )
        topics.forEach { (cid, list) ->
            school.course(cid)?.sessions?.filter { !it.makeup }?.sortedBy { it.date }?.forEachIndexed { i, s ->
                if (i < list.size) meta[s.id] = SessionMeta(topic = list[i])
            }
        }
        // المپیاد فیزیک کاملاً آنلاین است
        school.course("c2")?.sessions?.forEach { s -> put(s.id) { it.copy(mode = SessionMode.ONLINE) } }
        // یک جلسه‌ی آنلاین برای ریاضی (سومین جلسه‌ی آینده)
        school.course("c1")?.sessions?.filter { it.status == SessionStatus.PLANNED }?.sortedBy { it.date }?.getOrNull(2)?.let { s ->
            put(s.id) { it.copy(mode = SessionMode.ONLINE) }
        }

        // دو جلسه‌ی جبرانی «امروز» تا نمونه همیشه یک جلسه‌ی جاری/نزدیک داشته باشد (نسبت به ساعت اجرا)
        fun makeupToday(courseId: String, startMin: Int, lenMin: Int, mode: SessionMode, topic: String) {
            val c = school.course(courseId) ?: return
            val start = startMin.coerceIn(0, 22 * 60)
            val end = (start + lenMin).coerceAtMost(23 * 60 + 59)
            val id = "$courseId-m${seq++}"
            school.updateCourse(courseId) { cur ->
                cur.copy(sessions = (cur.sessions + Session(id, today, SessionStatus.PLANNED, makeup = true, note = "جبرانی")).sortedBy { it.date })
            }
            meta[id] = SessionMeta(topic = topic, mode = mode, slot = TimeSlot(start, end), room = c.room, makeupOf = null, date = today)
        }
        makeupToday("c1", nowMin - 25, 90, SessionMode.INPERSON, "حل تمرین‌های انتگرال")
        makeupToday("c3", nowMin + 50, 60, SessionMode.ONLINE, "رفع اشکال پروژه")

        // یک درخواست تعلیق در انتظار (برای نمایش جریان استاد ← مدیر)
        school.course("c3")?.sessions?.filter { it.status == SessionStatus.PLANNED && !it.makeup }?.minByOrNull { it.date }?.let { s ->
            requests.add(SessionRequest(nid("rq"), "c3", s.id, RequestKind.SUSPEND, "سفر علمی استاد", "مهندس نیلوفر راد", LocalDateTime.now().minusHours(5)))
        }
    }
}

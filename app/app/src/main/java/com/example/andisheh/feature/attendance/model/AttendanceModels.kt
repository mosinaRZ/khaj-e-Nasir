package com.example.andisheh.feature.attendance.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.andisheh.core.model.AttendanceMark
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.ScoreEntry
import com.example.andisheh.core.model.ScoreTrigger
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.log
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.sessions.model.Occurrence
import com.example.andisheh.feature.sessions.model.SessionState
import com.example.andisheh.feature.sessions.model.SessionStore
import java.time.LocalDate
import java.time.LocalDateTime

/* ═════════════════════════ Models ═════════════════════════
 * حضور و غیاب (spec §۵.۳ و پیوست ب):
 *  • ثبت دستی توسط استاد/مبصر؛ دقیقه‌ی تأخیر از «لحظه‌ی شروع جلسه» شمرده می‌شود و وضعیت مشتق می‌شود:
 *    تا مهلت (پیش‌فرض ۱۵ دقیقه، قابل تنظیم برای هر دوره) = حاضر؛ بیشتر = متأخر؛ علامت «غایب» جداست.
 *  • پیامک غیبت/تأخیر خودکار است و به دانشجو + والد می‌رود؛ پیامک و امتیاز تأخیر فقط برای «متأخر».
 *  • هر ویرایش پس از ثبت دلیل می‌خواهد، نسخه‌ی تازه می‌سازد و امتیاز را با رکورد جبرانی اصلاح می‌کند.
 *  • صف آفلاین: ثبت‌ها ابتدا QUEUED می‌شوند و پس از همگام‌سازی SYNCED (شبیه‌سازی سمت مشتری).
 */

internal enum class AttStatus(val label: String, val tone: Tone, val trigger: ScoreTrigger) {
    PRESENT("حاضر", Tone.Positive, ScoreTrigger.PRESENT),
    LATE("متأخر", Tone.Caution, ScoreTrigger.LATE),
    ABSENT("غایب", Tone.Negative, ScoreTrigger.ABSENT),
}

internal enum class SyncState(val label: String, val tone: Tone) {
    QUEUED("در صف ارسال", Tone.Caution),
    SYNCED("همگام‌شده", Tone.Positive),
}

/** پیش‌نویس یک دانشجو در حین ثبت (قبل از «ثبت نهایی») */
internal data class AttDraft(
    val absent: Boolean = false,
    val lateMin: Int = 0,
    val homework: Boolean = false,
) {
    fun status(grace: Int): AttStatus = when {
        absent -> AttStatus.ABSENT
        lateMin > grace -> AttStatus.LATE
        else -> AttStatus.PRESENT
    }
}

internal data class AttHistory(
    val version: Int,
    val status: AttStatus,
    val lateMin: Int,
    val by: String,
    val at: LocalDateTime,
    val reason: String,
)

internal data class AttRecord(
    val courseId: String,
    val sessionId: String,
    val studentId: String,
    val status: AttStatus,
    val lateMin: Int,
    val homework: Boolean,
    val byName: String,
    val at: LocalDateTime,
    val version: Int = 1,
    val sync: SyncState = SyncState.SYNCED,
    /** نسخه‌های قبلی (جدیدترین اول)؛ خالی = هرگز ویرایش نشده */
    val history: List<AttHistory> = emptyList(),
) {
    val edited: Boolean get() = version > 1
}

/** «فلان جلسه غایب خواهم بود» از طرف والد/دانشجو؛ به استاد نشان داده می‌شود */
internal data class AbsenceNotice(
    val id: String,
    val courseId: String,
    val sessionId: String,
    val studentId: String,
    val byName: String,
    val reason: String,
    val at: LocalDateTime,
    val seen: Boolean = false,
)

internal data class SmsPreview(val students: Int, val parents: Int, val total: Int, val enabled: Boolean)

internal data class SessionTally(val present: Int, val late: Int, val absent: Int) {
    val total: Int get() = present + late + absent
}

/* ═════════════════════════ Store ═════════════════════════ */

internal class AttendanceStore(
    private val school: SchoolStore,
    private val sessions: SessionStore,
    private val audit: StaffAudit,
) : AttentionSource {

    val records = mutableStateListOf<AttRecord>()
    val notices = mutableStateListOf<AbsenceNotice>()

    /** مهلت ورود پیش‌فرض (دقیقه) و استثناهای هر دوره */
    var defaultGrace by mutableStateOf(15)
    val graceOverride = mutableStateMapOf<String, Int>()

    /** شبیه‌سازی قطع اینترنت: ثبت‌ها در صف می‌مانند تا همگام‌سازی شوند */
    var offline by mutableStateOf(false)

    private var seq = 100
    private fun nid(p: String) = "$p${seq++}"

    init { seed() }

    /* ── read ── */

    fun graceFor(courseId: String): Int = graceOverride[courseId] ?: defaultGrace

    fun recordsOf(sessionId: String): List<AttRecord> = records.filter { it.sessionId == sessionId }

    fun recordOf(sessionId: String, studentId: String): AttRecord? =
        records.firstOrNull { it.sessionId == sessionId && it.studentId == studentId }

    fun isRecorded(sessionId: String): Boolean = records.any { it.sessionId == sessionId }

    val queuedCount: Int get() = records.count { it.sync == SyncState.QUEUED }

    fun tally(sessionId: String): SessionTally {
        val rs = recordsOf(sessionId)
        return SessionTally(
            rs.count { it.status == AttStatus.PRESENT },
            rs.count { it.status == AttStatus.LATE },
            rs.count { it.status == AttStatus.ABSENT },
        )
    }

    /** درصد حضور (حاضر + متأخر) یک دانشجو در جلسه‌های ثبت‌شده‌ی دوره؛ null = هنوز داده‌ای نیست */
    fun rateOf(courseId: String, studentId: String): Float? {
        val rs = records.filter { it.courseId == courseId && it.studentId == studentId }
        if (rs.isEmpty()) return null
        return rs.count { it.status != AttStatus.ABSENT }.toFloat() / rs.size
    }

    fun noticesOf(courseId: String): List<AbsenceNotice> =
        notices.filter { it.courseId == courseId }.sortedByDescending { it.at }

    fun noticeOf(sessionId: String, studentId: String): AbsenceNotice? =
        notices.firstOrNull { it.sessionId == sessionId && it.studentId == studentId }

    /** آخرین جلسه‌ی ثبت‌شده‌ی دوره پیش از [occ] (برای «تکرار جلسه‌ی قبل») */
    fun previousRecorded(course: Course, occ: Occurrence): List<AttRecord> {
        val prev = sessions.occurrencesOf(course)
            .filter { it.startsAt.isBefore(occ.startsAt) && isRecorded(it.id) }
            .maxByOrNull { it.startsAt } ?: return emptyList()
        return recordsOf(prev.id)
    }

    /** گیرندگان پیامک غیبت/تأخیر برای پیش‌نویس فعلی: دانشجو (اگر شماره‌ی خودش را دارد) + والدین، بدون تکرار */
    fun previewSms(course: Course, drafts: Map<String, AttDraft>, notifyEnabled: Boolean): SmsPreview {
        val grace = graceFor(course.id)
        val studentPhones = mutableSetOf<String>()
        val parentPhones = mutableSetOf<String>()
        course.studentIds.forEach { sid ->
            val st = (drafts[sid] ?: AttDraft()).status(grace)
            if (st == AttStatus.PRESENT) return@forEach
            val u = school.user(sid) ?: return@forEach
            if (u.hasOwnPhone && u.phone.isNotBlank()) studentPhones.add(u.phone)
            u.familyIds.mapNotNull { school.user(it) }.filter { it.phone.isNotBlank() }.forEach { parentPhones.add(it.phone) }
        }
        parentPhones.removeAll(studentPhones)
        return SmsPreview(studentPhones.size, parentPhones.size, studentPhones.size + parentPhones.size, notifyEnabled)
    }

    /* ── mutations ── */

    private fun marksOf(drafts: Map<String, AttDraft>, grace: Int): Map<String, AttendanceMark> =
        drafts.mapValues { (_, d) -> AttendanceMark(d.status(grace).trigger, d.homework && !d.absent) }

    /**
     * ثبت نهایی حضور و غیاب یک جلسه. امتیاز خودکار با همان مسیر موجود (SchoolStore.applyAttendance)
     * محاسبه می‌شود تا با صفحه‌های رییس یکسان بماند.
     */
    fun submit(course: Course, occ: Occurrence, drafts: Map<String, AttDraft>, byName: String): String? {
        if (!occ.open) return "این جلسه «${occ.state.label}» است و حضور و غیاب ندارد"
        if (isRecorded(occ.id) || occ.state == SessionState.HELD) return "حضور و غیاب این جلسه قبلاً ثبت شده؛ برای تغییر از «ویرایش» استفاده کنید"
        if (occ.startsAt.isAfter(LocalDateTime.now().plusMinutes(30))) return "ثبت حضور و غیاب برای جلسه‌ی آینده ممکن نیست"
        if (course.studentIds.isEmpty()) return "دوره دانشجو ندارد"
        val grace = graceFor(course.id)
        val full = course.studentIds.associateWith { drafts[it] ?: AttDraft() }
        val bad = full.entries.firstOrNull { it.value.lateMin < 0 || it.value.lateMin > 240 }
        if (bad != null) return "دقیقه‌ی تأخیر ${school.user(bad.key)?.name ?: bad.key} نامعتبر است (۰ تا ۲۴۰)"
        val now = LocalDateTime.now()
        val sync = if (offline) SyncState.QUEUED else SyncState.SYNCED
        school.applyAttendance(course.id, occ.id, marksOf(full, grace))
        full.forEach { (sid, d) ->
            records.add(
                AttRecord(
                    course.id, occ.id, sid, d.status(grace), if (d.absent) 0 else d.lateMin, d.homework && !d.absent,
                    byName, now, 1, sync,
                )
            )
        }
        notices.replaceAll { if (it.sessionId == occ.id) it.copy(seen = true) else it }
        val t = tally(occ.id)
        audit.log(
            AuditCategory.COURSE, "ثبت حضور و غیاب",
            "${course.title} — ${occ.title}: ${t.present.fa()} حاضر، ${t.late.fa()} متأخر، ${t.absent.fa()} غایب" +
                if (offline) " (در صف ارسال)" else "",
        )
        return null
    }

    /** ویرایش پس از ثبت: دلیل الزامی؛ امتیاز با رکورد جبرانی اصلاح می‌شود */
    fun edit(course: Course, occ: Occurrence, studentId: String, draft: AttDraft, reason: String, byName: String): String? {
        val old = recordOf(occ.id, studentId) ?: return "رکورد حضور و غیاب پیدا نشد"
        if (reason.trim().length < 4) return "دلیل ویرایش را بنویسید (حداقل ۴ حرف)"
        val grace = graceFor(course.id)
        val st = draft.status(grace)
        val minutes = if (draft.absent) 0 else draft.lateMin
        val hw = draft.homework && !draft.absent
        if (st == old.status && minutes == old.lateMin && hw == old.homework) return "تغییری وارد نشده است"
        val oldDelta = school.deltaFor(course.id, occ.date, AttendanceMark(old.status.trigger, old.homework))
        val newDelta = school.deltaFor(course.id, occ.date, AttendanceMark(st.trigger, hw))
        val diff = newDelta - oldDelta
        if (diff != 0) {
            val entry = ScoreEntry(studentId, diff, "اصلاح حضور و غیاب (${old.status.label} ← ${st.label}): ${reason.trim()}", occ.date)
            school.updateCourse(course.id) { it.copy(scoreLog = listOf(entry) + it.scoreLog) }
        }
        val i = records.indexOf(old)
        records[i] = old.copy(
            status = st, lateMin = minutes, homework = hw, byName = byName, at = LocalDateTime.now(), version = old.version + 1,
            sync = if (offline) SyncState.QUEUED else SyncState.SYNCED,
            history = listOf(AttHistory(old.version, old.status, old.lateMin, old.byName, old.at, reason.trim())) + old.history,
        )
        school.updateCourse(course.id) { it.log("ویرایش حضور و غیاب ${school.user(studentId)?.name ?: studentId} (${occ.title}) • هم‌اکنون") }
        audit.log(
            AuditCategory.COURSE, "ویرایش حضور و غیاب",
            "${school.user(studentId)?.name ?: studentId} — ${course.title}: ${old.status.label} ← ${st.label} (${reason.trim()})",
            Tone.Caution,
        )
        return null
    }

    /** همگام‌سازی صف آفلاین؛ تعداد رکوردهای همگام‌شده */
    fun flushQueue(): Int {
        var n = 0
        for (i in records.indices) {
            if (records[i].sync == SyncState.QUEUED) {
                records[i] = records[i].copy(sync = SyncState.SYNCED)
                n++
            }
        }
        if (n > 0) audit.log(AuditCategory.COURSE, "همگام‌سازی صف حضور و غیاب", "${n.fa()} رکورد")
        return n
    }

    fun setGrace(courseId: String, minutes: Int): String? {
        if (minutes !in 0..60) return "مهلت ورود باید بین ۰ تا ۶۰ دقیقه باشد"
        graceOverride[courseId] = minutes
        audit.log(AuditCategory.COURSE, "تغییر مهلت ورود", "${school.course(courseId)?.title ?: courseId} ← ${minutes.fa()} دقیقه")
        return null
    }

    fun markNoticesSeen(courseId: String) {
        notices.replaceAll { if (it.courseId == courseId) it.copy(seen = true) else it }
    }

    /* ── AttentionSource ── */

    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val out = mutableListOf<AttentionItem>()
        val p = ctx.policy
        val now = LocalDateTime.now()
        val limit = LocalDate.now().minusDays(14)
        var firstMissing: Occurrence? = null
        var missing = 0
        school.courses.filter { p.can(Perm.ATTENDANCE_RECORD, it.id) && !it.paused }.forEach { c ->
            sessions.occurrencesOf(c)
                .filter { it.state == SessionState.PLANNED && it.endsAt.isBefore(now) && !it.date.isBefore(limit) && !isRecorded(it.id) }
                .forEach { o ->
                    missing++
                    if (firstMissing == null || o.startsAt.isBefore(firstMissing!!.startsAt)) firstMissing = o
                }
        }
        val fm = firstMissing
        if (missing > 0 && fm != null) {
            out.add(
                AttentionItem(
                    "att-missing", "حضور و غیاب ثبت‌نشده",
                    "${missing.fa()} جلسه‌ی گذشته بدون حضور و غیاب؛ قدیمی‌ترین: ${fm.course.title}، ${Jalali.format(fm.date)}",
                    Tone.Negative, missing, StaffRoute(Routes.ATTENDANCE, courseId = fm.course.id, sessionId = fm.id),
                )
            )
        }
        val unseen = notices.filter { !it.seen && p.can(Perm.ABSENCE_NOTICES_VIEW, it.courseId) }
        if (unseen.isNotEmpty()) {
            val first = unseen.minByOrNull { it.at }!!
            out.add(
                AttentionItem(
                    "att-notice", "اطلاع غیبت جدید",
                    "${unseen.size.fa()} اطلاع غیبت از والدین/دانشجویان؛ ${school.user(first.studentId)?.name ?: ""} و …",
                    Tone.Caution, unseen.size, StaffRoute(Routes.ATTENDANCE, courseId = first.courseId, sessionId = first.sessionId, tab = "notices"),
                )
            )
        }
        return out
    }

    /* ── seed ── */

    private fun seed() {
        val teacherName = { c: Course -> school.user(c.teacherId)?.name ?: "استاد" }
        listOf("c1", "c3").forEach { cid ->
            val c = school.course(cid) ?: return@forEach
            val done = c.sessions.filter { it.status == SessionStatus.DONE && !it.makeup }.sortedBy { it.date }.takeLast(3)
            done.forEachIndexed { si, s ->
                c.studentIds.forEachIndexed { i, sid ->
                    val k = (i + si * 2) % 5
                    val (st, late) = when (k) {
                        0 -> AttStatus.ABSENT to 0
                        1 -> AttStatus.LATE to 22
                        2 -> AttStatus.PRESENT to 7
                        else -> AttStatus.PRESENT to 0
                    }
                    records.add(
                        AttRecord(
                            cid, s.id, sid, st, late, k == 3, teacherName(c),
                            LocalDateTime.of(s.date, java.time.LocalTime.of(17, 45)), 1, SyncState.SYNCED,
                        )
                    )
                }
            }
            // اطلاع غیبت برای دو جلسه‌ی برنامه‌ریزی‌شده‌ی بعدی
            val upcoming = c.sessions.filter { it.status == SessionStatus.PLANNED && !it.makeup && !it.date.isBefore(LocalDate.now()) }.sortedBy { it.date }
            upcoming.getOrNull(0)?.let { s ->
                c.studentIds.getOrNull(1)?.let { sid ->
                    val parent = school.user(sid)?.familyIds?.firstOrNull()?.let { school.user(it)?.name } ?: school.user(sid)?.name ?: ""
                    notices.add(AbsenceNotice(nid("an"), cid, s.id, sid, parent, "مسافرت خانوادگی", LocalDateTime.now().minusHours(4)))
                }
            }
            upcoming.getOrNull(1)?.let { s ->
                c.studentIds.getOrNull(0)?.let { sid ->
                    notices.add(AbsenceNotice(nid("an"), cid, s.id, sid, school.user(sid)?.name ?: "", "مراجعه‌ی پزشکی", LocalDateTime.now().minusHours(1), seen = true))
                }
            }
        }
    }
}

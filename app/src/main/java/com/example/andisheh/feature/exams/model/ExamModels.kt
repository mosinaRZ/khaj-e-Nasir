package com.example.andisheh.feature.exams.model

import androidx.compose.runtime.mutableStateListOf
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
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDate
import java.time.LocalDateTime

/* ═════════════════════════ Exams ═════════════════════════
 * spec: آزمون. زمان‌بندی با کنترل تعطیلی و هم‌پوشانی (آزمون دیگر همان دوره یا همان سالن)؛
 * لغو به‌جای حذف؛ نمره‌ی آزمون با exams.manage یا grades.record ثبت می‌شود و ویرایش بعدی «دلیل» می‌خواهد.
 */

internal enum class ExamState(val label: String, val tone: Tone) {
    SCHEDULED("برنامه‌ریزی‌شده", Tone.Accent),
    DONE("نمره‌گذاری‌شده", Tone.Positive),
    CANCELLED("لغو‌شده", Tone.Negative),
}

internal data class ExamResult(val studentId: String, val score: Float?, val absent: Boolean, val reason: String = "", val version: Int = 1)

internal data class Exam(
    val id: String,
    val courseId: String,
    val title: String,
    val date: LocalDate,
    val startMin: Int,
    val durationMin: Int,
    val room: String,
    val maxScore: Float,
    val cancelled: Boolean = false,
    val cancelReason: String = "",
    val results: List<ExamResult> = emptyList(),
    val createdBy: String = "",
    val createdAt: LocalDateTime = LocalDateTime.now(),
) {
    val endMin: Int get() = startMin + durationMin
    fun state(): ExamState = when {
        cancelled -> ExamState.CANCELLED
        results.isNotEmpty() -> ExamState.DONE
        else -> ExamState.SCHEDULED
    }
}

internal class ExamStore(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    private val audit: StaffAudit,
) : CalendarSource, AttentionSource {
    val exams = mutableStateListOf<Exam>()
    private var seq = 1
    private fun nid() = "ex${seq++}"

    init { seed() }

    fun examsOf(courseId: String?, includeCancelled: Boolean = true): List<Exam> =
        exams.filter { (courseId == null || it.courseId == courseId) && (includeCancelled || !it.cancelled) }
            .sortedWith(compareBy({ it.date }, { it.startMin }))

    fun exam(id: String?): Exam? = exams.firstOrNull { it.id == id }

    fun average(e: Exam): Float? = e.results.mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    /** هشدارهای هم‌پوشانی (نه خطا): سالن یا دوره */
    fun conflicts(courseId: String, date: LocalDate, startMin: Int, durationMin: Int, room: String, ignoreId: String? = null): List<String> {
        val out = mutableListOf<String>()
        settings.holidays.firstOrNull { it.date == date }?.let { out.add("این روز تعطیل است: ${it.title}") }
        exams.filter { !it.cancelled && it.id != ignoreId && it.date == date }.forEach { o ->
            val overlap = startMin < o.endMin && o.startMin < startMin + durationMin
            if (overlap && o.room == room) out.add("سالن «$room» همزمان برای «${o.title}» رزرو است")
            if (overlap && o.courseId == courseId) out.add("آزمون دیگری از همین دوره همزمان است")
        }
        return out
    }

    fun schedule(courseId: String, title: String, date: LocalDate?, startMin: Int?, durationMin: Int, room: String, maxScore: Float, by: String, force: Boolean = false): String? {
        val c = school.course(courseId) ?: return "دوره پیدا نشد"
        if (title.trim().length < 2) return "عنوان آزمون را بنویسید"
        if (date == null) return "تاریخ معتبر نیست"
        if (date.isBefore(LocalDate.now())) return "تاریخ آزمون نباید گذشته باشد"
        if (startMin == null) return "ساعت شروع معتبر نیست"
        if (durationMin !in 10..360) return "مدت آزمون باید بین ۱۰ تا ۳۶۰ دقیقه باشد"
        if (maxScore <= 0f || maxScore > 100f) return "بیشینه‌ی نمره نامعتبر است"
        val cs = conflicts(courseId, date, startMin, durationMin, room.ifBlank { c.room })
        if (cs.isNotEmpty() && !force) return cs.first()
        exams.add(Exam(nid(), courseId, title.trim(), date, startMin, durationMin, room.ifBlank { c.room }, maxScore, createdBy = by))
        audit.log(AuditCategory.COURSE, "زمان‌بندی آزمون", "${c.title} — ${title.trim()}")
        return null
    }

    fun cancel(id: String, reason: String): String? {
        val i = exams.indexOfFirst { it.id == id }
        if (i < 0) return "آزمون پیدا نشد"
        if (exams[i].results.isNotEmpty()) return "آزمونِ نمره‌گذاری‌شده لغو نمی‌شود"
        if (reason.trim().length < 4) return "دلیل لغو را بنویسید"
        exams[i] = exams[i].copy(cancelled = true, cancelReason = reason.trim())
        audit.log(AuditCategory.COURSE, "لغو آزمون", "${exams[i].title} — ${reason.trim()}", Tone.Caution)
        return null
    }

    /** ثبت اولیه‌ی نتایج (score=null و absent=true: غایب) */
    fun saveResults(id: String, entries: Map<String, Pair<Float?, Boolean>>): String? {
        val i = exams.indexOfFirst { it.id == id }
        if (i < 0) return "آزمون پیدا نشد"
        val e = exams[i]
        if (e.cancelled) return "آزمون لغو شده است"
        if (e.results.isNotEmpty()) return "نتایج قبلاً ثبت شده؛ از ویرایش با دلیل استفاده کنید"
        entries.values.forEach { (s, absent) ->
            if (s != null && (s < 0f || s > e.maxScore)) return "نمره باید بین ۰ و ${e.maxScore.toInt().fa()} باشد"
            if (s == null && !absent) return "برای هر دانشجو نمره یا غیبت ثبت کنید"
        }
        exams[i] = e.copy(results = entries.map { (sid, p) -> ExamResult(sid, if (p.second) null else p.first, p.second) })
        audit.log(AuditCategory.COURSE, "ثبت نتایج آزمون", e.title)
        return null
    }

    fun editResult(id: String, studentId: String, score: Float?, absent: Boolean, reason: String): String? {
        val i = exams.indexOfFirst { it.id == id }
        if (i < 0) return "آزمون پیدا نشد"
        val e = exams[i]
        val ri = e.results.indexOfFirst { it.studentId == studentId }
        if (ri < 0) return "نتیجه‌ای برای ویرایش نیست"
        if (reason.trim().length < 4) return "دلیل ویرایش را بنویسید (حداقل ۴ حرف)"
        if (score != null && (score < 0f || score > e.maxScore)) return "نمره‌ی نامعتبر"
        if (score == null && !absent) return "نمره یا غیبت را مشخص کنید"
        val old = e.results[ri]
        val list = e.results.toMutableList()
        list[ri] = old.copy(score = if (absent) null else score, absent = absent, reason = reason.trim(), version = old.version + 1)
        exams[i] = e.copy(results = list)
        audit.log(AuditCategory.COURSE, "ویرایش نتیجه‌ی آزمون", "${school.user(studentId)?.name ?: studentId} — ${reason.trim()}", Tone.Caution)
        return null
    }

    private fun visibleIds(ctx: StaffCtx): Set<String> =
        ctx.courses(school, Perm.EXAMS_VIEW, Perm.EXAMS_MANAGE, Perm.GRADES_RECORD).map { it.id }.toSet()

    override fun events(from: LocalDate, to: LocalDate, ctx: StaffCtx): List<CalEvent> {
        val ids = visibleIds(ctx)
        return exams.filter { !it.cancelled && it.courseId in ids && !it.date.isBefore(from) && !it.date.isAfter(to) }.map { e ->
            CalEvent("ex-${e.id}", e.date, e.startMin, e.endMin, e.title, "${school.course(e.courseId)?.title ?: ""} · ${e.room}", CalKind.EXAM, Tone.Negative,
                StaffRoute(Routes.EXAMS, courseId = e.courseId, itemId = e.id))
        }
    }

    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val today = LocalDate.now()
        val out = mutableListOf<AttentionItem>()
        val grade = exams.filter { !it.cancelled && it.results.isEmpty() && it.date.isBefore(today) &&
            (ctx.policy.can(Perm.EXAMS_MANAGE, it.courseId) || ctx.policy.can(Perm.GRADES_RECORD, it.courseId)) }
        if (grade.isNotEmpty()) out.add(AttentionItem("exam-grade", "نتیجه‌ی آزمون ثبت نشده", "${grade.size.fa()} آزمون برگزارشده منتظر نمره‌گذاری است", Tone.Negative, grade.size, StaffRoute(Routes.EXAMS)))
        val soon = exams.count { !it.cancelled && it.courseId in visibleIds(ctx) && !it.date.isBefore(today) && !it.date.isAfter(today.plusDays(3)) }
        if (soon > 0) out.add(AttentionItem("exam-soon", "آزمون در ۳ روز آینده", "${soon.fa()} آزمون نزدیک است", Tone.Accent, soon, StaffRoute(Routes.EXAMS)))
        return out
    }

    private fun seed() {
        val today = LocalDate.now()
        fun add(cid: String, t: String, off: Long, start: Int, dur: Int, max: Float = 20f) {
            val c = school.course(cid) ?: return
            exams.add(Exam(nid(), cid, t, today.plusDays(off), start, dur, c.room, max, createdBy = "دکتر سهراب نادری"))
        }
        add("c1", "میان‌ترم ریاضی عمومی", 4, 9 * 60, 90)
        add("c3", "آزمون عملی برنامه‌نویسی", 9, 16 * 60, 120)
        add("c2", "کوییز مکانیک", 2, 10 * 60, 45)
        val c1 = school.course("c1")
        if (c1 != null) {
            exams.add(Exam(nid(), "c1", "آزمون ورودی فصل ۱", today.minusDays(10), 9 * 60, 60, c1.room, 20f,
                results = c1.studentIds.mapIndexed { i, s -> if (i % 7 == 6) ExamResult(s, null, true) else ExamResult(s, 12f + (i * 7) % 8, false) },
                createdBy = "دکتر سهراب نادری"))
            exams.add(Exam(nid(), "c1", "آزمون مرور (برگزارشده)", today.minusDays(2), 9 * 60, 60, c1.room, 20f, createdBy = "دکتر سهراب نادری"))
        }
    }
}

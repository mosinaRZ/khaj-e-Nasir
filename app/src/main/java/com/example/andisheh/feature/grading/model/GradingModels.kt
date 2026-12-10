package com.example.andisheh.feature.grading.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.example.andisheh.core.model.AttendanceMark
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.ScoreEntry
import com.example.andisheh.core.model.ScoreTrigger
import com.example.andisheh.feature.security.model.AuditCategory
import java.time.LocalDate
import java.time.LocalDateTime

/* ═════════════════════════ Grading ═════════════════════════
 * spec: تکلیف و نمره. نمره‌ی ۰ تا [GradingStore.maxScore] (پیش‌فرض ۲۰)؛ ثبت اولیه با grades.record،
 * ویرایش بعد از ثبت فقط با grades.edit و «دلیل» الزامی + تاریخچه‌ی نسخه‌ها؛ هیچ حذف سختی نیست (تکلیف آرشیو می‌شود).
 * ثبت «تحویل داده» برای نخستین‌بار امتیاز تحویل تمرین را در scoreLog دوره می‌نویسد.
 */

internal data class Assignment(
    val id: String,
    val courseId: String,
    val title: String,
    val details: String,
    val due: LocalDate?,
    val sessionId: String?,
    val createdBy: String,
    val createdAt: LocalDate,
    val archived: Boolean = false,
)

internal data class GradeHistory(val version: Int, val score: Float?, val done: Boolean, val by: String, val at: LocalDateTime, val reason: String)

internal data class GradeEntry(
    val assignmentId: String,
    val courseId: String,
    val studentId: String,
    val score: Float?,
    val done: Boolean,
    val note: String,
    val by: String,
    val at: LocalDateTime,
    val version: Int = 1,
    val history: List<GradeHistory> = emptyList(),
) {
    val edited: Boolean get() = version > 1
}

internal class GradingStore(
    private val school: SchoolStore,
    private val audit: StaffAudit,
) : CalendarSource, AttentionSource {

    val assignments = mutableStateListOf<Assignment>()
    val grades = mutableStateListOf<GradeEntry>()
    var maxScore by mutableStateOf(20f)

    private var seq = 100
    private fun nid() = "as${seq++}"

    init { seed() }

    /* ── read ── */
    fun assignmentsOf(courseId: String, includeArchived: Boolean = false): List<Assignment> =
        assignments.filter { it.courseId == courseId && (includeArchived || !it.archived) }.sortedByDescending { it.due ?: it.createdAt }

    fun gradeOf(assignmentId: String, studentId: String): GradeEntry? =
        grades.firstOrNull { it.assignmentId == assignmentId && it.studentId == studentId }

    fun gradesOf(courseId: String, studentId: String): List<GradeEntry> =
        grades.filter { it.courseId == courseId && it.studentId == studentId }

    fun gradedCount(assignmentId: String): Int = grades.count { it.assignmentId == assignmentId }

    /** میانگین نمره‌ها (در مقیاس max)؛ null = نمره‌ای ثبت نشده */
    fun averageOf(courseId: String, studentId: String? = null): Float? {
        val xs = grades.filter { it.courseId == courseId && (studentId == null || it.studentId == studentId) }.mapNotNull { it.score }
        return if (xs.isEmpty()) null else xs.sum() / xs.size
    }

    fun distribution(courseId: String): List<Int> {
        val xs = grades.filter { it.courseId == courseId }.mapNotNull { it.score }
        val buckets = IntArray(5)
        xs.forEach { s ->
            val r = s / maxScore
            buckets[when { r < 0.5f -> 0; r < 0.65f -> 1; r < 0.8f -> 2; r < 0.9f -> 3; else -> 4 }]++
        }
        return buckets.toList()
    }

    /* ── write ── */
    fun addAssignment(courseId: String, title: String, details: String, due: LocalDate?, sessionId: String?, by: String): String? {
        val c = school.course(courseId) ?: return "دوره پیدا نشد"
        if (title.trim().length < 3) return "عنوان تکلیف را بنویسید"
        if (due != null && due.isBefore(LocalDate.now().minusDays(1))) return "مهلت نمی‌تواند در گذشته باشد"
        assignments.add(0, Assignment(nid(), courseId, title.trim(), details.trim(), due, sessionId, by, LocalDate.now()))
        audit.log(AuditCategory.COURSE, "ساخت تکلیف", "${c.title} — ${title.trim()}")
        return null
    }

    fun updateAssignment(id: String, title: String, details: String, due: LocalDate?): String? {
        val i = assignments.indexOfFirst { it.id == id }
        if (i < 0) return "تکلیف پیدا نشد"
        if (title.trim().length < 3) return "عنوان تکلیف را بنویسید"
        assignments[i] = assignments[i].copy(title = title.trim(), details = details.trim(), due = due)
        audit.log(AuditCategory.COURSE, "ویرایش تکلیف", title.trim())
        return null
    }

    fun archive(id: String, by: String): String? {
        val i = assignments.indexOfFirst { it.id == id }
        if (i < 0) return "تکلیف پیدا نشد"
        assignments[i] = assignments[i].copy(archived = !assignments[i].archived)
        audit.log(AuditCategory.COURSE, if (assignments[i].archived) "آرشیو تکلیف" else "بازگردانی تکلیف", assignments[i].title)
        return null
    }

    private fun checkScore(score: Float?): String? {
        if (score != null && (score < 0f || score > maxScore)) return "نمره باید بین ۰ و ${maxScore.toInt().fa()} باشد"
        return null
    }

    fun record(assignmentId: String, studentId: String, score: Float?, done: Boolean, note: String, by: String): String? {
        val a = assignments.firstOrNull { it.id == assignmentId } ?: return "تکلیف پیدا نشد"
        checkScore(score)?.let { return it }
        if (gradeOf(assignmentId, studentId) != null) return "نمره‌ی این دانشجو قبلاً ثبت شده؛ برای تغییر از «ویرایش» با دلیل استفاده کنید"
        if (score != null && !done) return "نمره برای تکلیف تحویل‌نشده ثبت نمی‌شود"
        grades.add(GradeEntry(assignmentId, a.courseId, studentId, score, done, note.trim(), by, LocalDateTime.now()))
        if (done) {
            val today = LocalDate.now()
            val delta = school.deltaFor(a.courseId, today, AttendanceMark(ScoreTrigger.HOMEWORK))
            school.updateCourse(a.courseId) { cur ->
                cur.copy(scoreLog = listOf(ScoreEntry(studentId, delta, "تحویل تمرین: ${a.title}", today)) + cur.scoreLog)
            }
        }
        audit.log(AuditCategory.COURSE, "ثبت نمره", "${school.user(studentId)?.name ?: studentId} — ${a.title}")
        return null
    }

    fun edit(assignmentId: String, studentId: String, score: Float?, done: Boolean, note: String, reason: String, by: String): String? {
        val i = grades.indexOfFirst { it.assignmentId == assignmentId && it.studentId == studentId }
        if (i < 0) return "نمره‌ای برای ویرایش وجود ندارد"
        if (reason.trim().length < 4) return "دلیل ویرایش را بنویسید (حداقل ۴ حرف)"
        checkScore(score)?.let { return it }
        if (score != null && !done) return "نمره برای تکلیف تحویل‌نشده ثبت نمی‌شود"
        val old = grades[i]
        val h = GradeHistory(old.version, old.score, old.done, old.by, old.at, reason.trim())
        grades[i] = old.copy(score = score, done = done, note = note.trim(), by = by, at = LocalDateTime.now(), version = old.version + 1, history = old.history + h)
        audit.log(AuditCategory.COURSE, "ویرایش نمره", "${school.user(studentId)?.name ?: studentId} — ${reason.trim()}", Tone.Caution)
        return null
    }

    /* ── CalendarSource ── */
    override fun events(from: LocalDate, to: LocalDate, ctx: StaffCtx): List<CalEvent> {
        val visible = ctx.courses(school, Perm.ASSIGNMENTS_VIEW, Perm.ASSIGNMENTS_MANAGE).map { it.id }.toSet()
        return assignments.filter { !it.archived && it.courseId in visible && it.due != null && !it.due.isBefore(from) && !it.due.isAfter(to) }.map { a ->
            CalEvent(
                "as-${a.id}", a.due!!, null, null, a.title, school.course(a.courseId)?.title ?: "",
                CalKind.DEADLINE, Tone.Caution, StaffRoute(Routes.GRADING, courseId = a.courseId, itemId = a.id),
            )
        }
    }

    /* ── AttentionSource ── */
    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val mine = school.courses.filter { ctx.policy.can(Perm.GRADES_RECORD, it.id) }
        var open = 0
        mine.forEach { c ->
            assignmentsOf(c.id).filter { it.due != null && it.due.isBefore(LocalDate.now()) }.forEach { a ->
                if (gradedCount(a.id) < c.studentIds.size) open++
            }
        }
        if (open == 0) return emptyList()
        return listOf(AttentionItem("grade-open", "نمره‌گذاری ناتمام", "${open.fa()} تکلیف با مهلت گذشته هنوز نمره‌ی کامل ندارد", Tone.Caution, open, StaffRoute(Routes.GRADING, tab = "ledger")))
    }

    /* ── seed ── */
    private fun seed() {
        val today = LocalDate.now()
        fun add(cid: String, title: String, details: String, dueOffset: Long): String {
            val id = nid()
            assignments.add(Assignment(id, cid, title, details, today.plusDays(dueOffset), null, "دکتر سهراب نادری", today.minusDays(14)))
            return id
        }
        val a1 = add("c1", "سری تمرین انتگرال ۳", "مسائل ۱ تا ۱۲ فصل ۵", -6)
        val a2 = add("c1", "کوییز حد و پیوستگی", "کوییز کتبی کوتاه", -13)
        add("c1", "سری تمرین سری‌ها", "مسائل فصل ۶", 5)
        val a4 = add("c3", "پروژه‌ی کوچک فایل", "خواندن و نوشتن CSV", -3)
        add("c3", "تمرین کلاس و شیء", "طراحی سه کلاس مرتبط", 7)
        add("c2", "حل مسئله‌ی دینامیک", "پنج مسئله‌ی المپیادی", 3)
        val now = LocalDateTime.now()
        school.course("c1")?.studentIds?.forEachIndexed { i, sid ->
            val s1 = (13f + (i * 3) % 7).coerceAtMost(20f)
            grades.add(GradeEntry(a2, "c1", sid, s1, true, "", "دکتر سهراب نادری", now.minusDays(12)))
            if (i % 4 != 3) grades.add(GradeEntry(a1, "c1", sid, (11f + (i * 5) % 9).coerceAtMost(20f), true, "", "دکتر سهراب نادری", now.minusDays(5)))
        }
        school.course("c3")?.studentIds?.forEachIndexed { i, sid ->
            if (i % 3 != 2) grades.add(GradeEntry(a4, "c3", sid, (14f + (i * 2) % 6).coerceAtMost(20f), true, "", "مهندس نیلوفر راد", now.minusDays(2)))
        }
    }
}

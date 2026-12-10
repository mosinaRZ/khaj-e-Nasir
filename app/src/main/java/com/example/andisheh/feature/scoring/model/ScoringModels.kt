package com.example.andisheh.feature.scoring.model

import androidx.compose.runtime.mutableStateListOf
import com.example.andisheh.core.access.StaffAudit
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.ScoreEntry
import com.example.andisheh.core.model.ScoreEvent
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDate
import kotlin.math.roundToInt

/* ═════════════════════════ Models ═════════════════════════
 * امتیازدهی دستی و لیدربورد (spec §۵.۵ و پیوست ب).
 *  • دفتر append-only: هیچ ردیفی حذف نمی‌شود؛ خنثی‌سازی = ردیف جبرانی منفی + علامت «خنثی‌شده».
 *  • ثبت‌های خودکار (حضور، تکلیف) در Course.scoreLog‌اند و اینجا فقط خوانده می‌شوند (خنثی‌سازی آن‌ها هم یک ردیف دستی جبرانی است).
 *  • مجموع هر فرد = scoreLog + ردیف‌های دستی (شامل جبرانی‌ها)؛ لیدربورد از روی همین دفتر محاسبه می‌شود.
 *  • دلیل: برای امتیاز منفی اجباری، برای مثبت اختیاری. ضریب رویداد روی امتیاز مثبت اعمال و در ردیف ذخیره می‌شود.
 */

internal enum class ScoreSource(val label: String) {
    AUTO("خودکار"), MANUAL("دستی"), REVERSAL("خنثی‌سازی")
}

internal data class ScoreRow(
    val id: String,
    val courseId: String,
    val studentId: String,
    val delta: Int,
    val reason: String,
    val date: LocalDate,
    val source: ScoreSource,
    val byName: String,
    val reversed: Boolean = false,
    val reversalOf: String? = null,
    val multiplier: Float = 1f,
)

internal enum class BoardRange(val label: String) { TERM("ترم جاری"), ALL("کل") }

internal data class RankRow(val studentId: String, val name: String, val total: Int, val rank: Int)

internal data class QuickTemplate(val title: String, val delta: Int)

internal const val MAX_MANUAL_DELTA = 50

internal class ScoringStore(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    private val audit: StaffAudit,
) {
    /** ردیف‌های دستی + جبرانی (منبع حقیقت برای ثبت‌های کارکنان) */
    val given = mutableStateListOf<ScoreRow>()

    /** کلید ردیف‌های خودکاری که خنثی شده‌اند */
    val reversedAuto = mutableStateListOf<String>()

    val templates = mutableStateListOf(
        QuickTemplate("مشارکت فعال", 1),
        QuickTemplate("کمک به هم‌کلاسی", 2),
        QuickTemplate("بی‌نظمی", -1),
    )

    private var seq = 4000
    private fun nid(p: String) = "$p${seq++}"

    init { seed() }

    /* ── ledger ── */

    private fun autoKey(e: ScoreEntry, n: Int) = "a|${e.studentId}|${e.date}|${e.delta}|${e.reason}|$n"

    fun autoRows(courseId: String): List<ScoreRow> {
        val c = school.course(courseId) ?: return emptyList()
        val seen = mutableMapOf<String, Int>()
        return c.scoreLog.map { e ->
            val base = "${e.studentId}|${e.date}|${e.delta}|${e.reason}"
            val n = seen[base] ?: 0
            seen[base] = n + 1
            val key = autoKey(e, n)
            ScoreRow(key, courseId, e.studentId, e.delta, e.reason, e.date, ScoreSource.AUTO, "سامانه", key in reversedAuto)
        }
    }

    /** دفتر یک دوره (یا همه‌ی دوره‌ها)، جدیدترین بالا */
    fun ledger(courseId: String?, studentId: String? = null): List<ScoreRow> {
        val ids = if (courseId != null) listOf(courseId) else school.courses.map { it.id }
        val rows = ids.flatMap { autoRows(it) } + given.filter { it.courseId in ids }
        return rows.filter { studentId == null || it.studentId == studentId }.sortedByDescending { it.date }
    }

    fun totalFor(courseId: String, studentId: String): Int {
        val c = school.course(courseId) ?: return 0
        return c.scoreOf(studentId) + given.filter { it.courseId == courseId && it.studentId == studentId }.sumOf { it.delta }
    }

    fun totalAll(studentId: String): Int = school.courses.sumOf { totalFor(it.id, studentId) }

    /* ── give / reverse ── */

    fun activeEvents(courseId: String?, today: LocalDate = LocalDate.now()): List<ScoreEvent> =
        school.events.filter { e -> e.enabled && (courseId == null || e.activeOn(today, courseId)) && !today.isBefore(e.start) && !today.isAfter(e.end) }

    /** ضریب مؤثر امروز برای یک دوره (فقط امتیاز مثبت) */
    fun multiplier(courseId: String): Float = school.multiplierFor(courseId, LocalDate.now())

    fun effective(courseId: String, delta: Int): Int =
        if (delta > 0) (delta * multiplier(courseId)).roundToInt() else delta

    fun give(courseId: String, studentIds: Collection<String>, delta: Int, reason: String, byName: String): String? {
        val c = school.course(courseId) ?: return "دوره پیدا نشد"
        if (studentIds.isEmpty()) return "دست‌کم یک دانشجو را انتخاب کنید"
        if (delta == 0) return "مقدار امتیاز نمی‌تواند صفر باشد"
        if (delta > MAX_MANUAL_DELTA || delta < -MAX_MANUAL_DELTA) return "هر ثبت دستی حداکثر ${MAX_MANUAL_DELTA.fa()} امتیاز (مثبت یا منفی) است"
        if (delta < 0 && reason.trim().length < 3) return "برای امتیاز منفی، دلیل لازم است"
        val outside = studentIds.firstOrNull { it !in c.studentIds }
        if (outside != null) return "${school.user(outside)?.name ?: outside} عضو این دوره نیست"
        val mult = if (delta > 0) multiplier(courseId) else 1f
        val applied = effective(courseId, delta)
        val today = LocalDate.now()
        val text = reason.trim().ifEmpty { if (delta > 0) "امتیاز مثبت" else "امتیاز منفی" }
        studentIds.forEach { sid ->
            given.add(0, ScoreRow(nid("s"), courseId, sid, applied, text, today, ScoreSource.MANUAL, byName, multiplier = mult))
        }
        audit.log(
            AuditCategory.COURSE, "ثبت امتیاز دستی",
            "${c.title}: ${studentIds.size.fa()} نفر ← ${if (applied > 0) "+" else ""}${applied.fa()} — $text",
            if (applied < 0) Tone.Caution else Tone.Neutral,
        )
        return null
    }

    /** خنثی‌سازی یک ردیف (دستی یا خودکار) با ردیف جبرانی؛ حذف سخت وجود ندارد */
    fun reverse(rowId: String, reason: String, byName: String): String? {
        if (reason.trim().length < 4) return "دلیل خنثی‌سازی را بنویسید (حداقل ۴ حرف)"
        val manual = given.indexOfFirst { it.id == rowId }
        val row: ScoreRow = if (manual >= 0) given[manual]
        else {
            val cid = rowId.split("|").getOrNull(1)?.let { sid -> school.courses.firstOrNull { c -> c.scoreLog.any { it.studentId == sid } }?.id }
            val all = school.courses.flatMap { autoRows(it.id) }
            all.firstOrNull { it.id == rowId } ?: return if (cid == null) "ردیف پیدا نشد" else "ردیف پیدا نشد"
        }
        if (row.source == ScoreSource.REVERSAL) return "ردیف جبرانی را نمی‌توان دوباره خنثی کرد"
        if (row.reversed) return "این ردیف قبلاً خنثی شده است"
        if (row.delta == 0) return "ردیف بدون امتیاز است"
        if (manual >= 0) given[manual] = row.copy(reversed = true) else reversedAuto.add(rowId)
        given.add(0, ScoreRow(nid("s"), row.courseId, row.studentId, -row.delta, "خنثی‌سازی: ${row.reason} — ${reason.trim()}", LocalDate.now(), ScoreSource.REVERSAL, byName, reversalOf = rowId))
        audit.log(
            AuditCategory.COURSE, "خنثی‌سازی امتیاز",
            "${school.user(row.studentId)?.name ?: row.studentId}: ${(-row.delta).fa()} — ${reason.trim()}", Tone.Caution,
        )
        return null
    }

    /* ── leaderboard (کل آموزشگاه؛ رتبه‌ی مشترک ۱،۱،۳) ── */

    private fun inRange(d: LocalDate, range: BoardRange): Boolean {
        if (range == BoardRange.ALL) return true
        val t = settings.currentTerm() ?: return true
        return t.contains(d)
    }

    fun rankTotals(range: BoardRange, courseId: String?): Map<String, Int> {
        val courses = school.courses.filter { courseId == null || it.id == courseId }
        val totals = mutableMapOf<String, Int>()
        courses.forEach { c ->
            c.studentIds.forEach { sid -> totals[sid] = totals[sid] ?: 0 }
            c.scoreLog.filter { inRange(it.date, range) }.forEach { e -> totals[e.studentId] = (totals[e.studentId] ?: 0) + e.delta }
        }
        given.filter { g -> courses.any { it.id == g.courseId } && inRange(g.date, range) }.forEach { g ->
            totals[g.studentId] = (totals[g.studentId] ?: 0) + g.delta
        }
        return totals
    }

    fun leaderboard(range: BoardRange, courseId: String?): List<RankRow> {
        val sorted = rankTotals(range, courseId).entries
            .map { (sid, total) -> Triple(sid, school.user(sid)?.name ?: sid, total) }
            .sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.second })
        val out = mutableListOf<RankRow>()
        sorted.forEachIndexed { i, t ->
            val rank = if (i > 0 && sorted[i - 1].third == t.third) out[i - 1].rank else i + 1
            out.add(RankRow(t.first, t.second, t.third, rank))
        }
        return out
    }

    fun average(rows: List<RankRow>): Float = if (rows.isEmpty()) 0f else rows.sumOf { it.total }.toFloat() / rows.size

    /* ── seed ── */

    private fun seed() {
        val today = LocalDate.now()
        fun row(c: String, s: String, d: Int, reason: String, ago: Long, by: String, mult: Float = 1f) =
            ScoreRow(nid("s"), c, s, d, reason, today.minusDays(ago), ScoreSource.MANUAL, by, multiplier = mult)
        given.addAll(
            listOf(
                row("c3", "u2", 2, "کمک به هم‌کلاسی", 3, "مهندس نیلوفر راد"),
                row("c3", "u3", 1, "مشارکت فعال", 3, "مهندس نیلوفر راد"),
                row("c3", "u4", 2, "کمک به هم‌کلاسی", 10, "مهندس نیلوفر راد"),
                row("c2", "u1", 2, "مشارکت فعال", 1, "دکتر آرش منصوری", 2f),
                row("c2", "u2", 2, "حل مسئله‌ی چالشی", 1, "دکتر آرش منصوری", 2f),
                row("c1", "u3", -1, "بی‌نظمی در کلاس", 5, "دکتر سهراب نادری"),
                row("c1", "u4", 1, "مشارکت فعال", 6, "دکتر سهراب نادری"),
                row("c5", "u3", 3, "رتبه‌ی اول مسابقه‌ی داخلی", 20, "دکتر سهراب نادری"),
            )
        )
        // یک جفت نمونه‌ی خنثی‌سازی (اشتباه ثبت و اصلاح)
        val wrong = row("c1", "u4", -2, "ثبت اشتباه", 4, "دکتر سهراب نادری").copy(reversed = true)
        given.add(wrong)
        given.add(
            ScoreRow(nid("s"), "c1", "u4", 2, "خنثی‌سازی: ثبت اشتباه — دانشجوی دیگری مدنظر بود", today.minusDays(4), ScoreSource.REVERSAL, "دکتر سهراب نادری", reversalOf = wrong.id)
        )
    }
}

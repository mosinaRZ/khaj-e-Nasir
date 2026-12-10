package com.example.andisheh.core.model

import androidx.compose.runtime.mutableStateListOf
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/* ═════════════════════════ Constants ═════════════════════════ */

/** index 0 = شنبه ... 6 = جمعه */
internal val WEEK = listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")
internal val TEACHING_DAYS = 0..5

internal data class RbacRole(val id: String, val label: String)

internal val RBAC_ROLES = listOf(
    RbacRole("student", "دانشجو"),
    RbacRole("parent", "والد"),
    RbacRole("teacher", "مدرس"),
    RbacRole("assistant", "پشتیبان"),
    RbacRole("manager", "مدیر"),
    RbacRole("accountant", "حسابدار"),
    RbacRole("secretary", "منشی"),
)

internal fun roleLabel(id: String) = RBAC_ROLES.firstOrNull { it.id == id }?.label ?: id

internal val CATEGORIES = listOf("ریاضی", "فیزیک", "برنامه‌نویسی", "رباتیک")

/* ═════════════════════════ Jalali calendar ═════════════════════════ */

internal object Jalali {
    fun fromGregorian(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
        val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
        return Triple(jy, jm, jd)
    }

    fun toDate(jy: Int, jm: Int, jd: Int): LocalDate {
        val jy2 = jy + 1595
        var days = -355668 + 365 * jy2 + (jy2 / 33) * 8 + ((jy2 % 33) + 3) / 4 + jd +
            if (jm < 7) (jm - 1) * 31 else (jm - 7) * 30 + 186
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days--
            gy += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val leap = (gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0
        val sal = intArrayOf(0, 31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var gm = 0
        while (gm < 13 && gd > sal[gm]) {
            gd -= sal[gm]
            gm++
        }
        return LocalDate.of(gy, gm, gd)
    }

    fun fromDate(d: LocalDate) = fromGregorian(d.year, d.monthValue, d.dayOfMonth)

    fun format(d: LocalDate): String {
        val (y, m, dd) = fromDate(d)
        return String.format(Locale.US, "%04d/%02d/%02d", y, m, dd).toFa()
    }

    /** "۱۴۰۵/۰۹/۱۵" یا "1405/09/15" */
    fun parse(s: String): LocalDate? {
        val p = normalizeFa(s).trim().split("/")
        if (p.size != 3) return null
        val y = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        val d = p[2].toIntOrNull() ?: return null
        if (y !in 1300..1500 || m !in 1..12 || d !in 1..31) return null
        return try {
            val date = toDate(y, m, d)
            if (fromDate(date) == Triple(y, m, d)) date else null
        } catch (e: Exception) {
            null
        }
    }

    /** 0 = شنبه ... 6 = جمعه */
    fun weekdayIndex(d: LocalDate): Int = (d.dayOfWeek.value + 1) % 7

    fun label(d: LocalDate) = "${format(d)} ${WEEK[weekdayIndex(d)]}"
}

/* ═════════════════════════ Users ═════════════════════════ */

internal data class Device(val id: String, val name: String, val code: String, val lastSeen: String)

internal enum class AccountStatus(val label: String, val tone: Tone) {
    ACTIVE("فعال", Tone.Positive),
    LOCKED("قفل‌شده", Tone.Negative),
    UNACTIVATED("فعال‌نشده", Tone.Caution),
}

internal data class AppUser(
    val id: String,
    val name: String,
    val roles: List<String>,
    val nationalId: String,
    val birthdate: String,
    val phone: String,
    val hasOwnPhone: Boolean,
    val status: AccountStatus,
    val online: Boolean,
    val familyIds: List<String>,
    val devices: List<Device>,
    val audit: List<String>,
)

internal fun AppUser.log(msg: String) = copy(audit = listOf(msg) + audit)

internal fun isValidIranianNationalId(code: String): Boolean {
    if (!Regex("^\\d{10}$").matches(code)) return false
    if (code.all { it == code[0] }) return false
    val check = code[9].digitToInt()
    val sum = code.take(9).mapIndexed { i, c -> c.digitToInt() * (10 - i) }.sum()
    val rem = sum % 11
    return if (rem < 2) check == rem else check == 11 - rem
}

/* ═════════════════════════ Courses ═════════════════════════ */

internal data class TimeSlot(val startMin: Int, val endMin: Int) {
    fun overlaps(o: TimeSlot) = startMin < o.endMin && o.startMin < endMin
    fun format(): String = "${fmt(startMin)} – ${fmt(endMin)}".toFa()

    private fun fmt(m: Int) = String.format(Locale.US, "%02d:%02d", m / 60, m % 60)

    companion object {
        fun parse(s: String): TimeSlot? {
            val n = normalizeFa(s).replace("–", "-").replace("تا", "-").replace(" ", "")
            val parts = n.split("-")
            if (parts.size != 2) return null
            val a = hm(parts[0]) ?: return null
            val b = hm(parts[1]) ?: return null
            return if (b > a) TimeSlot(a, b) else null
        }

        private fun hm(s: String): Int? {
            val p = s.split(":")
            if (p.size != 2) return null
            val h = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }
    }
}

internal enum class SessionStatus(val label: String, val tone: Tone) {
    PLANNED("برنامه‌ریزی‌شده", Tone.Neutral),
    DONE("برگزار شد", Tone.Positive),
    CANCELLED("لغو شد", Tone.Negative),
}

internal data class Session(
    val id: String,
    val date: LocalDate,
    val status: SessionStatus = SessionStatus.PLANNED,
    val makeup: Boolean = false,
    val note: String = "",
)

internal enum class ScoreTrigger(val label: String) {
    PRESENT("حضور به‌موقع"), LATE("تأخیر"), ABSENT("غیبت"), HOMEWORK("تحویل تمرین")
}

internal data class ScoreRule(val trigger: ScoreTrigger, val points: Int, val enabled: Boolean = true)

internal data class ScoreEvent(
    val id: String,
    val title: String,
    val multiplier: Float,
    val start: LocalDate,
    val end: LocalDate,
    val courseId: String?,   // null = همه دوره‌ها
    val enabled: Boolean = true,
) {
    fun activeOn(d: LocalDate, cid: String) =
        enabled && !d.isBefore(start) && !d.isAfter(end) && (courseId == null || courseId == cid)
}

internal data class ScoreEntry(val studentId: String, val delta: Int, val reason: String, val date: LocalDate)

internal data class AttendanceMark(val status: ScoreTrigger = ScoreTrigger.PRESENT, val homework: Boolean = false)

internal enum class CourseStatus(val label: String, val tone: Tone) {
    RUNNING("در حال برگزاری", Tone.Positive),
    ENROLLING("ثبت‌نام باز", Tone.Accent),
    FULL("ظرفیت تکمیل", Tone.Caution),
    PAUSED("متوقف‌شده", Tone.Negative),
    ENDED("پایان‌یافته", Tone.Neutral),
}

internal data class Course(
    val id: String,
    val title: String,
    val category: String,
    val teacherId: String,
    val monitorId: String?,
    val days: List<Int>,
    val slot: TimeSlot,
    val room: String,
    val capacity: Int,
    val studentIds: List<String>,
    val startDate: LocalDate,
    val totalSessions: Int,
    val sessions: List<Session>,
    val paused: Boolean = false,
    val registrationOpen: Boolean = true,
    val scoreLog: List<ScoreEntry> = emptyList(),
    val audit: List<String> = emptyList(),
) {
    val doneCount: Int get() = sessions.count { it.status == SessionStatus.DONE }
    val liveCount: Int get() = sessions.count { it.status != SessionStatus.CANCELLED }
    val firstDate: LocalDate get() = sessions.minOfOrNull { it.date } ?: startDate
    val lastDate: LocalDate get() = sessions.maxOfOrNull { it.date } ?: startDate
    val fillRatio: Float get() = if (capacity == 0) 0f else (studentIds.size.toFloat() / capacity).coerceIn(0f, 1f)
    val sessionRatio: Float get() = if (liveCount == 0) 0f else (doneCount.toFloat() / liveCount).coerceIn(0f, 1f)
    val status: CourseStatus
        get() = when {
            paused -> CourseStatus.PAUSED
            liveCount > 0 && doneCount >= liveCount -> CourseStatus.ENDED
            studentIds.size >= capacity -> CourseStatus.FULL
            doneCount == 0 -> CourseStatus.ENROLLING
            else -> CourseStatus.RUNNING
        }

    fun scoreOf(studentId: String) = scoreLog.filter { it.studentId == studentId }.sumOf { it.delta }
}

internal fun Course.log(msg: String) = copy(audit = listOf(msg) + audit)

internal fun generateSessions(start: LocalDate, days: List<Int>, count: Int, idPrefix: String): List<Session> {
    if (days.isEmpty() || count <= 0) return emptyList()
    val out = mutableListOf<Session>()
    var d = start
    var guard = 0
    while (out.size < count && guard < 1500) {
        if (Jalali.weekdayIndex(d) in days) out.add(Session("$idPrefix-${out.size + 1}", d))
        d = d.plusDays(1)
        guard++
    }
    return out
}

/** بازتولید جلسات برنامه‌ریزی‌شده پس از تغییر الگو؛ جلسات برگزارشده/لغوشده/جبرانی حفظ می‌شوند */
internal fun rescheduled(c: Course, today: LocalDate): Course {
    val keep = c.sessions.filter { it.status != SessionStatus.PLANNED || it.makeup }
    val regularDone = c.sessions.count { it.status == SessionStatus.DONE && !it.makeup }
    val need = (c.totalSessions - regularDone).coerceAtLeast(0)
    val lastKept = keep.filter { !it.makeup }.maxOfOrNull { it.date }
    var from = if (c.startDate.isAfter(today)) c.startDate else today
    if (lastKept != null && !lastKept.isBefore(from)) from = lastKept.plusDays(1)
    val gen = generateSessions(from, c.days, need, c.id + "r" + System.currentTimeMillis().toString().takeLast(4))
    return c.copy(sessions = (keep + gen).sortedBy { it.date })
}

internal fun fmtMult(f: Float): String {
    val s = if (f == f.toInt().toFloat()) f.toInt().toString() else String.format(Locale.US, "%.1f", f).replace('.', '٫')
    return "×" + s.toFa()
}

/* ═════════════════════════ Store ═════════════════════════ */

internal class SchoolStore {
    val users = mutableStateListOf<AppUser>()
    val courses = mutableStateListOf<Course>()
    val rules = mutableStateListOf<ScoreRule>()
    val events = mutableStateListOf<ScoreEvent>()

    init { seed() }

    /* ── lookup ── */
    fun user(id: String?): AppUser? = users.firstOrNull { it.id == id }
    fun course(id: String?): Course? = courses.firstOrNull { it.id == id }
    fun students() = users.filter { "student" in it.roles }
    fun teachers() = users.filter { "teacher" in it.roles }
    fun coursesOf(userId: String) = courses.filter { userId in it.studentIds }

    fun updateUser(id: String, f: (AppUser) -> AppUser) {
        val i = users.indexOfFirst { it.id == id }
        if (i >= 0) users[i] = f(users[i])
    }

    fun updateCourse(id: String, f: (Course) -> Course) {
        val i = courses.indexOfFirst { it.id == id }
        if (i >= 0) courses[i] = f(courses[i])
    }

    /* ── conflicts ── */
    fun clash(a: Course, b: Course): Boolean =
        a.id != b.id &&
            a.days.any { it in b.days } &&
            a.slot.overlaps(b.slot) &&
            !a.firstDate.isAfter(b.lastDate) && !b.firstDate.isAfter(a.lastDate)

    fun studentClashes(userId: String, c: Course) = coursesOf(userId).filter { !it.paused && clash(it, c) }
    fun teacherClashes(c: Course) = courses.filter { !it.paused && it.teacherId == c.teacherId && clash(it, c) }
    fun roomClashes(c: Course) = courses.filter { !it.paused && it.room == c.room && clash(it, c) }

    /** همه تداخل‌های یک دوره (برای ساخت/ویرایش). خروجی خالی = بدون تداخل */
    fun conflictMessages(c: Course, checkStudents: Boolean): List<String> {
        val out = mutableListOf<String>()
        teacherClashes(c).forEach { out.add("تداخل مدرس با دوره «${it.title}»") }
        roomClashes(c).forEach { out.add("تداخل مکان (${c.room}) با دوره «${it.title}»") }
        if (checkStudents) {
            c.studentIds.forEach { sid ->
                val cl = studentClashes(sid, c)
                if (cl.isNotEmpty()) out.add("تداخل ${user(sid)?.name ?: sid} با دوره «${cl.first().title}»")
            }
        }
        return out
    }

    /* ── enrollment ── */
    fun enroll(userId: String, courseId: String): String? {
        val c = course(courseId) ?: return "دوره پیدا نشد"
        val u = user(userId) ?: return "کاربر پیدا نشد"
        if ("student" !in u.roles) return "فقط دانشجو را می‌توان به دوره افزود"
        if (userId in c.studentIds) return "${u.name} از قبل عضو دوره است"
        if (c.paused) return "دوره متوقف است"
        if (!c.registrationOpen) return "ثبت‌نام دوره بسته است"
        if (c.studentIds.size >= c.capacity) return "ظرفیت دوره تکمیل است"
        val cl = studentClashes(userId, c)
        if (cl.isNotEmpty()) return "تداخل ${u.name} با دوره «${cl.first().title}»"
        updateCourse(courseId) { it.copy(studentIds = it.studentIds + userId).log("ثبت‌نام ${u.name} • هم‌اکنون") }
        updateUser(userId) { it.log("ثبت‌نام در دوره ${c.title} • هم‌اکنون") }
        return null
    }

    fun unenroll(userId: String, courseId: String) {
        val c = course(courseId) ?: return
        val name = user(userId)?.name ?: userId
        updateCourse(courseId) {
            it.copy(
                studentIds = it.studentIds - userId,
                monitorId = if (it.monitorId == userId) null else it.monitorId,
            ).log("حذف $name از دوره • هم‌اکنون")
        }
        updateUser(userId) { it.log("حذف از دوره ${c.title} • هم‌اکنون") }
    }

    /* ── family links (دو طرفه) ── */
    fun link(a: String, b: String) {
        val an = user(a)?.name ?: a
        val bn = user(b)?.name ?: b
        updateUser(a) { if (b in it.familyIds) it else it.copy(familyIds = it.familyIds + b).log("پیوند با $bn • هم‌اکنون") }
        updateUser(b) { if (a in it.familyIds) it else it.copy(familyIds = it.familyIds + a).log("پیوند با $an • هم‌اکنون") }
    }

    fun unlink(a: String, b: String) {
        val an = user(a)?.name ?: a
        val bn = user(b)?.name ?: b
        updateUser(a) { it.copy(familyIds = it.familyIds - b).log("قطع پیوند با $bn • هم‌اکنون") }
        updateUser(b) { it.copy(familyIds = it.familyIds - a).log("قطع پیوند با $an • هم‌اکنون") }
    }

    /* ── scoring ── */
    fun multiplierFor(courseId: String, date: LocalDate): Float =
        events.filter { it.activeOn(date, courseId) }.maxOfOrNull { it.multiplier } ?: 1f

    private fun pointsFor(t: ScoreTrigger, mult: Float): Int {
        val r = rules.firstOrNull { it.trigger == t && it.enabled } ?: return 0
        return if (r.points > 0) (r.points * mult).roundToInt() else r.points
    }

    fun deltaFor(courseId: String, date: LocalDate, mark: AttendanceMark): Int {
        val m = multiplierFor(courseId, date)
        var total = pointsFor(mark.status, m)
        if (mark.homework) total += pointsFor(ScoreTrigger.HOMEWORK, m)
        return total
    }

    fun applyAttendance(courseId: String, sessionId: String, marks: Map<String, AttendanceMark>) {
        val c = course(courseId) ?: return
        val s = c.sessions.firstOrNull { it.id == sessionId } ?: return
        val m = multiplierFor(courseId, s.date)
        val entries = marks.map { (sid, mk) ->
            val reason = buildString {
                append(mk.status.label)
                if (mk.homework) append(" + ").append(ScoreTrigger.HOMEWORK.label)
                if (m > 1f) append(" (").append(fmtMult(m)).append(")")
            }
            ScoreEntry(sid, deltaFor(courseId, s.date, mk), reason, s.date)
        }
        updateCourse(courseId) { cur ->
            cur.copy(
                sessions = cur.sessions.map { if (it.id == sessionId) it.copy(status = SessionStatus.DONE) else it },
                scoreLog = entries + cur.scoreLog,
            ).log("ثبت برگزاری جلسه ${Jalali.format(s.date)} و محاسبه امتیاز • هم‌اکنون")
        }
    }

    /* ── seed ── */
    private fun seed() {
        users.addAll(
            listOf(
                AppUser("u1", "کیانوش فرهادی", listOf("student"), "0023849102", "1388/04/12", "09128412201", true,
                    AccountStatus.ACTIVE, true, listOf("u5"),
                    listOf(
                        Device("d1", "Samsung Galaxy Tab S9", "AND-8492-TAB", "آنلاین"),
                        Device("d2", "Xiaomi Redmi Note 13", "AND-3104-PHN", "امروز ۰۹:۲۰"),
                        Device("d3", "تبلت کلاسی ۹۰۲", "BRD-902-AND", "دیروز ۱۷:۱۰"),
                    ),
                    listOf("ورود موفق از Samsung Tab S9 • امروز ۱۰:۱۵")),
                AppUser("u2", "سارا فرهادی", listOf("student"), "0025910344", "1391/08/23", "", false,
                    AccountStatus.ACTIVE, false, listOf("u5"),
                    listOf(Device("d4", "حساب والد (مریم فرهادی)", "PAR-LINK-01", "دیروز ۱۹:۰۰")),
                    listOf("دسترسی از طریق حساب والد • دیروز ۱۹:۰۰")),
                AppUser("u5", "مریم فرهادی", listOf("parent", "assistant"), "0061294810", "1362/02/15", "09123456789", true,
                    AccountStatus.ACTIVE, true, listOf("u1", "u2"),
                    listOf(
                        Device("d5", "Samsung Galaxy S24", "AND-9012-PHN", "آنلاین"),
                        Device("d6", "تبلت اداری ۲", "TAB-ADM-02", "امروز ۰۸:۴۰"),
                    ),
                    listOf("مشاهده کارنامه سارا فرهادی • امروز ۱۱:۰۲")),
                AppUser("u3", "امیرحسین کاظمی", listOf("student"), "0024712098", "1389/11/05", "09357741120", true,
                    AccountStatus.LOCKED, false, listOf("u6"),
                    listOf(Device("d7", "Xiaomi Pad 6", "AND-5520-TAB", "۳ روز پیش")),
                    listOf("قفل حساب به‌دلیل ۵ بار رمز اشتباه • ۳ روز پیش")),
                AppUser("u6", "رضا کاظمی", listOf("parent"), "0058920144", "1360/06/18", "09125508832", true,
                    AccountStatus.UNACTIVATED, false, listOf("u3"), emptyList(),
                    listOf("حساب ساخته شد — در انتظار اولین ورود")),
                AppUser("u4", "پریا شریفی", listOf("student"), "0023991845", "1389/01/30", "09361129045", true,
                    AccountStatus.UNACTIVATED, false, emptyList(), emptyList(),
                    listOf("حساب ساخته شد — بدون والد متصل")),
                AppUser("u7", "دکتر سهراب نادری", listOf("teacher"), "0049102833", "1355/09/11", "09121094451", true,
                    AccountStatus.ACTIVE, true, emptyList(),
                    listOf(
                        Device("d8", "تبلت کلاسی هوشمند ۹۰۲", "BRD-902-AND", "آنلاین"),
                        Device("d9", "Google Pixel 8", "AND-1190-PHN", "امروز ۱۰:۵۰"),
                        Device("d10", "وب‌اپ دسکتاپ", "WEB-TCH-07", "امروز ۰۸:۱۵"),
                    ),
                    listOf("ثبت حضور و غیاب کلاس ریاضی • امروز ۱۰:۰۰")),
                AppUser("u8", "مهندس نیلوفر راد", listOf("teacher", "assistant"), "0071829304", "1366/03/27", "09126673310", true,
                    AccountStatus.ACTIVE, true, emptyList(),
                    listOf(Device("d11", "OnePlus 12", "AND-2287-PHN", "آنلاین")),
                    listOf("بارگذاری تمرین پایتون • امروز ۰۹:۴۵")),
                AppUser("u9", "دکتر آرش منصوری", listOf("teacher"), "0084412907", "1358/12/02", "09129087766", true,
                    AccountStatus.ACTIVE, false, emptyList(),
                    listOf(Device("d12", "iPhone 15", "IOS-7781-PHN", "دیروز ۲۰:۳۰")),
                    listOf("ورود موفق • دیروز ۲۰:۳۰")),
                // ── کارکنان (برای پوسته‌ی کارکنان؛ مجوزها از core/access/RolePresets می‌آید) ──
                AppUser("u10", "علیرضا نوروزی", listOf("manager"), "0067712845", "1368/07/09", "09121230010", true,
                    AccountStatus.ACTIVE, false, emptyList(),
                    listOf(Device("d13", "Samsung Galaxy A55", "AND-4410-PHN", "امروز ۰۸:۰۵")),
                    listOf("تعلیق جلسه‌ی المپیاد ریاضی • ۳ روز پیش")),
                AppUser("u11", "زهرا سلطانی", listOf("accountant"), "0078834410", "1371/03/21", "09121230011", true,
                    AccountStatus.ACTIVE, false, emptyList(),
                    listOf(Device("d14", "Xiaomi Redmi Note 12", "AND-6021-PHN", "دیروز ۱۶:۴۰")),
                    listOf("ثبت پرداخت شهریه • دیروز ۱۶:۳۰")),
                AppUser("u12", "مهسا کریمی", listOf("secretary"), "0089945521", "1375/10/14", "09121230012", true,
                    AccountStatus.ACTIVE, false, emptyList(),
                    listOf(Device("d15", "تبلت اداری ۱", "TAB-ADM-01", "امروز ۰۷:۵۰")),
                    listOf("ثبت‌نام دانشجوی جدید • امروز ۰۹:۱۰")),
            )
        )

        rules.addAll(
            listOf(
                ScoreRule(ScoreTrigger.PRESENT, 5),
                ScoreRule(ScoreTrigger.LATE, -2),
                ScoreRule(ScoreTrigger.ABSENT, -5),
                ScoreRule(ScoreTrigger.HOMEWORK, 3),
            )
        )

        val today = LocalDate.now()

        fun mk(
            id: String, title: String, cat: String, teacher: String, monitor: String?, days: List<Int>,
            slot: TimeSlot, room: String, cap: Int, students: List<String>, total: Int, done: Int,
            startOffset: Long, paused: Boolean = false, audit: List<String> = emptyList(),
        ): Course {
            val start = today.plusDays(startOffset)
            val sessions = generateSessions(start, days, total, id).mapIndexed { i, s ->
                if (i < done) s.copy(status = SessionStatus.DONE) else s
            }
            return Course(id, title, cat, teacher, monitor, days, slot, room, cap, students, start, total, sessions,
                paused = paused, audit = audit)
        }

        courses.addAll(
            listOf(
                mk("c1", "ریاضی پیشرفته", "ریاضی", "u7", "u1", listOf(0, 2), TimeSlot(16 * 60, 17 * 60 + 30), "کلاس ۱۰۱",
                    6, listOf("u1", "u3", "u4"), 16, 8, -40,
                    audit = listOf("ثبت حضور و غیاب جلسه ۸ • امروز ۱۰:۰۰")),
                mk("c2", "المپیاد فیزیک", "فیزیک", "u9", null, listOf(1, 4), TimeSlot(18 * 60, 19 * 60 + 30), "کلاس ۲۰۲",
                    10, listOf("u1", "u2"), 20, 3, -20,
                    audit = listOf("بارگذاری برگه تمرین جلسه ۳ • دیروز")),
                mk("c3", "برنامه‌نویسی پایتون", "برنامه‌نویسی", "u8", "u2", listOf(3, 5), TimeSlot(15 * 60, 17 * 60), "آزمایشگاه ۱",
                    3, listOf("u2", "u3", "u4"), 12, 10, -45,
                    audit = listOf("ظرفیت دوره تکمیل شد • ۴ روز پیش")),
                mk("c4", "رباتیک مقدماتی", "رباتیک", "u8", null, listOf(0), TimeSlot(10 * 60, 12 * 60), "کارگاه رباتیک",
                    12, listOf("u4"), 14, 0, 5,
                    audit = listOf("دوره ساخته شد — در انتظار شروع • ۵ روز پیش")),
                mk("c5", "المپیاد ریاضی", "ریاضی", "u7", null, listOf(5), TimeSlot(9 * 60, 11 * 60), "کلاس ۱۰۲",
                    10, listOf("u3"), 18, 5, -30, paused = true,
                    audit = listOf("دوره توسط رییس متوقف شد • ۳ روز پیش")),
            )
        )

        // چند امتیاز نمونه برای c1
        updateCourse("c1") {
            it.copy(
                scoreLog = listOf(
                    ScoreEntry("u1", 5, "حضور به‌موقع", today.minusDays(14)),
                    ScoreEntry("u1", 3, "تحویل تمرین", today.minusDays(14)),
                    ScoreEntry("u3", -2, "تأخیر", today.minusDays(14)),
                    ScoreEntry("u4", 5, "حضور به‌موقع", today.minusDays(14)),
                    ScoreEntry("u1", 5, "حضور به‌موقع", today.minusDays(7)),
                    ScoreEntry("u4", -5, "غیبت", today.minusDays(7)),
                )
            )
        }

        events.addAll(
            listOf(
                ScoreEvent("e1", "هفته المپیاد", 2f, today.minusDays(2), today.plusDays(5), "c2"),
                ScoreEvent("e2", "پاداش پایان ترم", 1.5f, today.plusDays(20), today.plusDays(34), null),
            )
        )
    }
}

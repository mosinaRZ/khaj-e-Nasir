package com.example.andisheh.feature.settings.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.Session
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.TEACHING_DAYS
import com.example.andisheh.core.model.log
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/* ═════════════════════════ Models ═════════════════════════
 * مدل‌های صفحه‌ی تنظیمات: اتاق‌ها، ترم‌ها، تعطیلات رسمی و ترجیحات آموزشگاه.
 * همه‌ی اعتبارسنجی‌ها در SettingsStore است تا UI فقط پیام خطا را نمایش دهد.
 */

internal enum class RoomKind(val label: String) {
    CLASS("کلاس"), LAB("آزمایشگاه"), WORKSHOP("کارگاه"), HALL("سالن")
}

internal data class Room(
    val id: String,
    val name: String,
    val kind: RoomKind,
    val seats: Int,
    val active: Boolean = true,
)

internal enum class TermPhase(val label: String, val tone: Tone) {
    CURRENT("جاری", Tone.Positive), UPCOMING("آینده", Tone.Accent), PAST("گذشته", Tone.Neutral)
}

internal data class Term(val id: String, val title: String, val start: LocalDate, val end: LocalDate) {
    val days: Int get() = ChronoUnit.DAYS.between(start, end).toInt() + 1
    fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
    fun overlaps(o: Term) = !start.isAfter(o.end) && !o.start.isAfter(end)
    fun phase(today: LocalDate): TermPhase = when {
        today.isBefore(start) -> TermPhase.UPCOMING
        today.isAfter(end) -> TermPhase.PAST
        else -> TermPhase.CURRENT
    }
}

internal enum class HolidayKind(val label: String, val tone: Tone) {
    OFFICIAL("رسمی", Tone.Accent), CUSTOM("آموزشگاه", Tone.Caution)
}

internal data class Holiday(val id: String, val title: String, val date: LocalDate, val kind: HolidayKind)

internal data class ConfigFinding(val title: String, val detail: String, val tone: Tone, val tab: String)

/** ترجیحات آموزشگاه (فعلاً در حافظه؛ برای ماندگاری به DataStore/بک‌اند وصل شود) */
internal class SchoolPrefs {
    var schoolName by mutableStateOf("آموزشگاه هوشمند خواجه نصیر")
    var phone by mutableStateOf("")
    var smsSender by mutableStateOf("")
    var dayStartHour by mutableStateOf(8)
    var dayEndHour by mutableStateOf(21)
    var notifyAbsence by mutableStateOf(true)
    var warnLowFill by mutableStateOf(true)
    var autoCancelOnHoliday by mutableStateOf(false)
}

/* ═════════════════════════ Helpers ═════════════════════════ */

/** دقیقه ← «۹» یا «۹٫۵» ساعت */
internal fun fmtHours(min: Int): String =
    if (min % 60 == 0) (min / 60).fa() else String.format(Locale.US, "%.1f", min / 60f).replace('.', '٫').toFa()

/** «ترم پاییز ۱۴۰۵» از روی تاریخ شروع */
internal fun termTitleFor(start: LocalDate): String {
    val (y, m, _) = Jalali.fromDate(start)
    val season = when {
        m <= 3 -> "بهار"
        m <= 6 -> "تابستان"
        m <= 9 -> "پاییز"
        else -> "زمستان"
    }
    return "ترم $season ${y.fa()}"
}

/* ═════════════════════════ Store ═════════════════════════ */

internal class SettingsStore(private val school: SchoolStore) {
    val rooms = mutableStateListOf<Room>()
    val terms = mutableStateListOf<Term>()
    val holidays = mutableStateListOf<Holiday>()
    val prefs = SchoolPrefs()

    private var seq = 100
    private fun nid(p: String) = "$p${seq++}"
    private fun key(s: String) = normalizeFa(s).replace(" ", "")

    init { seed() }

    /* ── rooms ── */
    fun coursesIn(r: Room) = school.courses.filter { it.room == r.name }

    fun weeklyMinutes(r: Room) =
        coursesIn(r).filter { !it.paused }.sumOf { it.days.size * (it.slot.endMin - it.slot.startMin) }

    fun weeklyCapacityMinutes(): Int =
        TEACHING_DAYS.count() * (prefs.dayEndHour - prefs.dayStartHour).coerceAtLeast(1) * 60

    fun utilization(r: Room): Float = (weeklyMinutes(r).toFloat() / weeklyCapacityMinutes()).coerceIn(0f, 1f)

    /** null = موفق؛ در غیر این صورت متن خطا */
    fun addRoom(name: String, kind: RoomKind, seats: Int): String? {
        val n = name.trim()
        if (n.isEmpty()) return "نام اتاق را وارد کنید"
        if (seats <= 0) return "ظرفیت باید بیشتر از صفر باشد"
        if (rooms.any { key(it.name) == key(n) }) return "اتاقی با این نام وجود دارد"
        rooms.add(Room(nid("r"), n, kind, seats))
        return null
    }

    fun updateRoom(id: String, name: String, kind: RoomKind, seats: Int, active: Boolean): String? {
        val old = rooms.firstOrNull { it.id == id } ?: return "اتاق پیدا نشد"
        val n = name.trim()
        if (n.isEmpty()) return "نام اتاق را وارد کنید"
        if (seats <= 0) return "ظرفیت باید بیشتر از صفر باشد"
        if (rooms.any { it.id != id && key(it.name) == key(n) }) return "اتاقی با این نام وجود دارد"
        val used = coursesIn(old)
        used.firstOrNull { it.capacity > seats }?.let {
            return "ظرفیت دوره «${it.title}» (${it.capacity.fa()} نفر) بیشتر از ظرفیت اتاق است"
        }
        if (!active && used.any { !it.paused }) return "این اتاق در دوره‌های فعال استفاده می‌شود"
        rooms[rooms.indexOf(old)] = old.copy(name = n, kind = kind, seats = seats, active = active)
        if (n != old.name) used.forEach { c -> school.updateCourse(c.id) { it.copy(room = n) } }
        return null
    }

    fun deleteRoom(id: String): String? {
        val r = rooms.firstOrNull { it.id == id } ?: return "اتاق پیدا نشد"
        if (coursesIn(r).isNotEmpty()) return "این اتاق به دوره‌ها اختصاص دارد؛ ابتدا مکان دوره‌ها را تغییر دهید"
        rooms.remove(r)
        return null
    }

    /* ── terms ── */
    fun currentTerm(today: LocalDate = LocalDate.now()): Term? = terms.firstOrNull { it.contains(today) }

    fun coursesIn(t: Term) = school.courses.filter { c -> c.sessions.any { t.contains(it.date) } }

    fun sessionsIn(t: Term) = school.courses.flatMap { it.sessions }.filter { t.contains(it.date) }

    private fun validateTerm(id: String?, start: LocalDate?, end: LocalDate?): String? {
        if (start == null) return "تاریخ شروع نامعتبر است (مثال: ۱۴۰۵/۰۷/۰۱)"
        if (end == null) return "تاریخ پایان نامعتبر است (مثال: ۱۴۰۵/۰۹/۳۰)"
        if (!end.isAfter(start)) return "تاریخ پایان باید بعد از شروع باشد"
        val probe = Term("", "", start, end)
        terms.firstOrNull { it.id != id && it.overlaps(probe) }?.let { return "با «${it.title}» هم‌پوشانی دارد" }
        return null
    }

    fun addTerm(title: String, start: LocalDate?, end: LocalDate?): String? {
        validateTerm(null, start, end)?.let { return it }
        terms.add(Term(nid("t"), title.trim().ifEmpty { termTitleFor(start!!) }, start!!, end!!))
        terms.sortBy { it.start }
        return null
    }

    fun updateTerm(id: String, title: String, start: LocalDate?, end: LocalDate?): String? {
        val old = terms.firstOrNull { it.id == id } ?: return "ترم پیدا نشد"
        validateTerm(id, start, end)?.let { return it }
        terms[terms.indexOf(old)] = old.copy(title = title.trim().ifEmpty { termTitleFor(start!!) }, start = start!!, end = end!!)
        terms.sortBy { it.start }
        return null
    }

    fun deleteTerm(id: String) { terms.removeAll { it.id == id } }

    /* ── holidays ── */
    fun plannedOn(date: LocalDate): Int =
        school.courses.sumOf { c -> c.sessions.count { it.date == date && it.status == SessionStatus.PLANNED } }

    fun affected(h: Holiday): List<Pair<Course, Session>> =
        school.courses.flatMap { c ->
            c.sessions.filter { it.date == h.date && it.status == SessionStatus.PLANNED }.map { c to it }
        }

    /** جلسات برنامه‌ریزی‌شده‌ی آن روز را لغو می‌کند و در گزارش تغییرات هر دوره ثبت می‌شود */
    fun cancelAffected(h: Holiday): Int {
        val hit = affected(h)
        hit.groupBy({ it.first.id }, { it.second.id }).forEach { (cid, sids) ->
            school.updateCourse(cid) { c ->
                c.copy(
                    sessions = c.sessions.map { s ->
                        if (s.id in sids) s.copy(status = SessionStatus.CANCELLED, note = "تعطیلی: ${h.title}") else s
                    },
                ).log("لغو ${sids.size.fa()} جلسه به‌دلیل تعطیلی «${h.title}» • هم‌اکنون")
            }
        }
        return hit.size
    }

    fun addHoliday(title: String, date: LocalDate?, kind: HolidayKind): String? {
        if (title.trim().isEmpty()) return "عنوان تعطیلی را وارد کنید"
        if (date == null) return "تاریخ نامعتبر است (مثال: ۱۴۰۵/۰۹/۱۵)"
        if (holidays.any { it.date == date }) return "برای این روز قبلاً تعطیلی ثبت شده است"
        val h = Holiday(nid("h"), title.trim(), date, kind)
        holidays.add(h)
        holidays.sortBy { it.date }
        if (prefs.autoCancelOnHoliday) cancelAffected(h)
        return null
    }

    fun deleteHoliday(id: String) { holidays.removeAll { it.id == id } }

    /* ── health check ── */
    fun findings(today: LocalDate = LocalDate.now()): List<ConfigFinding> {
        val out = mutableListOf<ConfigFinding>()

        val known = rooms.map { it.name }.toSet()
        val unknown = school.courses.map { it.room }.distinct().filter { it !in known }
        if (unknown.isNotEmpty()) out += ConfigFinding(
            "${unknown.size.fa()} مکان در فهرست اتاق‌ها نیست",
            "«${unknown.joinToString("، ")}» در دوره‌ها استفاده شده اما به‌عنوان اتاق تعریف نشده.",
            Tone.Caution, "rooms",
        )

        val inactiveUsed = rooms.filter { !it.active && coursesIn(it).any { c -> !c.paused } }
        if (inactiveUsed.isNotEmpty()) out += ConfigFinding(
            "${inactiveUsed.size.fa()} اتاق غیرفعال در حال استفاده",
            "«${inactiveUsed.joinToString("، ") { it.name }}» غیرفعال است ولی دوره‌ی فعال دارد.",
            Tone.Negative, "rooms",
        )

        val tight = rooms.filter { r -> coursesIn(r).any { it.capacity > r.seats } }
        if (tight.isNotEmpty()) out += ConfigFinding(
            "ظرفیت اتاق کمتر از ظرفیت دوره",
            "«${tight.joinToString("، ") { it.name }}» برای دوره‌های تخصیص‌یافته کوچک است.",
            Tone.Negative, "rooms",
        )

        val term = currentTerm(today)
        if (term == null) out += ConfigFinding(
            "ترم جاری تعریف نشده",
            "بدون ترم جاری، گزارش‌های «ترم جاری» و برنامه‌ریزی دوره‌ها محدود می‌شود.",
            Tone.Caution, "terms",
        ) else {
            val over = school.courses.count { !it.paused && it.lastDate.isAfter(term.end) }
            if (over > 0) out += ConfigFinding(
                "${over.fa()} دوره از پایان ترم جاری بیرون می‌زند",
                "جلسه‌های آخر این دوره‌ها بعد از ${Jalali.format(term.end)} برگزار می‌شود.",
                Tone.Neutral, "terms",
            )
        }

        val clash = holidays.count { !it.date.isBefore(today) && affected(it).isNotEmpty() }
        if (clash > 0) out += ConfigFinding(
            "${clash.fa()} تعطیلی با جلسه‌ی برنامه‌ریزی‌شده تداخل دارد",
            "در تب تعطیلات می‌توانید جلسه‌های آن روز را یک‌جا لغو کنید.",
            Tone.Caution, "holidays",
        )
        return out
    }

    /* ── seed ── */
    private fun seed() {
        val today = LocalDate.now()

        rooms.addAll(
            listOf(
                Room(nid("r"), "کلاس ۱۰۱", RoomKind.CLASS, 12),
                Room(nid("r"), "کلاس ۱۰۲", RoomKind.CLASS, 12),
                Room(nid("r"), "کلاس ۲۰۲", RoomKind.CLASS, 14),
                Room(nid("r"), "آزمایشگاه ۱", RoomKind.LAB, 8),
                Room(nid("r"), "کارگاه رباتیک", RoomKind.WORKSHOP, 14),
                Room(nid("r"), "سالن همایش", RoomKind.HALL, 60),
            )
        )

        fun term(startOffset: Long, endOffset: Long) {
            val s = today.plusDays(startOffset)
            terms.add(Term(nid("t"), termTitleFor(s), s, today.plusDays(endOffset)))
        }
        term(-135, -46)
        term(-45, 75)
        term(76, 170)

        // تعطیلات رسمی ثابت (شمسی)؛ تعطیلات قمری هر سال متفاوت است و باید دستی اضافه شود
        val fixed = listOf(
            Triple(1, 1, "آغاز نوروز"),
            Triple(1, 2, "نوروز"),
            Triple(1, 3, "نوروز"),
            Triple(1, 4, "نوروز"),
            Triple(1, 12, "روز جمهوری اسلامی"),
            Triple(1, 13, "روز طبیعت"),
            Triple(3, 14, "رحلت امام خمینی"),
            Triple(3, 15, "قیام ۱۵ خرداد"),
            Triple(11, 22, "پیروزی انقلاب اسلامی"),
            Triple(12, 29, "ملی شدن صنعت نفت"),
        )
        val jy = Jalali.fromDate(today).first
        listOf(jy, jy + 1).forEach { y ->
            fixed.forEach { (m, d, t) ->
                runCatching { Jalali.toDate(y, m, d) }.getOrNull()
                    ?.let { holidays.add(Holiday(nid("h"), t, it, HolidayKind.OFFICIAL)) }
            }
        }

        // یک تعطیلی داخلی نمونه روی اولین جلسه‌ی آینده‌ی «ریاضی پیشرفته» تا تشخیص تداخل دیده شود
        school.course("c1")?.sessions
            ?.firstOrNull { it.status == SessionStatus.PLANNED && it.date.isAfter(today) }
            ?.let { holidays.add(Holiday(nid("h"), "تعطیلی داخلی آموزشگاه (نمونه)", it.date, HolidayKind.CUSTOM)) }
        holidays.sortBy { it.date }
    }
}

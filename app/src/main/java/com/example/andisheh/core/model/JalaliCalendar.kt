package com.example.andisheh.core.model

import com.example.andisheh.core.designsystem.fa
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/* ═════════════════════════ Jalali calendar helpers ═════════════════════════
 * افزوده‌ی مکمل `Jalali` (SchoolModels.kt) برای تقویم، برچسب‌های بلند و ماه‌نمای ماهانه.
 */

internal val JALALI_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

/** سال/ماه/روز جلالی */
internal data class JDate(val year: Int, val month: Int, val day: Int) {
    val monthName: String get() = JALALI_MONTHS[month - 1]
}

internal fun LocalDate.toJalali(): JDate = Jalali.fromDate(this).let { (y, m, d) -> JDate(y, m, d) }

internal object JalaliCalendar {
    fun isLeap(year: Int): Boolean {
        val d = runCatching { Jalali.toDate(year, 12, 30) }.getOrNull() ?: return false
        return Jalali.fromDate(d) == Triple(year, 12, 30)
    }

    fun monthLength(year: Int, month: Int): Int = when {
        month <= 6 -> 31
        month <= 11 -> 30
        else -> if (isLeap(year)) 30 else 29
    }

    fun firstOfMonth(year: Int, month: Int): LocalDate = Jalali.toDate(year, month, 1)

    /** ستون اولین روز ماه در ماه‌نمای شنبه‌محور (۰ = شنبه … ۶ = جمعه) */
    fun leadingBlanks(year: Int, month: Int): Int = Jalali.weekdayIndex(firstOfMonth(year, month))

    fun shift(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val idx = year * 12 + (month - 1) + deltaMonths
        return Math.floorDiv(idx, 12) to (Math.floorMod(idx, 12) + 1)
    }

    fun monthTitle(year: Int, month: Int): String = "${JALALI_MONTHS[month - 1]} ${year.fa()}"

    /** «۱۵ آذر ۱۴۰۵» */
    fun long(d: LocalDate): String = d.toJalali().let { "${it.day.fa()} ${it.monthName} ${it.year.fa()}" }

    /** «۱۵ آذر» */
    fun short(d: LocalDate): String = d.toJalali().let { "${it.day.fa()} ${it.monthName}" }

    /** «سه‌شنبه ۱۵ آذر» */
    fun weekdayShort(d: LocalDate): String = "${WEEK[Jalali.weekdayIndex(d)]} ${short(d)}"

    /** «امروز» / «فردا» / «دیروز» / «۳ روز دیگر» / «۲ روز پیش» / «۱۵ آذر» */
    fun relative(d: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(today, d).toInt()
        return when {
            diff == 0 -> "امروز"
            diff == 1 -> "فردا"
            diff == -1 -> "دیروز"
            diff in 2..6 -> "${diff.fa()} روز دیگر"
            diff in -6..-2 -> "${(-diff).fa()} روز پیش"
            else -> short(d)
        }
    }
}

package com.example.andisheh.core.common

import androidx.compose.runtime.Composable
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.WEEK
import java.time.LocalDate
import java.util.Locale
import androidx.compose.ui.Modifier

/* ═════════════════════════ تاریخ و زمان فارسی ═════════════════════════ */

internal val JALALI_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

internal fun jalaliMonthName(m: Int): String = JALALI_MONTHS.getOrElse(m - 1) { "" }

/** تعداد روزهای ماه جلالی (اسفند در سال کبیسه ۳۰ روز) */
internal fun jalaliMonthLength(jy: Int, jm: Int): Int = when {
    jm in 1..6 -> 31
    jm in 7..11 -> 30
    else -> if (Jalali.fromDate(Jalali.toDate(jy, 12, 30)) == Triple(jy, 12, 30)) 30 else 29
}

/** «چهارشنبه ۱۴ آذر ۱۴۰۵» */
internal fun fmtJalaliLong(d: LocalDate): String {
    val (y, m, dd) = Jalali.fromDate(d)
    return "${WEEK[Jalali.weekdayIndex(d)]} ${dd.fa()} ${jalaliMonthName(m)} ${y.fa()}"
}

/** «۱۴ آذر» */
internal fun fmtJalaliShort(d: LocalDate): String {
    val (_, m, dd) = Jalali.fromDate(d)
    return "${dd.fa()} ${jalaliMonthName(m)}"
}

/** دقیقه‌ی روز ← «۱۶:۳۰» */
internal fun fmtHm(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60).toFa()

/** «امروز / فردا / دیروز / پس‌فردا» یا تاریخ کوتاه */
internal fun dayRelative(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt()) {
    0 -> "امروز"
    1 -> "فردا"
    -1 -> "دیروز"
    2 -> "پس‌فردا"
    else -> fmtJalaliShort(d)
}

/** «HH:MM» (فارسی یا لاتین) ← دقیقه‌ی روز؛ نامعتبر = null */
internal fun parseHm(s: String): Int? {
    val p = normalizeFa(s).trim().split(":")
    if (p.size != 2) return null
    val h = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

/** «۲ ساعت و ۱۵ دقیقه» از دقیقه */
internal fun fmtDuration(min: Int): String {
    val h = min / 60
    val m = min % 60
    return when {
        h == 0 -> "${m.fa()} دقیقه"
        m == 0 -> "${h.fa()} ساعت"
        else -> "${h.fa()} ساعت و ${m.fa()} دقیقه"
    }
}

/* ═════════════════════════ Fields ═════════════════════════ */

/** فیلد تاریخ شمسی؛ optional=true یعنی خالی بودن مجاز است */
@Composable
internal fun SwJalaliField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    error: String? = null,
) {
    val parsed = Jalali.parse(value)
    SwField(
        label, value, { onChange(normalizeFa(it)) },
        modifier = modifier,
        placeholder = "۱۴۰۵/۰۹/۱۵",
        mono = true,
        error = error,
        helper = when {
            parsed != null -> Jalali.label(parsed)
            optional -> "اختیاری — قالب: سال/ماه/روز"
            else -> "قالب: سال/ماه/روز — مثلاً ۱۴۰۵/۰۹/۱۵"
        },
    )
}

/** فیلد ساعت «HH:MM» */
@Composable
internal fun SwTimeField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    val parsed = parseHm(value)
    SwField(
        label, value, { onChange(normalizeFa(it)) },
        modifier = modifier,
        placeholder = "۱۶:۳۰",
        mono = true,
        error = error,
        helper = if (parsed != null) fmtHm(parsed) else "قالب: ساعت:دقیقه — مثلاً ۱۶:۳۰",
    )
}

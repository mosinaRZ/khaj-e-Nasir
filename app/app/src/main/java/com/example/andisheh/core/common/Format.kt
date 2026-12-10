package com.example.andisheh.core.common

import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/* ═════════════════════════ Formatting ═════════════════════════ */

/** «۱۲٬۵۰۰٬۰۰۰» (بدون واحد) */
internal fun Long.groupedFa(): String {
    val neg = this < 0
    val digits = abs(this).toString()
    val sb = StringBuilder()
    digits.forEachIndexed { i, c ->
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append('٬')
        sb.append(c)
    }
    return (if (neg) "−" else "") + sb.toString().toFa()
}

/** مبلغ به ریال (spec §۱.۲: ریال، عدد صحیح ۶۴بیتی): «۱۲٬۵۰۰٬۰۰۰ ریال» */
internal fun Long.rials(): String = "${groupedFa()} ریال"

/** خلاصه برای فضای کم: «۱۲٫۵ میلیون ریال» */
internal fun Long.rialsCompact(): String {
    val a = abs(this)
    return when {
        a >= 1_000_000_000L -> "${decimalFa(this / 1_000_000_000.0)} میلیارد ریال"
        a >= 1_000_000L -> "${decimalFa(this / 1_000_000.0)} میلیون ریال"
        else -> rials()
    }
}

internal fun decimalFa(v: Double, digits: Int = 1): String {
    val s = String.format(Locale.US, "%.${digits}f", v)
    val trimmed = if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    return trimmed.replace('.', '٫').toFa()
}

internal fun percentFa(ratio: Float): String = "${(ratio * 100).roundToInt().fa()}٪"

/** «۱۶:۳۰» */
internal fun hmFa(dt: LocalDateTime): String = String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute).toFa()

internal fun hmFa(minutesOfDay: Int): String = String.format(Locale.US, "%02d:%02d", minutesOfDay / 60, minutesOfDay % 60).toFa()

/** «۹۰ دقیقه» یا «۱ ساعت و ۳۰ دقیقه» */
internal fun durationFa(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m.fa()} دقیقه"
        m == 0 -> "${h.fa()} ساعت"
        else -> "${h.fa()} ساعت و ${m.fa()} دقیقه"
    }
}

/** شمارش معکوس خوانا: «۲ روز و ۳ ساعت» / «۴۵ دقیقه» / «کمتر از یک دقیقه» */
internal fun countdownFa(from: LocalDateTime, to: LocalDateTime): String {
    val total = Duration.between(from, to).toMinutes()
    if (total <= 0) return "اکنون"
    val d = total / 1440
    val h = (total % 1440) / 60
    val m = total % 60
    return when {
        d > 0 && h > 0 -> "${d.toInt().fa()} روز و ${h.toInt().fa()} ساعت"
        d > 0 -> "${d.toInt().fa()} روز"
        h > 0 && m > 0 && h < 6 -> "${h.toInt().fa()} ساعت و ${m.toInt().fa()} دقیقه"
        h > 0 -> "${h.toInt().fa()} ساعت"
        m > 0 -> "${m.toInt().fa()} دقیقه"
        else -> "کمتر از یک دقیقه"
    }
}

/** «هم‌اکنون» / «۵ دقیقه پیش» / «۲ ساعت پیش» / «۳ روز پیش» */
internal fun agoFa(at: LocalDateTime, now: LocalDateTime): String {
    val m = Duration.between(at, now).toMinutes().coerceAtLeast(0)
    return when {
        m < 1 -> "هم‌اکنون"
        m < 60 -> "${m.toInt().fa()} دقیقه پیش"
        m < 1440 -> "${(m / 60).toInt().fa()} ساعت پیش"
        m < 43200 -> "${(m / 1440).toInt().fa()} روز پیش"
        else -> "${(m / 43200).toInt().fa()} ماه پیش"
    }
}

/** نمره: «۱۸٫۵» یا «۲۰» */
internal fun scoreFa(v: Double): String = decimalFa(v, 2)

internal fun sizeMbFa(mb: Int): String = if (mb >= 1024) "${decimalFa(mb / 1024.0)} گیگابایت" else "${mb.fa()} مگابایت"

/** حروف اول نام برای آواتار: «کیانوش فرهادی» → «ک‌ف» */
internal fun initialsOf(name: String): String {
    val parts = name.trim().split(' ', '‌').filter { it.isNotBlank() && it != "دکتر" && it != "مهندس" }
    return when {
        parts.isEmpty() -> "؟"
        parts.size == 1 -> parts[0].take(1)
        else -> parts.first().take(1) + "‌" + parts.last().take(1)
    }
}

/** شماره‌ی همراه با ماسک: «۰۹۱۲•••۲۲۰۱» */
internal fun maskPhone(phone: String): String =
    if (phone.length < 8) phone.toFa() else (phone.take(4) + "•••" + phone.takeLast(4)).toFa()

/** شماره‌ی ملی با ماسک: «۰۰۲•••••۱۰۲» (spec §۹: مخفی‌سازی اطلاعات حساس) */
internal fun maskNationalId(id: String): String =
    if (id.length < 6) id.toFa() else (id.take(3) + "•••••" + id.takeLast(2)).toFa()

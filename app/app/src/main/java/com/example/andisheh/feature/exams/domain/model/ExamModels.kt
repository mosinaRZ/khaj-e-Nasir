package com.example.andisheh.feature.exams.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDateTime

/* آزمون حضوری و سیستم یادآوری (spec §۵.۱۴) */

internal enum class ExamStatus(val label: String, val severity: Severity) {
    SCHEDULED("برنامه‌ریزی‌شده", Severity.ACCENT),
    RESCHEDULED("زمان تغییر کرد", Severity.CAUTION),
    CANCELLED("لغو شد", Severity.NEGATIVE),
    DONE("برگزار شد", Severity.POSITIVE),
}

/** یک یادآوری: چند ساعت قبل، با کدام کانال‌ها (پیش‌فرض: ۷۲ ساعت درون‌برنامه، ۲۴ و ۲ ساعت درون‌برنامه + پیامک) */
internal data class ReminderRule(val hoursBefore: Int, val inApp: Boolean, val sms: Boolean)

internal data class ExamEvent(
    val id: String,
    val courseId: String,
    val courseTitle: String,
    val title: String,
    val startsAt: LocalDateTime,
    val durationMin: Int,
    val room: String,
    val topics: List<String>,
    val notes: String,               // مثلاً وسایل لازم
    val status: ExamStatus,
    val reminders: List<ReminderRule>,
    val rescheduledFrom: LocalDateTime?,
) {
    val endsAt: LocalDateTime get() = startsAt.plusMinutes(durationMin.toLong())
}

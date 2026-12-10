package com.example.andisheh.feature.education.domain.model

import com.example.andisheh.core.common.Severity
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/* «کلاس‌های من» (spec §۵.۴): برای هر کلاس جلسه‌های سپری‌شده، جلسه‌ی فعلی (الان جلسه‌ی چندم هستیم) و آینده */

internal enum class SessionMode(val label: String) { IN_PERSON("حضوری"), ONLINE("آنلاین") }

/** وضعیت‌های جلسه طبق spec §۴.۲ */
internal enum class SessionState(val label: String, val severity: Severity) {
    PLANNED("برنامه‌ریزی‌شده", Severity.NEUTRAL),
    IN_PROGRESS("در حال برگزاری", Severity.ACCENT),
    HELD("برگزار شد", Severity.POSITIVE),
    SUSPENDED("تعلیق", Severity.CAUTION),
    CANCELLED("لغو شد", Severity.NEGATIVE),
    NOT_HELD("تشکیل نشد", Severity.NEGATIVE);

    /** وضعیتی که دیگر عوض نمی‌شود */
    val isFinal: Boolean get() = this == HELD || this == CANCELLED || this == NOT_HELD
}

internal data class ClassSession(
    val id: String,
    val courseId: String,
    val number: Int,                 // جلسه‌ی n‌ام
    val start: LocalDateTime,
    val end: LocalDateTime,
    val mode: SessionMode,
    val room: String,
    val topic: String?,
    val state: SessionState,         // وضعیت ذخیره‌شده (PLANNED یعنی هنوز برگزار نشده)
    val makeup: Boolean = false,
    val note: String = "",
) {
    val date: LocalDate get() = start.toLocalDate()
    val durationMin: Int get() = Duration.between(start, end).toMinutes().toInt()

    /** وضعیت مؤثر در لحظه‌ی [now]: جلسه‌ی PLANNED که زمانش رسیده «در حال برگزاری» است */
    fun stateAt(now: LocalDateTime): SessionState =
        if (state == SessionState.PLANNED && !now.isBefore(start) && now.isBefore(end)) SessionState.IN_PROGRESS else state
}

internal data class ClassInfo(
    val courseId: String,
    val title: String,
    val category: String,
    val teacherName: String,
    val monitorName: String?,
    val isStudentMonitor: Boolean,   // این دانشجو مبصر همین دوره است
    val room: String,
    val weekdays: List<Int>,         // ۰ = شنبه … ۶ = جمعه
    val timeLabel: String,           // «۱۶:۰۰ – ۱۷:۳۰»
    val description: String,
    val graceMinutes: Int,           // مهلت ورود (پیش‌فرض ۱۵ دقیقه، spec §۵.۴)
    val totalSessions: Int,
    val statusLabel: String,
    val statusSeverity: Severity,
    val sessions: List<ClassSession>,
)

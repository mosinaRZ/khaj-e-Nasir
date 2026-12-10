package com.example.andisheh.feature.attendance.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDate
import java.time.LocalDateTime

/* حضور و غیاب (spec §۵.۴): ثبت دستی توسط استاد/مبصر؛ کاربر فقط می‌بیند و «اطلاع غیبت» می‌دهد */

internal enum class AttendanceStatus(val label: String, val severity: Severity) {
    PRESENT("حاضر", Severity.POSITIVE),
    LATE("متأخر", Severity.CAUTION),
    ABSENT("غایب", Severity.NEGATIVE),
}

internal data class AttendanceRecord(
    val id: String,
    val studentId: String,
    val courseId: String,
    val courseTitle: String,
    val sessionId: String,
    val sessionNumber: Int,
    val date: LocalDate,
    val status: AttendanceStatus,
    val lateMinutes: Int,            // از لحظه‌ی شروع جلسه شمرده می‌شود (حتی در مهلت)
    val excused: Boolean,            // غیبت با اطلاع قبلی (AbsenceNotice معتبر)
    val note: String?,
    val recordedBy: String,
)

internal data class AttendanceSummary(
    val recorded: Int,
    val present: Int,
    val late: Int,
    val absent: Int,
    val excused: Int,                // زیرمجموعه‌ی absent
    val streak: Int,                 // حضورِ به‌موقعِ متوالی تا آخرین جلسه
) {
    val attended: Int get() = present + late
    /** نرخ حضور = (حاضر + متأخر) / همه‌ی جلسه‌های ثبت‌شده */
    val rate: Float get() = if (recorded == 0) 0f else attended.toFloat() / recorded
    val unexcusedAbsent: Int get() = absent - excused
}

/** «فلان جلسه غایب خواهم بود» — توسط والد/دانشجو ثبت و برای استاد و مبصر نمایش داده می‌شود */
internal data class AbsenceNotice(
    val id: String,
    val studentId: String,
    val courseId: String,
    val courseTitle: String,
    val sessionId: String,
    val sessionNumber: Int,
    val sessionStart: LocalDateTime,
    val reason: String,
    val createdAt: LocalDateTime,
    val createdBy: String,           // نام ثبت‌کننده (دانشجو یا والد)
)

/** جلسه‌ی آینده‌ای که هنوز می‌توان برایش اطلاع غیبت داد */
internal data class NoticeableSession(
    val sessionId: String,
    val courseId: String,
    val courseTitle: String,
    val number: Int,
    val start: LocalDateTime,
    val alreadyNotified: Boolean,
)

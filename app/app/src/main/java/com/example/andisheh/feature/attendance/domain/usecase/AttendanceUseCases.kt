package com.example.andisheh.feature.attendance.domain.usecase

import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.AttendanceStatus
import com.example.andisheh.feature.attendance.domain.model.AttendanceSummary

internal const val DEFAULT_GRACE_MINUTES = 15

/**
 * مهلت ورود (spec §۵.۴): تا [grace] دقیقه پس از شروع جلسه «حاضر»، بعد از آن «متأخر».
 * دقیقه‌ی تأخیر همیشه از لحظه‌ی شروع جلسه شمرده می‌شود.
 */
internal fun statusForLateMinutes(lateMinutes: Int, grace: Int = DEFAULT_GRACE_MINUTES): AttendanceStatus =
    if (lateMinutes <= grace) AttendanceStatus.PRESENT else AttendanceStatus.LATE

internal fun summarize(records: List<AttendanceRecord>): AttendanceSummary {
    val sorted = records.sortedByDescending { it.date }
    var streak = 0
    for (r in sorted) {
        if (r.status == AttendanceStatus.PRESENT) streak++ else break
    }
    return AttendanceSummary(
        recorded = records.size,
        present = records.count { it.status == AttendanceStatus.PRESENT },
        late = records.count { it.status == AttendanceStatus.LATE },
        absent = records.count { it.status == AttendanceStatus.ABSENT },
        excused = records.count { it.status == AttendanceStatus.ABSENT && it.excused },
        streak = streak,
    )
}

/** اعتبارسنجی دلیل اطلاع غیبت؛ null = معتبر */
internal fun validateNoticeReason(reason: String): String? {
    val t = reason.trim()
    return when {
        t.length < 3 -> "دلیل غیبت را بنویسید (حداقل ۳ حرف)"
        t.length > 200 -> "دلیل غیبت حداکثر ۲۰۰ حرف می‌تواند باشد"
        else -> null
    }
}

package com.example.andisheh.feature.calendar.domain.model

import com.example.andisheh.core.common.Severity
import com.example.andisheh.feature.comms.domain.model.DeepLink
import java.time.LocalDate

internal enum class CalendarKind(val label: String, val severity: Severity) {
    CLASS("کلاس", Severity.ACCENT),
    EXAM("آزمون", Severity.NEGATIVE),
    ASSIGNMENT("مهلت تکلیف", Severity.CAUTION),
    INSTALLMENT("سررسید قسط", Severity.NEUTRAL),
    HOLIDAY("تعطیلی", Severity.POSITIVE),
}

internal data class HolidayInfo(val date: LocalDate, val title: String)

internal data class CalendarEvent(
    val id: String,
    val date: LocalDate,
    val kind: CalendarKind,
    val title: String,
    val subtitle: String,
    val timeLabel: String?,
    val link: DeepLink?,
)

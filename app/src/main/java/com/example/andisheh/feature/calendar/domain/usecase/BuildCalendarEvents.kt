package com.example.andisheh.feature.calendar.domain.usecase

import com.example.andisheh.core.common.hmFa
import com.example.andisheh.feature.calendar.domain.model.CalendarEvent
import com.example.andisheh.feature.calendar.domain.model.CalendarKind
import com.example.andisheh.feature.calendar.domain.model.HolidayInfo
import com.example.andisheh.feature.comms.domain.model.DeepLink
import com.example.andisheh.feature.comms.domain.model.LinkTarget
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.SessionState
import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.exams.domain.model.ExamStatus
import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.core.common.rials

/** ادغام همه‌ی رویدادهای تاریخ‌دار دانشجو در یک فهرست مرتب‌شده برای تقویم */
internal fun buildCalendarEvents(
    classes: List<ClassInfo>,
    exams: List<ExamEvent>,
    assignments: List<Assignment>,
    plans: List<FeePlan>,
    holidays: List<HolidayInfo>,
): List<CalendarEvent> {
    val out = ArrayList<CalendarEvent>()
    for (c in classes) for (s in c.sessions) {
        if (s.state == SessionState.CANCELLED) continue
        out += CalendarEvent(
            id = "s-${s.id}", date = s.date, kind = CalendarKind.CLASS,
            title = c.title,
            subtitle = "جلسه‌ی ${s.number} · ${s.room}" + if (s.state != SessionState.PLANNED) " · ${s.state.label}" else "",
            timeLabel = "${hmFa(s.start)} – ${hmFa(s.end)}",
            link = DeepLink(LinkTarget.CLASS, c.courseId),
        )
    }
    for (e in exams) {
        if (e.status == ExamStatus.CANCELLED) continue
        out += CalendarEvent(
            id = "e-${e.id}", date = e.startsAt.toLocalDate(), kind = CalendarKind.EXAM,
            title = e.title, subtitle = "${e.courseTitle} · ${e.room}",
            timeLabel = hmFa(e.startsAt),
            link = DeepLink(LinkTarget.EXAM, e.id),
        )
    }
    for (a in assignments) {
        val due = a.dueAt ?: continue
        out += CalendarEvent(
            id = "a-${a.id}", date = due.toLocalDate(), kind = CalendarKind.ASSIGNMENT,
            title = a.title, subtitle = a.courseTitle,
            timeLabel = hmFa(due),
            link = DeepLink(LinkTarget.ASSIGNMENTS, a.id),
        )
    }
    for (p in plans) for (i in p.installments) {
        if (i.remainingRials == 0L) continue
        out += CalendarEvent(
            id = "i-${i.id}", date = i.dueDate, kind = CalendarKind.INSTALLMENT,
            title = "قسط ${i.number}", subtitle = "${p.courseTitle} · ${i.remainingRials.rials()}",
            timeLabel = null, link = DeepLink(LinkTarget.FINANCE),
        )
    }
    for ((n, h) in holidays.withIndex()) {
        out += CalendarEvent("h-$n", h.date, CalendarKind.HOLIDAY, h.title, "تعطیل رسمی", null, null)
    }
    return out.sortedWith(compareBy({ it.date }, { it.timeLabel ?: "" }, { it.kind.ordinal }))
}

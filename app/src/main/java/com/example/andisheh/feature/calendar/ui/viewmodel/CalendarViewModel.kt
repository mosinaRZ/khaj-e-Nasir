package com.example.andisheh.feature.calendar.ui.viewmodel

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.feature.calendar.domain.model.HolidayInfo
import com.example.andisheh.feature.calendar.domain.usecase.buildCalendarEvents
import com.example.andisheh.feature.calendar.ui.state.CalendarState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/** تقویم یکپارچه: کلاس‌ها، آزمون‌ها، مهلت تکلیف، اقساط و تعطیلات رسمی (از تنظیمات مدیر) */
internal class CalendarViewModel(container: AppContainer) : StudentScopedViewModel(container) {
    private val holidays = snapshotFlow { container.settings.holidays.map { HolidayInfo(it.date, it.title) } }

    val state: StateFlow<CalendarState> = forStudent { ctx ->
        combine(
            container.classes.observeClasses(ctx.studentId),
            container.exams.observeExams(ctx.studentId),
            container.grading.observeAssignments(ctx.studentId),
            container.finance.observePlans(ctx.studentId),
            holidays,
        ) { classes, exams, assignments, plans, hol ->
            CalendarState(
                isLoading = false,
                today = container.clock.today(),
                events = buildCalendarEvents(classes, exams, assignments, plans, hol),
            )
        }
    }.asState(CalendarState())
}

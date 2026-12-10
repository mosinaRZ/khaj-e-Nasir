package com.example.andisheh.feature.reports.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.feature.reports.domain.usecase.BuildAcademicReport
import com.example.andisheh.feature.reports.ui.state.ReportCardState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

internal class ReportCardViewModel(container: AppContainer) : StudentScopedViewModel(container) {
    private val build = BuildAcademicReport(
        container.classes, container.attendance, container.grading, container.scoring, container.clock,
    )

    val state: StateFlow<ReportCardState> = forStudent { ctx ->
        build(ctx.studentId, ctx.studentName).map { r ->
            ReportCardState(isLoading = false, report = r.copy(termTitle = container.scoring.currentTermTitle()))
        }
    }.asState(ReportCardState())
}

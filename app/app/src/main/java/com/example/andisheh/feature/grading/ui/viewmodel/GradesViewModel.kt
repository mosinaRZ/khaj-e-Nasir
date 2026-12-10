package com.example.andisheh.feature.grading.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.grading.domain.usecase.summarizeGrades
import com.example.andisheh.feature.grading.ui.state.GradesState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class GradesViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<GradesState> = combine(
        forStudent { c -> container.grading.observeAssignments(c.studentId) },
        forStudent { c -> container.grading.observeGrades(c.studentId) },
        forStudent { c -> container.grading.observeClassAverages(c.studentId) },
        container.clock.ticker(60_000L),
    ) { assignments, grades, averages, now ->
        GradesState(
            isLoading = false,
            now = now,
            assignments = assignments,
            grades = grades,
            summary = summarizeGrades(grades, averages),
        )
    }.asState(GradesState())
}

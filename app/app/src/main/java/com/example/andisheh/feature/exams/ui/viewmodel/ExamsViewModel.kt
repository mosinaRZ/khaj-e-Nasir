package com.example.andisheh.feature.exams.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.exams.domain.model.ExamStatus
import com.example.andisheh.feature.exams.domain.usecase.upcomingExams
import com.example.andisheh.feature.exams.ui.state.ExamsState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class ExamsViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<ExamsState> = combine(
        forStudent { c -> container.exams.observeExams(c.studentId) },
        forStudent { c -> container.grading.observeGrades(c.studentId) },
        container.clock.ticker(30_000L),
    ) { exams, grades, now ->
        val up = upcomingExams(exams, now)
        val futureCancelled = exams.filter { it.status == ExamStatus.CANCELLED && it.endsAt.isAfter(now) }
        val upcoming = (up + futureCancelled).sortedBy { it.startsAt }
        val ids = upcoming.map { it.id }.toSet()
        ExamsState(
            isLoading = false,
            now = now,
            next = up.firstOrNull(),
            upcoming = upcoming,
            past = exams.filter { it.id !in ids }.sortedByDescending { it.startsAt },
            gradeByExam = grades.filter { it.examId != null }.associateBy { it.examId!! },
        )
    }.asState(ExamsState())
}

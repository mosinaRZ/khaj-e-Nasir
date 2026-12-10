package com.example.andisheh.feature.education.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.education.ui.state.ClassDetailState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class ClassDetailViewModel(container: AppContainer, courseId: String) : StudentScopedViewModel(container) {
    val state: StateFlow<ClassDetailState> = combine(
        forStudent { ctx -> container.classes.observeClass(ctx.studentId, courseId) },
        container.clock.ticker(30_000L),
    ) { info, now -> ClassDetailState(isLoading = false, info = info, now = now) }
        .asState(ClassDetailState())
}

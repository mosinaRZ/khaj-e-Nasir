package com.example.andisheh.feature.education.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.education.ui.state.MyClassesState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class MyClassesViewModel(container: AppContainer) : StudentScopedViewModel(container) {
    private val filter = MutableStateFlow(0)

    val state: StateFlow<MyClassesState> = combine(
        forStudent { ctx -> container.classes.observeClasses(ctx.studentId) },
        container.clock.ticker(30_000L),
        filter,
    ) { classes, now, f -> MyClassesState(isLoading = false, classes = classes, now = now, filter = f) }
        .asState(MyClassesState())

    fun setFilter(index: Int) { filter.value = index }
}

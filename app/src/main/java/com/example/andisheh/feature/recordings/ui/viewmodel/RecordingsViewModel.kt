package com.example.andisheh.feature.recordings.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.feature.recordings.ui.state.RecordingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class RecordingsViewModel(container: AppContainer) : StudentScopedViewModel(container) {
    private val progress = MutableStateFlow<Map<String, Float>>(emptyMap())

    val state: StateFlow<RecordingsState> = combine(
        forStudent { ctx -> container.recordings.observe(ctx.studentId) },
        progress,
    ) { items, p -> RecordingsState(false, items, p, container.clock.today()) }
        .asState(RecordingsState())

    fun download(id: String) {
        if (progress.value.containsKey(id)) return
        progress.update { it + (id to 0f) }
        viewModelScope.launch {
            container.recordings.download(id).collect { p -> progress.update { it + (id to p) } }
            progress.update { it - id }
        }
    }
}

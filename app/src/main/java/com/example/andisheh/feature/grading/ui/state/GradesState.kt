package com.example.andisheh.feature.grading.ui.state

import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import com.example.andisheh.feature.grading.domain.model.GradeSummary
import java.time.LocalDateTime

internal data class GradesState(
    val isLoading: Boolean = true,
    val now: LocalDateTime = LocalDateTime.now(),
    val assignments: List<Assignment> = emptyList(),
    val grades: List<GradeEntry> = emptyList(),
    val summary: GradeSummary = GradeSummary(null, 0, null, emptyList()),
)

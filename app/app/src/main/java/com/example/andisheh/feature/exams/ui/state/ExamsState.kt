package com.example.andisheh.feature.exams.ui.state

import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import java.time.LocalDateTime

internal data class ExamsState(
    val isLoading: Boolean = true,
    val now: LocalDateTime = LocalDateTime.now(),
    val next: ExamEvent? = null,
    val upcoming: List<ExamEvent> = emptyList(),
    val past: List<ExamEvent> = emptyList(),
    /** نمره‌ی آزمون‌ها (examId ← GradeEntry) */
    val gradeByExam: Map<String, GradeEntry> = emptyMap(),
)

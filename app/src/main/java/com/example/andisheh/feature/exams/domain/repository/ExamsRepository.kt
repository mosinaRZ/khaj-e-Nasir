package com.example.andisheh.feature.exams.domain.repository

import com.example.andisheh.feature.exams.domain.model.ExamEvent
import kotlinx.coroutines.flow.Flow

internal interface ExamsRepository {
    /** همه‌ی آزمون‌های دوره‌های دانشجو (آینده و گذشته)، بر اساس زمان صعودی */
    fun observeExams(studentId: String): Flow<List<ExamEvent>>
}

package com.example.andisheh.feature.grading.domain.repository

import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import kotlinx.coroutines.flow.Flow

internal interface GradingRepository {
    /** جدیدترین اول */
    fun observeAssignments(studentId: String): Flow<List<Assignment>>
    fun observeGrades(studentId: String): Flow<List<GradeEntry>>
    /** میانگین هر دوره‌ی دانشجو (courseId ← میانگین بر مبنای ۲۰) در کل کلاس */
    fun observeClassAverages(studentId: String): Flow<Map<String, Double>>
}

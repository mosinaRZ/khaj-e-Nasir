package com.example.andisheh.feature.education.domain.repository

import com.example.andisheh.feature.education.domain.model.ClassInfo
import kotlinx.coroutines.flow.Flow

internal interface ClassesRepository {
    fun observeClasses(studentId: String): Flow<List<ClassInfo>>
    fun observeClass(studentId: String, courseId: String): Flow<ClassInfo?>
}

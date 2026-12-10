package com.example.andisheh.feature.exams.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.exams.domain.repository.ExamsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class FakeExamsRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : ExamsRepository {
    override fun observeExams(studentId: String): Flow<List<ExamEvent>> =
        snapshotFlow { school.coursesOf(studentId).toList() }.map { courses ->
            val today = clock.today()
            courses.flatMap { ExamSeed.examsFor(it, today) }.sortedBy { it.startsAt }
        }
}

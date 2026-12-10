package com.example.andisheh.feature.grading.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.demoChance
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.exams.data.repository.ExamSeed
import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.grading.domain.model.AssignmentCompletion
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import com.example.andisheh.feature.grading.domain.model.GradeKind
import com.example.andisheh.feature.grading.domain.repository.GradingRepository
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** تکلیف‌ها و نمره‌های نمونه‌ی قطعی، مرتبط با جلسه‌های واقعی SchoolStore و آزمون‌های ExamSeed */
internal class FakeGradingRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : GradingRepository {

    private val titles = mapOf(
        "ریاضی" to listOf("برگه‌ی تمرین مشتق", "مسائل ترکیبیات", "تمرین حد و پیوستگی", "مرور انتگرال", "مسائل چالشی"),
        "فیزیک" to listOf("مسائل سینماتیک", "گزارش آزمایش", "تمرین دینامیک", "مسائل کار و انرژی", "پروژه‌ی کوتاه نوسان"),
        "برنامه‌نویسی" to listOf("تمرین حلقه‌ها", "برنامه‌ی ماشین‌حساب", "تمرین لیست‌ها", "بازی حدس عدد", "پروژه‌ی دفترچه‌تلفن"),
        "رباتیک" to listOf("طراحی مدار ساده", "گزارش حسگر", "برنامه‌ی چراغ چشمک‌زن", "مونتاژ ربات", "مستند پروژه"),
    )

    private fun assignmentsFor(c: Course, now: LocalDateTime): List<Assignment> {
        val sessions = c.sessions.filter { !it.makeup }.sortedBy { it.date }
        if (sessions.isEmpty()) return emptyList()
        val list = titles[c.category] ?: titles.getValue("ریاضی")
        val t = LocalTime.of(c.slot.startMin / 60, c.slot.startMin % 60)
        return list.indices.mapNotNull { k ->
            val idx = k * 2
            if (idx >= sessions.size) return@mapNotNull null
            val created = LocalDateTime.of(sessions[idx].date, t)
            if (created.isAfter(now.plusDays(3))) return@mapNotNull null
            val due = if (idx + 1 < sessions.size) LocalDateTime.of(sessions[idx + 1].date, t) else created.plusDays(5)
            val id = "as-${c.id}-${k + 1}"
            val hasFile = demoChance(id + "f", 40)
            val completion = when {
                due.isAfter(now) -> AssignmentCompletion.PENDING
                demoChance(id + "d", 85) -> AssignmentCompletion.DONE
                else -> AssignmentCompletion.NOT_DONE
            }
            Assignment(
                id = id, courseId = c.id, courseTitle = c.title, title = list[k],
                details = "این تکلیف را مطابق مطالب جلسه‌ی ${idx + 1} حل کنید و برگه‌ی خود را در جلسه‌ی بعد به استاد نشان دهید. " +
                    "تصحیح و نمره‌دهی حضوری انجام می‌شود.",
                dueAt = due, sessionNumber = idx + 1,
                attachmentName = if (hasFile) "${list[k]}.pdf" else null,
                attachmentSizeKb = if (hasFile) 120 + demoInt(id + "s", 900) else null,
                createdAt = created, completion = completion,
            )
        }
    }

    override fun observeAssignments(studentId: String): Flow<List<Assignment>> =
        snapshotFlow { school.coursesOf(studentId).toList() }.map { courses ->
            val now = clock.now()
            courses.flatMap { assignmentsFor(it, now) }.sortedByDescending { it.createdAt }
        }

    private fun score(seed: String): Double = (24 + demoInt(seed, 17)) / 2.0

    override fun observeGrades(studentId: String): Flow<List<GradeEntry>> =
        snapshotFlow { school.coursesOf(studentId).toList() }.map { courses ->
            val now = clock.now()
            val today = clock.today()
            val out = mutableListOf<GradeEntry>()
            for (c in courses) {
                val teacher = school.user(c.teacherId)?.name ?: "استاد"
                for (a in assignmentsFor(c, now)) {
                    if (a.completion == AssignmentCompletion.DONE && demoChance(a.id + studentId + "g", 80)) {
                        out += GradeEntry(
                            id = "gr-${a.id}-$studentId", studentId = studentId, courseId = c.id, courseTitle = c.title,
                            title = a.title, score = score(a.id + studentId), maxScore = 20.0, kind = GradeKind.ASSIGNMENT,
                            note = "", recordedAt = (a.dueAt ?: a.createdAt).plusDays(1), recordedBy = teacher,
                            assignmentId = a.id, examId = null,
                        )
                    }
                }
                for (e in ExamSeed.doneExams(c, today)) {
                    out += GradeEntry(
                        id = "gr-${e.id}-$studentId", studentId = studentId, courseId = c.id, courseTitle = c.title,
                        title = e.title, score = score(e.id + studentId), maxScore = 20.0, kind = GradeKind.EXAM_INPERSON,
                        note = "تصحیح حضوری انجام شد.", recordedAt = e.endsAt.plusDays(3), recordedBy = teacher,
                        assignmentId = null, examId = e.id,
                    )
                }
                if (c.doneCount >= 3) {
                    out += GradeEntry(
                        id = "gr-part-${c.id}-$studentId", studentId = studentId, courseId = c.id, courseTitle = c.title,
                        title = "مشارکت کلاسی", score = score(c.id + studentId + "p"), maxScore = 20.0, kind = GradeKind.OTHER,
                        note = "ارزیابی مشارکت در کلاس", recordedAt = now.minusDays(5), recordedBy = teacher,
                        assignmentId = null, examId = null,
                    )
                }
            }
            out.filter { !it.recordedAt.isAfter(now) }.sortedByDescending { it.recordedAt }
        }

    override fun observeClassAverages(studentId: String): Flow<Map<String, Double>> =
        snapshotFlow { school.coursesOf(studentId).map { it.id } }.map { ids ->
            ids.associateWith { 13.0 + demoInt(it + "avg", 40) / 10.0 }
        }
}

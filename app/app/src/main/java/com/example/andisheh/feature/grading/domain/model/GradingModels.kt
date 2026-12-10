package com.example.andisheh.feature.grading.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDateTime

/* تکلیف و نمرات (spec §۵.۱۳): تحویل در برنامه نیست؛ تصحیح حضوری و ثبت نمره توسط استاد */

internal enum class AssignmentCompletion(val label: String, val severity: Severity) {
    PENDING("در انتظار بررسی استاد", Severity.NEUTRAL),
    DONE("انجام شد", Severity.POSITIVE),
    NOT_DONE("انجام نشد", Severity.NEGATIVE),
}

internal data class Assignment(
    val id: String,
    val courseId: String,
    val courseTitle: String,
    val title: String,
    val details: String,
    val dueAt: LocalDateTime?,
    val sessionNumber: Int?,
    val attachmentName: String?,
    val attachmentSizeKb: Int?,
    val createdAt: LocalDateTime,
    val completion: AssignmentCompletion,
)

internal enum class GradeKind(val label: String) {
    ASSIGNMENT("تکلیف"), EXAM_INPERSON("آزمون حضوری"), OTHER("سایر")
}

internal data class GradeEntry(
    val id: String,
    val studentId: String,
    val courseId: String,
    val courseTitle: String,
    val title: String,
    val score: Double,
    val maxScore: Double,            // پیش‌فرض ۲۰
    val kind: GradeKind,
    val note: String,
    val recordedAt: LocalDateTime,
    val recordedBy: String,
    val assignmentId: String?,
    val examId: String?,
) {
    val ratio: Float get() = if (maxScore <= 0.0) 0f else (score / maxScore).toFloat().coerceIn(0f, 1f)
    /** نمره بر مبنای ۲۰ برای مقایسه و میانگین */
    val outOf20: Double get() = if (maxScore <= 0.0) 0.0 else score / maxScore * 20.0
}

internal data class CourseGradeStat(
    val courseId: String,
    val courseTitle: String,
    val average20: Double,
    val classAverage20: Double?,
    val count: Int,
)

internal data class GradeSummary(
    val average20: Double?,
    val count: Int,
    val best: GradeEntry?,
    val byCourse: List<CourseGradeStat>,
)

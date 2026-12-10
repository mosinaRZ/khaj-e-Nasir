package com.example.andisheh.feature.reports.domain.model

/* گزارش تحصیلی دانشجو/والد (spec §۵.۱۱): حضور، نمره، امتیاز و رتبه، وضعیت نسبت به میانگین */

internal data class CourseReport(
    val courseId: String,
    val courseTitle: String,
    val teacherName: String,
    val heldSessions: Int,
    val totalSessions: Int,
    val attendanceRate: Float?,      // null = هنوز جلسه‌ای ثبت نشده
    val present: Int,
    val late: Int,
    val absent: Int,
    val gradeAverage20: Double?,
    val classGradeAverage20: Double?,
    val gradeCount: Int,
)

internal data class AcademicReport(
    val studentName: String,
    val termTitle: String?,
    val courses: List<CourseReport>,
    val attendanceRate: Float?,
    val gradeAverage20: Double?,
    val scoreTotal: Int,
    val scoreRank: Int,
    val scorePopulation: Int,
    val scoreAverage: Double,
    val streak: Int,
    val strengths: List<String>,     // نکته‌های مثبت خودکار («حضور شما ۹۵٪ است»)
    val warnings: List<String>,      // نکته‌های نیازمند توجه («۲ غیبت غیرموجه»)
)

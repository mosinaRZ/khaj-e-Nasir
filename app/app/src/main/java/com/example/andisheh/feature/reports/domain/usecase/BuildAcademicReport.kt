package com.example.andisheh.feature.reports.domain.usecase

import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.feature.attendance.domain.repository.AttendanceRepository
import com.example.andisheh.feature.attendance.domain.usecase.summarize
import com.example.andisheh.feature.education.domain.model.SessionState
import com.example.andisheh.feature.education.domain.repository.ClassesRepository
import com.example.andisheh.feature.grading.domain.repository.GradingRepository
import com.example.andisheh.feature.grading.domain.usecase.summarizeGrades
import com.example.andisheh.feature.reports.domain.model.AcademicReport
import com.example.andisheh.feature.reports.domain.model.CourseReport
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.repository.ScoringRepository
import com.example.andisheh.feature.scoring.domain.usecase.buildScoreOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** گزارش تحصیلی (spec §۵.۱۱): حضور + نمره + امتیاز/رتبه و مقایسه با میانگین */
internal class BuildAcademicReport(
    private val classes: ClassesRepository,
    private val attendance: AttendanceRepository,
    private val grading: GradingRepository,
    private val scoring: ScoringRepository,
    private val clock: AppClock,
) {
    operator fun invoke(studentId: String, studentName: String): Flow<AcademicReport> = combine(
        classes.observeClasses(studentId),
        attendance.observeRecords(studentId),
        grading.observeGrades(studentId),
        grading.observeClassAverages(studentId),
        scoring.observeLedger(studentId),
        scoring.observeStandings(LeaderScope.ALL),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        build(
            studentId, studentName,
            values[0] as List<com.example.andisheh.feature.education.domain.model.ClassInfo>,
            values[1] as List<com.example.andisheh.feature.attendance.domain.model.AttendanceRecord>,
            values[2] as List<com.example.andisheh.feature.grading.domain.model.GradeEntry>,
            values[3] as Map<String, Double>,
            values[4] as List<com.example.andisheh.feature.scoring.domain.model.ScoreItem>,
            values[5] as List<com.example.andisheh.feature.scoring.domain.model.StandingRow>,
        )
    }

    private fun build(
        studentId: String,
        studentName: String,
        classList: List<com.example.andisheh.feature.education.domain.model.ClassInfo>,
        records: List<com.example.andisheh.feature.attendance.domain.model.AttendanceRecord>,
        grades: List<com.example.andisheh.feature.grading.domain.model.GradeEntry>,
        classAverages: Map<String, Double>,
        ledger: List<com.example.andisheh.feature.scoring.domain.model.ScoreItem>,
        standings: List<com.example.andisheh.feature.scoring.domain.model.StandingRow>,
    ): AcademicReport {
        val overall = summarize(records)
        val gradeSummary = summarizeGrades(grades, classAverages)
        val overview = buildScoreOverview(ledger, standings, studentId, clock.now())
        val courses = classList.map { c ->
            val s = summarize(records.filter { it.courseId == c.courseId })
            val g = gradeSummary.byCourse.firstOrNull { it.courseId == c.courseId }
            CourseReport(
                courseId = c.courseId,
                courseTitle = c.title,
                teacherName = c.teacherName,
                heldSessions = c.sessions.count { it.state == SessionState.HELD },
                totalSessions = c.totalSessions,
                attendanceRate = if (s.recorded == 0) null else s.rate,
                present = s.present, late = s.late, absent = s.absent,
                gradeAverage20 = g?.average20,
                classGradeAverage20 = classAverages[c.courseId],
                gradeCount = g?.count ?: 0,
            )
        }
        val strengths = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        if (overall.recorded > 0 && overall.rate >= 0.9f) strengths += "نرخ حضور شما ${percentFa(overall.rate)} است؛ عالی!"
        if (overall.streak >= 3) strengths += "${overall.streak.fa()} جلسه‌ی متوالی به‌موقع حاضر بوده‌اید."
        if (overview.deltaFromAverage > 0) strengths += "امتیاز شما از میانگین آموزشگاه بالاتر است."
        if (overall.unexcusedAbsent >= 2) warnings += "${overall.unexcusedAbsent.fa()} غیبت غیرموجه ثبت شده است؛ برای غیبت‌های بعدی از «اطلاع غیبت» استفاده کنید."
        if (overall.recorded > 0 && overall.rate < 0.75f) warnings += "نرخ حضور ${percentFa(overall.rate)} است و از ۷۵٪ کمتر است."
        courses.forEach { c ->
            val avg = c.gradeAverage20
            val cls = c.classGradeAverage20
            if (avg != null && cls != null && avg + 0.5 < cls) warnings += "میانگین نمره‌ی «${c.courseTitle}» از میانگین کلاس پایین‌تر است."
        }
        return AcademicReport(
            studentName = studentName,
            termTitle = null,
            courses = courses,
            attendanceRate = if (overall.recorded == 0) null else overall.rate,
            gradeAverage20 = gradeSummary.average20,
            scoreTotal = overview.total,
            scoreRank = overview.rank,
            scorePopulation = overview.population,
            scoreAverage = overview.average,
            streak = overall.streak,
            strengths = strengths,
            warnings = warnings,
        )
    }
}

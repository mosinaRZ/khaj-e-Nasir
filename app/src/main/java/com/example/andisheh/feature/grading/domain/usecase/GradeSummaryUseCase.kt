package com.example.andisheh.feature.grading.domain.usecase

import com.example.andisheh.feature.grading.domain.model.CourseGradeStat
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import com.example.andisheh.feature.grading.domain.model.GradeSummary

/** میانگین نمره‌ها بر مبنای ۲۰ (کل و به‌تفکیک دوره) */
internal fun summarizeGrades(grades: List<GradeEntry>, classAverages: Map<String, Double> = emptyMap()): GradeSummary {
    if (grades.isEmpty()) return GradeSummary(null, 0, null, emptyList())
    val byCourse = grades.groupBy { it.courseId }.map { (cid, list) ->
        CourseGradeStat(
            courseId = cid,
            courseTitle = list.first().courseTitle,
            average20 = list.map { it.outOf20 }.average(),
            classAverage20 = classAverages[cid],
            count = list.size,
        )
    }.sortedBy { it.courseTitle }
    return GradeSummary(
        average20 = grades.map { it.outOf20 }.average(),
        count = grades.size,
        best = grades.maxByOrNull { it.outOf20 },
        byCourse = byCourse,
    )
}

package com.example.andisheh.feature.scoring.domain.usecase

import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.AttendanceStatus
import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.grading.domain.model.AssignmentCompletion
import com.example.andisheh.feature.scoring.domain.model.LeaderRow
import com.example.andisheh.feature.scoring.domain.model.ScoreItem
import com.example.andisheh.feature.scoring.domain.model.ScoreOverview
import com.example.andisheh.feature.scoring.domain.model.ScoreSource
import com.example.andisheh.feature.scoring.domain.model.StandingRow
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** مقادیر پیش‌فرض قواعد امتیاز خودکار (پیوست ب-۱) */
internal object DefaultScoringRules {
    const val ON_TIME = 2
    const val LATE = -1
    const val ABSENT_UNEXCUSED = -3
    const val ABSENT_EXCUSED = 0
    const val ASSIGNMENT_DONE = 2
    const val ASSIGNMENT_NOT_DONE = -2
}

/**
 * رتبه‌بندی با رتبه‌ی مشترک (۱، ۱، ۳) — پیوست ب-۲. مرتب‌سازی: امتیاز نزولی، سپس نام.
 */
internal fun rankStandings(rows: List<StandingRow>, meId: String?): List<LeaderRow> {
    val sorted = rows.sortedWith(compareByDescending<StandingRow> { it.total }.thenBy { it.name })
    var lastTotal: Int? = null
    var lastRank = 0
    return sorted.mapIndexed { i, r ->
        val rank = if (lastTotal == r.total) lastRank else i + 1
        lastTotal = r.total
        lastRank = rank
        LeaderRow(r.studentId, r.name, r.total, rank, isMe = r.studentId == meId)
    }
}

/** مجموع مؤثر یک دفتر (ردیف‌های باطل‌شده حساب نمی‌شوند) */
internal fun List<ScoreItem>.effectiveTotal(): Int = filter { !it.reversed }.sumOf { it.delta }

/** خلاصه‌ی «امتیاز من» نسبت به میانگین آموزشگاه (spec §۵.۵: فاصله‌ی فرد تا میانگین) */
internal fun buildScoreOverview(
    ledger: List<ScoreItem>,
    standings: List<StandingRow>,
    meId: String,
    now: LocalDateTime,
): ScoreOverview {
    val ranked = rankStandings(standings, meId)
    val me = ranked.firstOrNull { it.isMe }
    val total = me?.total ?: ledger.effectiveTotal()
    val avg = if (standings.isEmpty()) 0.0 else standings.map { it.total }.average()
    val week = ledger.filter { !it.reversed && ChronoUnit.DAYS.between(it.at, now) in 0..6 }.sumOf { it.delta }
    return ScoreOverview(
        total = total,
        rank = me?.rank ?: ranked.size + 1,
        population = ranked.size,
        average = avg,
        deltaFromAverage = total - avg,
        weekDelta = week,
        positiveCount = ledger.count { !it.reversed && it.delta > 0 },
        negativeCount = ledger.count { !it.reversed && it.delta < 0 },
    )
}

/**
 * ساخت دفتر خودکار از حضور و غیاب و علامت تکلیف (پیوست ب-۱ و ب-۲).
 * یکتایی: برای هر (قاعده، جلسه/تکلیف، دانشجو) فقط یک ردیف. [multiplierOf] ضریب رویداد را برای تاریخ/دوره می‌دهد.
 */
internal fun buildAutoLedger(
    studentId: String,
    attendance: List<AttendanceRecord>,
    assignments: List<Assignment>,
    multiplierOf: (courseId: String, at: LocalDateTime) -> Double = { _, _ -> 1.0 },
): List<ScoreItem> {
    val out = mutableListOf<ScoreItem>()
    for (r in attendance) {
        val (base, title) = when {
            r.status == AttendanceStatus.PRESENT -> DefaultScoringRules.ON_TIME to "حضور به‌موقع"
            r.status == AttendanceStatus.LATE -> DefaultScoringRules.LATE to "تأخیر"
            r.excused -> DefaultScoringRules.ABSENT_EXCUSED to "غیبت با اطلاع قبلی"
            else -> DefaultScoringRules.ABSENT_UNEXCUSED to "غیبت غیرموجه"
        }
        if (base == 0) continue
        val at = r.date.atTime(12, 0)
        val m = if (base > 0) multiplierOf(r.courseId, at) else 1.0
        out += ScoreItem(
            id = "auto-att-${r.sessionId}-$studentId",
            studentId = studentId,
            delta = Math.round(base * m).toInt(),
            source = ScoreSource.AUTO,
            title = title,
            reason = "جلسه‌ی ${r.sessionNumber} · ${r.courseTitle}",
            courseTitle = r.courseTitle,
            at = at,
            multiplier = m,
            reversed = false,
        )
    }
    for (a in assignments) {
        val base = when (a.completion) {
            AssignmentCompletion.DONE -> DefaultScoringRules.ASSIGNMENT_DONE
            AssignmentCompletion.NOT_DONE -> DefaultScoringRules.ASSIGNMENT_NOT_DONE
            AssignmentCompletion.PENDING -> continue
        }
        val at = a.dueAt ?: a.createdAt
        val m = if (base > 0) multiplierOf(a.courseId, at) else 1.0
        out += ScoreItem(
            id = "auto-asg-${a.id}-$studentId",
            studentId = studentId,
            delta = Math.round(base * m).toInt(),
            source = ScoreSource.AUTO,
            title = if (base > 0) "تکلیف انجام‌شده" else "تکلیف انجام‌نشده",
            reason = "${a.title} · ${a.courseTitle}",
            courseTitle = a.courseTitle,
            at = at,
            multiplier = m,
            reversed = false,
        )
    }
    return out.sortedByDescending { it.at }
}

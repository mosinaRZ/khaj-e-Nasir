package com.example.andisheh.feature.scoring.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.attendance.domain.repository.AttendanceRepository
import com.example.andisheh.feature.grading.domain.repository.GradingRepository
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.model.ScoreEventInfo
import com.example.andisheh.feature.scoring.domain.model.ScoreItem
import com.example.andisheh.feature.scoring.domain.model.ScoreSource
import com.example.andisheh.feature.scoring.domain.model.StandingRow
import com.example.andisheh.feature.scoring.domain.repository.ScoringRepository
import com.example.andisheh.feature.scoring.domain.usecase.buildAutoLedger
import com.example.andisheh.feature.scoring.domain.usecase.effectiveTotal
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** دفتر امتیاز نمونه: قواعد خودکار پیوست ب روی حضور/تکلیف + چند ثبت دستی قطعی + هم‌کلاسی‌های نمایشی برای لیدربورد */
internal class FakeScoringRepository(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    private val attendance: AttendanceRepository,
    private val grading: GradingRepository,
    private val clock: AppClock,
) : ScoringRepository {

    private val synthetic = listOf(
        "آرین موسوی", "مهسا کریمی", "پارسا احمدی", "الهام رضایی", "سینا جعفری", "نرگس حسینی",
        "امیررضا صادقی", "ترانه قاسمی", "یاسین رحیمی", "هلیا نوری", "بردیا طاهری", "ستایش عباسی",
        "محمدطاها فتحی", "غزل مرادی", "آرمان کاظمی‌نژاد", "دینا شریفی", "رادین انصاری", "پانیذ ملکی",
        "کاوه یزدانی", "نیلوفر سلطانی", "ارشیا بهرامی", "مینا زارعی", "آبتین قربانی", "رها اسدی",
    )

    private fun manualFor(studentId: String, now: LocalDateTime): List<ScoreItem> {
        val course = school.coursesOf(studentId).firstOrNull()?.title
        val teacher = school.coursesOf(studentId).firstOrNull()?.let { school.user(it.teacherId)?.name } ?: "استاد"
        fun item(n: Int, delta: Int, title: String, reason: String, daysAgo: Long, reversed: Boolean = false) = ScoreItem(
            id = "man-$studentId-$n", studentId = studentId, delta = delta, source = ScoreSource.MANUAL,
            title = title, reason = reason, courseTitle = course, at = now.minusDays(daysAgo).withHour(11).withMinute(0),
            multiplier = 1.0, reversed = reversed,
        )
        val out = mutableListOf<ScoreItem>()
        if (demoInt(studentId + "m1", 100) < 80) out += item(1, 1, "مشارکت فعال", "پاسخ به سؤال‌های کلاس ($teacher)", 2 + demoInt(studentId + "d1", 5).toLong())
        if (demoInt(studentId + "m2", 100) < 60) out += item(2, 2, "کمک به هم‌کلاسی", "توضیح یک مسئله به هم‌کلاسی", 6 + demoInt(studentId + "d2", 6).toLong())
        if (demoInt(studentId + "m3", 100) < 40) out += item(3, -1, "بی‌نظمی", "صحبت در حین تدریس", 4L)
        if (demoInt(studentId + "m4", 100) < 50) out += item(4, -2, "بی‌نظمی", "ثبت اشتباه؛ توسط استاد باطل شد", 9L, reversed = true)
        return out
    }

    private suspend fun ledgerOf(studentId: String): List<ScoreItem> {
        val now = clock.now()
        val records = attendance.observeRecords(studentId).first()
        val assignments = grading.observeAssignments(studentId).first()
        return buildLedger(studentId, records, assignments, now)
    }

    private fun buildLedger(
        studentId: String,
        records: List<com.example.andisheh.feature.attendance.domain.model.AttendanceRecord>,
        assignments: List<com.example.andisheh.feature.grading.domain.model.Assignment>,
        now: LocalDateTime,
    ): List<ScoreItem> {
        val auto = buildAutoLedger(studentId, records, assignments) { courseId, at ->
            school.multiplierFor(courseId, at.toLocalDate()).toDouble()
        }
        return (auto + manualFor(studentId, now)).sortedByDescending { it.at }
    }

    override fun observeLedger(studentId: String): Flow<List<ScoreItem>> =
        combine(
            attendance.observeRecords(studentId),
            grading.observeAssignments(studentId),
            snapshotFlow { school.events.toList() },
        ) { records, assignments, _ -> buildLedger(studentId, records, assignments, clock.now()) }

    override fun observeStandings(scope: LeaderScope): Flow<List<StandingRow>> =
        snapshotFlow { school.students().map { it.id to it.name } }.map { students ->
            val term = settings.currentTerm(clock.today())
            val real = students.map { (id, name) ->
                val ledger = ledgerOf(id)
                val scoped = if (scope == LeaderScope.CURRENT_TERM && term != null) {
                    ledger.filter { term.contains(it.at.toLocalDate()) }
                } else ledger
                StandingRow(id, name, scoped.effectiveTotal())
            }
            val fake = synthetic.map { name ->
                val cur = demoInt(name + "cur", 46) - 3
                val total = if (scope == LeaderScope.ALL) cur + 30 + demoInt(name + "old", 120) else cur
                StandingRow("demo-" + name.hashCode(), name, total)
            }
            real + fake
        }

    override fun observeEvents(): Flow<List<ScoreEventInfo>> =
        snapshotFlow { school.events.toList() }.map { events ->
            events.filter { it.enabled }.map { e ->
                ScoreEventInfo(
                    id = e.id, title = e.title, multiplier = e.multiplier.toDouble(),
                    start = e.start, end = e.end, courseTitle = school.course(e.courseId)?.title,
                )
            }.sortedBy { it.start }
        }

    override fun currentTermTitle(): String? = settings.currentTerm(clock.today())?.title
}

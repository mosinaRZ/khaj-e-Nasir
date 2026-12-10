package com.example.andisheh.feature.attendance.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.common.demoChance
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.feature.account.domain.model.StudentContext
import com.example.andisheh.feature.attendance.domain.model.AbsenceNotice
import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.AttendanceStatus
import com.example.andisheh.feature.attendance.domain.model.NoticeableSession
import com.example.andisheh.feature.attendance.domain.repository.AttendanceRepository
import com.example.andisheh.feature.attendance.domain.usecase.DEFAULT_GRACE_MINUTES
import com.example.andisheh.feature.attendance.domain.usecase.statusForLateMinutes
import com.example.andisheh.feature.attendance.domain.usecase.validateNoticeReason
import com.example.andisheh.feature.education.data.repository.sessionNumbers
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** حضور و غیابِ قطعیِ نمونه روی جلسه‌های «برگزارشده»ی دوره‌های دانشجو + اطلاع‌های غیبت در حافظه */
internal class FakeAttendanceRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : AttendanceRepository {

    private val userNotices = MutableStateFlow<List<AbsenceNotice>>(emptyList())
    private var seq = 1

    init { seedFutureNotice() }

    private fun startOf(c: Course, date: LocalDate): LocalDateTime =
        LocalDateTime.of(date, LocalTime.of(c.slot.startMin / 60, c.slot.startMin % 60))

    private fun teacherName(c: Course) = school.user(c.teacherId)?.name ?: "استاد"

    private class Gen(val records: List<AttendanceRecord>, val excusedNotices: List<AbsenceNotice>)

    private fun generate(studentId: String): Gen {
        val records = mutableListOf<AttendanceRecord>()
        val notices = mutableListOf<AbsenceNotice>()
        val student = school.user(studentId)?.name ?: studentId
        for (c in school.coursesOf(studentId)) {
            val numbers = sessionNumbers(c)
            for (s in c.sessions.filter { it.status == SessionStatus.DONE }) {
                val seed = "att-$studentId-${s.id}"
                val roll = demoInt(seed, 100)
                val (status, late) = when {
                    roll < 70 -> AttendanceStatus.PRESENT to demoInt("$seed-m", 6)
                    roll < 80 -> AttendanceStatus.PRESENT to (6 + demoInt("$seed-m", 10))
                    roll < 92 -> AttendanceStatus.LATE to (16 + demoInt("$seed-m", 25))
                    else -> AttendanceStatus.ABSENT to 0
                }
                val finalStatus = if (status == AttendanceStatus.ABSENT) status else statusForLateMinutes(late, DEFAULT_GRACE_MINUTES)
                val excused = finalStatus == AttendanceStatus.ABSENT && demoChance("$seed-x", 40)
                val number = numbers[s.id] ?: 0
                records += AttendanceRecord(
                    id = "ar-$studentId-${s.id}", studentId = studentId, courseId = c.id, courseTitle = c.title,
                    sessionId = s.id, sessionNumber = number, date = s.date, status = finalStatus,
                    lateMinutes = late, excused = excused,
                    note = if (excused) "غیبت با اطلاع قبلی" else null,
                    recordedBy = teacherName(c),
                )
                if (excused) {
                    val start = startOf(c, s.date)
                    notices += AbsenceNotice(
                        id = "an-auto-$studentId-${s.id}", studentId = studentId, courseId = c.id, courseTitle = c.title,
                        sessionId = s.id, sessionNumber = number, sessionStart = start,
                        reason = "مسافرت خانوادگی", createdAt = start.minusDays(1), createdBy = student,
                    )
                }
            }
        }
        return Gen(records.sortedByDescending { it.date }, notices)
    }

    override fun observeRecords(studentId: String): Flow<List<AttendanceRecord>> =
        snapshotFlow { generate(studentId).records }

    override fun observeNotices(studentId: String): Flow<List<AbsenceNotice>> =
        combine(snapshotFlow { generate(studentId).excusedNotices }, userNotices) { auto, mine ->
            (auto + mine.filter { it.studentId == studentId }).sortedByDescending { it.sessionStart }
        }

    override fun observeNoticeable(studentId: String): Flow<List<NoticeableSession>> =
        combine(snapshotFlow { futureSessions(studentId) }, userNotices) { future, mine ->
            val notified = mine.filter { it.studentId == studentId }.map { it.sessionId }.toSet()
            future.map { it.copy(alreadyNotified = it.sessionId in notified) }
        }

    private fun futureSessions(studentId: String): List<NoticeableSession> {
        val now = clock.now()
        return school.coursesOf(studentId).filter { !it.paused }.flatMap { c ->
            val numbers = sessionNumbers(c)
            c.sessions.filter { it.status == SessionStatus.PLANNED && startOf(c, it.date).isAfter(now) }.map {
                NoticeableSession(it.id, c.id, c.title, numbers[it.id] ?: 0, startOf(c, it.date), alreadyNotified = false)
            }
        }.sortedBy { it.start }.take(12)
    }

    override suspend fun submitNotice(ctx: StudentContext, sessionId: String, reason: String): Outcome<AbsenceNotice> {
        if (ctx.readOnly) return Outcome.Fail("در حالت فقط‌خواندنی امکان ثبت اطلاع غیبت نیست")
        validateNoticeReason(reason)?.let { return Outcome.Fail(it) }
        val target = futureSessions(ctx.studentId).firstOrNull { it.sessionId == sessionId }
            ?: return Outcome.Fail("این جلسه برگزار شده یا قابل ثبت اطلاع غیبت نیست")
        if (userNotices.value.any { it.studentId == ctx.studentId && it.sessionId == sessionId }) {
            return Outcome.Fail("برای این جلسه قبلاً اطلاع غیبت ثبت شده است")
        }
        val n = AbsenceNotice(
            id = "an-${seq++}", studentId = ctx.studentId, courseId = target.courseId, courseTitle = target.courseTitle,
            sessionId = sessionId, sessionNumber = target.number, sessionStart = target.start,
            reason = reason.trim(), createdAt = clock.now(), createdBy = ctx.actorName,
        )
        userNotices.value = userNotices.value + n
        return Outcome.Ok(n)
    }

    override suspend fun cancelNotice(ctx: StudentContext, noticeId: String): Outcome<Unit> {
        if (ctx.readOnly) return Outcome.Fail("در حالت فقط‌خواندنی امکان لغو نیست")
        val n = userNotices.value.firstOrNull { it.id == noticeId && it.studentId == ctx.studentId }
            ?: return Outcome.Fail("این اطلاع قابل لغو نیست")
        if (!n.sessionStart.isAfter(clock.now())) return Outcome.Fail("زمان جلسه گذشته است و اطلاع قابل لغو نیست")
        userNotices.value = userNotices.value.filter { it.id != noticeId }
        return Outcome.Ok(Unit)
    }

    private fun seedFutureNotice() {
        val student = school.user("u1") ?: return
        val parent = school.user("u5")?.name ?: "والد"
        val first = futureSessions(student.id).firstOrNull() ?: return
        userNotices.value = listOf(
            AbsenceNotice(
                id = "an-seed", studentId = student.id, courseId = first.courseId, courseTitle = first.courseTitle,
                sessionId = first.sessionId, sessionNumber = first.number, sessionStart = first.start,
                reason = "مراسم خانوادگی", createdAt = clock.now().minusHours(3), createdBy = parent,
            ),
        )
    }
}

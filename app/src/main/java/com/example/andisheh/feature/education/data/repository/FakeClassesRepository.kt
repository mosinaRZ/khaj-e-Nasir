package com.example.andisheh.feature.education.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.Severity
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.CourseStatus
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.education.domain.model.SessionState
import com.example.andisheh.feature.education.domain.repository.ClassesRepository
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * نسخه‌ی نمونه: از SchoolStore (همان داده‌ی پنل مدیریت) می‌خواند؛ هر تغییر رییس زنده دیده می‌شود.
 * با اتصال بک‌اند با پیاده‌سازی Room + Remote عوض می‌شود.
 */
internal class FakeClassesRepository(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    @Suppress("unused") private val clock: AppClock,
) : ClassesRepository {

    override fun observeClasses(studentId: String): Flow<List<ClassInfo>> =
        snapshotFlow { school.coursesOf(studentId).map { toInfo(it) } }

    override fun observeClass(studentId: String, courseId: String): Flow<ClassInfo?> =
        observeClasses(studentId).map { list -> list.firstOrNull { it.courseId == courseId } }

    private fun toInfo(c: Course): ClassInfo {
        val numbers = sessionNumbers(c)
        val holidays = settings.holidays.associateBy { it.date }
        val sessions = c.sessions.sortedBy { it.date }.map { s ->
            val number = numbers[s.id] ?: 0
            val state = when {
                s.status == SessionStatus.DONE -> SessionState.HELD
                s.status == SessionStatus.CANCELLED -> SessionState.CANCELLED
                c.paused -> SessionState.SUSPENDED
                else -> SessionState.PLANNED
            }
            val holidayNote = holidays[s.date]?.let { "تعطیل رسمی: ${it.title}" }
            ClassSession(
                id = s.id,
                courseId = c.id,
                number = number,
                start = LocalDateTime.of(s.date, LocalTime.of(c.slot.startMin / 60, c.slot.startMin % 60)),
                end = LocalDateTime.of(s.date, LocalTime.of(c.slot.endMin / 60, c.slot.endMin % 60)),
                mode = demoSessionMode(c.category, number),
                room = c.room,
                topic = demoTopic(c.category, number, future = state == SessionState.PLANNED),
                state = state,
                makeup = s.makeup,
                note = listOfNotNull(s.note.ifBlank { null }, holidayNote).joinToString(" · "),
            )
        }
        return ClassInfo(
            courseId = c.id,
            title = c.title,
            category = c.category,
            teacherName = school.user(c.teacherId)?.name ?: "—",
            monitorName = school.user(c.monitorId)?.name,
            isStudentMonitor = false,
            room = c.room,
            weekdays = c.days,
            timeLabel = c.slot.format(),
            description = descriptionFor(c),
            graceMinutes = 15,
            totalSessions = c.totalSessions,
            statusLabel = c.status.label,
            statusSeverity = when (c.status) {
                CourseStatus.RUNNING -> Severity.POSITIVE
                CourseStatus.ENROLLING -> Severity.ACCENT
                CourseStatus.FULL -> Severity.CAUTION
                CourseStatus.PAUSED -> Severity.NEGATIVE
                CourseStatus.ENDED -> Severity.NEUTRAL
            },
            sessions = sessions,
        )
    }

    private fun descriptionFor(c: Course): String {
        val days = c.days.joinToString("، ") { WEEK[it] }
        val base = when (c.category) {
            "ریاضی" -> "تقویت مهارت حل مسئله و تفکر تحلیلی با تمرین‌های مرحله‌ای."
            "فیزیک" -> "مفاهیم بنیادی فیزیک با آزمایش، مسئله‌حل‌کنی و جلسه‌های آنلاین مکمل."
            "برنامه‌نویسی" -> "یادگیری برنامه‌نویسی از پایه تا ساخت پروژه‌ی کوچک."
            "رباتیک" -> "ساخت و برنامه‌ریزی ربات در کارگاه به‌صورت عملی و تیمی."
            else -> "دوره‌ی آموزشی آموزشگاه."
        }
        return "$base کلاس‌ها ${days}‌ها در ${c.room} برگزار می‌شود.".toFa()
    }
}

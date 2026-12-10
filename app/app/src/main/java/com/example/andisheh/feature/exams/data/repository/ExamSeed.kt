package com.example.andisheh.feature.exams.data.repository

import com.example.andisheh.core.common.demoChance
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.common.demoPick
import com.example.andisheh.core.model.Course
import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.exams.domain.model.ExamStatus
import com.example.andisheh.feature.exams.domain.usecase.DEFAULT_EXAM_REMINDERS
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** داده‌ی نمونه‌ی قطعی آزمون‌ها؛ هم Fake آزمون و هم Fake نمره از همین‌جا می‌خوانند (شناسه: ex-{courseId}-{n}) */
internal object ExamSeed {

    private val topicsByCategory: Map<String, List<String>> = mapOf(
        "ریاضی" to listOf("حد و پیوستگی", "مشتق و کاربردها", "انتگرال", "دنباله‌ها و سری‌ها", "ترکیبیات"),
        "فیزیک" to listOf("سینماتیک", "دینامیک", "کار و انرژی", "الکتریسیته‌ی ساکن", "نوسان"),
        "برنامه‌نویسی" to listOf("متغیرها و شرط‌ها", "حلقه‌ها", "تابع‌ها", "لیست و دیکشنری", "کار با فایل"),
        "رباتیک" to listOf("حسگرها", "موتورها", "مدار پایه", "برنامه‌ریزی آردوینو"),
    )

    private val notesByCategory: Map<String, String> = mapOf(
        "ریاضی" to "ماشین‌حساب ساده، مداد و پاک‌کن همراه داشته باشید.",
        "فیزیک" to "ماشین‌حساب مهندسی و خط‌کش لازم است؛ برگه‌ی فرمول داده می‌شود.",
        "برنامه‌نویسی" to "آزمون روی کاغذ است؛ فقط خودکار و مداد بیاورید.",
        "رباتیک" to "دفترچه‌ی یادداشت و مدار آموزشی کلاس را همراه داشته باشید.",
    )

    fun examsFor(c: Course, today: LocalDate): List<ExamEvent> {
        val out = mutableListOf<ExamEvent>()
        val topics = topicsByCategory[c.category] ?: listOf("مرور کلی")
        val note = notesByCategory[c.category] ?: "مداد و پاک‌کن همراه داشته باشید."
        val startOfDay = LocalTime.of(c.slot.startMin / 60, c.slot.startMin % 60)
        fun at(d: LocalDate): LocalDateTime = LocalDateTime.of(d, startOfDay)

        if (c.doneCount >= 4) {
            out += ExamEvent(
                id = "ex-${c.id}-1", courseId = c.id, courseTitle = c.title, title = "آزمون میان‌ترم ${c.title}",
                startsAt = at(today.minusDays(14)), durationMin = 60, room = c.room,
                topics = topics.take(3), notes = note, status = ExamStatus.DONE,
                reminders = DEFAULT_EXAM_REMINDERS, rescheduledFrom = null,
            )
        }
        if (!c.paused) {
            val ahead = 3L + demoInt(c.id + "ahead", 8)
            val resched = demoChance(c.id + "rs", 35)
            val date = today.plusDays(ahead)
            out += ExamEvent(
                id = "ex-${c.id}-2", courseId = c.id, courseTitle = c.title,
                title = if (c.doneCount >= 4) "آزمون پایان‌ترم ${c.title}" else "آزمون اول ${c.title}",
                startsAt = at(date), durationMin = demoPick(c.id + "dur", listOf(60, 75, 90)), room = c.room,
                topics = topics.drop(demoInt(c.id + "tp", 2)).take(4), notes = note,
                status = if (resched) ExamStatus.RESCHEDULED else ExamStatus.SCHEDULED,
                reminders = DEFAULT_EXAM_REMINDERS,
                rescheduledFrom = if (resched) at(date.minusDays(2)) else null,
            )
            if (demoChance(c.id + "cx", 30)) {
                out += ExamEvent(
                    id = "ex-${c.id}-3", courseId = c.id, courseTitle = c.title, title = "آزمون کوتاه ${c.title}",
                    startsAt = at(today.plusDays(12)), durationMin = 30, room = c.room,
                    topics = topics.take(1), notes = "این آزمون لغو شده است.", status = ExamStatus.CANCELLED,
                    reminders = DEFAULT_EXAM_REMINDERS, rescheduledFrom = null,
                )
            }
        }
        return out
    }

    fun doneExams(c: Course, today: LocalDate): List<ExamEvent> = examsFor(c, today).filter { it.status == ExamStatus.DONE }

}

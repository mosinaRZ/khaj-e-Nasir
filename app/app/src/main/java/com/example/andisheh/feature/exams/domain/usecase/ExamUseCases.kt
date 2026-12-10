package com.example.andisheh.feature.exams.domain.usecase

import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.exams.domain.model.ExamStatus
import com.example.andisheh.feature.exams.domain.model.ReminderRule
import java.time.LocalDateTime

internal val DEFAULT_EXAM_REMINDERS = listOf(
    ReminderRule(72, inApp = true, sms = false),
    ReminderRule(24, inApp = true, sms = true),
    ReminderRule(2, inApp = true, sms = true),
)

internal data class PlannedReminder(val rule: ReminderRule, val at: LocalDateTime, val passed: Boolean)

/** زمان‌بندی همه‌ی یادآوری‌های یک آزمون نسبت به «اکنون» (یادآوری گذشته ارسال نمی‌شود) */
internal fun ExamEvent.plannedReminders(now: LocalDateTime): List<PlannedReminder> =
    reminders.sortedByDescending { it.hoursBefore }.map {
        val at = startsAt.minusHours(it.hoursBefore.toLong())
        PlannedReminder(it, at, passed = !at.isAfter(now))
    }

/** نزدیک‌ترین یادآوریِ هنوز نرسیده */
internal fun ExamEvent.nextReminder(now: LocalDateTime): PlannedReminder? =
    if (status == ExamStatus.CANCELLED || status == ExamStatus.DONE) null
    else plannedReminders(now).filter { !it.passed }.minByOrNull { it.at }

/** آزمون‌های پیش‌رو (لغونشده و آینده) به ترتیب نزدیکی */
internal fun upcomingExams(all: List<ExamEvent>, now: LocalDateTime): List<ExamEvent> =
    all.filter { it.status != ExamStatus.CANCELLED && it.status != ExamStatus.DONE && it.endsAt.isAfter(now) }
        .sortedBy { it.startsAt }

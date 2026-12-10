package com.example.andisheh.app

import com.example.andisheh.core.access.AccessPolicy
import com.example.andisheh.core.access.AccessSession
import com.example.andisheh.core.access.AttentionSource
import com.example.andisheh.core.access.CalendarSource
import com.example.andisheh.core.access.StaffAccount
import com.example.andisheh.core.access.StaffAudit
import com.example.andisheh.core.access.StaffCtx
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.attendance.model.AttendanceStore
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.exams.model.ExamStore
import com.example.andisheh.feature.finance.model.FinanceStore
import com.example.andisheh.feature.grading.model.GradingStore
import com.example.andisheh.feature.inbox.model.InboxStore
import com.example.andisheh.feature.live.model.LiveStore
import com.example.andisheh.feature.scoring.model.ScoringStore
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.feature.sessions.model.SessionStore
import com.example.andisheh.feature.settings.model.SettingsStore

/**
 * محیط مشترک صفحه‌های کارکنان: استورها + نشست + سیاست دسترسی.
 * هر صفحه با امضای `XxxScreen(env: StaffEnv, route: StaffRoute)` نوشته می‌شود.
 */
internal class StaffEnv(
    val school: SchoolStore,
    val settings: SettingsStore,
    val comms: CommsStore,
    val sec: SecurityStore,
    val access: AccessSession,
    val audit: StaffAudit,
    val sessions: SessionStore,
    val attendance: AttendanceStore,
    val grading: GradingStore,
    val exams: ExamStore,
    val scoring: ScoringStore,
    val live: LiveStore,
    val finance: FinanceStore,
    val inbox: InboxStore,
) {
    val me: StaffAccount get() = access.account ?: error("StaffEnv بدون کاربر واردشده ساخته شده است")
    val policy: AccessPolicy get() = access.policy
    val ctx: StaffCtx get() = StaffCtx(me, policy)

    val calendarSources: List<CalendarSource> get() = listOf(sessions, grading, exams, finance)
    val attentionSources: List<AttentionSource> get() = listOf(sessions, attendance, grading, exams, finance)

    /** دوره‌هایی که کاربر با یکی از مجوزها می‌بیند (بدون آرگومان: courses.view) */
    fun courses(vararg keys: String): List<Course> = ctx.courses(school, *keys)

    /** دوره‌هایی که کاربر در آن‌ها مجوز [key] را دارد (O یا C؛ نه «خود فرد») */
    fun coursesWith(key: String): List<Course> = school.courses.filter { policy.can(key, it.id) }
}

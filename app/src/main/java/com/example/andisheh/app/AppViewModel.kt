package com.example.andisheh.app

import androidx.lifecycle.ViewModel
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.core.access.AccessSession
import com.example.andisheh.core.access.StaffAudit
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
 * نگه‌دارنده‌ی استورهای درون‌حافظه‌ای (نسخه‌ی نمونه) تا با چرخش صفحه / تغییر پیکربندی از بین نروند.
 * همه‌ی پنل‌ها (رییس، کارکنان، دانشجو/والد) روی یک SchoolStore مشترک کار می‌کنند.
 *
 *   SchoolStore ◄── SecurityStore
 *        ▲  ▲
 *        │  └──── SettingsStore
 *        └─────── CommsStore (school, settings, security)
 *        └─────── استورهای پوسته‌ی کارکنان (SessionStore، AttendanceStore، …)
 *   AppContainer = ریپازیتوری‌های اپ دانشجو/والد (همان استورها را می‌خوانند)
 */
internal class AppViewModel : ViewModel() {
    val school = SchoolStore()
    val security = SecurityStore(school)
    val settings = SettingsStore(school)
    val comms = CommsStore(school, settings, security)

    // ── پوسته‌ی کارکنان و صفحه‌های مالی/حقوق رییس (دسترسی بر پایه‌ی مجوز + دامنه) ──
    // نام کنشگر در Audit log با ورود/خروج کارمند هماهنگ می‌شود؛ رییس همان «رییس» می‌ماند.
    val access = AccessSession { acc -> security.actorName = acc?.takeIf { !it.isOwner }?.name ?: "رییس" }
    private val audit = StaffAudit(security)
    val sessions = SessionStore(school, settings, audit)
    val attendance = AttendanceStore(school, sessions, audit)
    val grading = GradingStore(school, audit)
    val exams = ExamStore(school, settings, audit)
    val scoring = ScoringStore(school, settings, audit)
    val live = LiveStore(school, sessions, audit)
    val finance = FinanceStore(school, audit)
    val inbox = InboxStore(school)

    /** DI دستی صفحه‌های دانشجو/والد (feature/‹x›/data/repository) */
    val container = AppContainer(school, security, settings, comms)

    /** فقط وقتی کاربری وارد پنل کارکنان/رییس شده معتبر است (access.signedIn) */
    fun staffEnv() = StaffEnv(
        school, settings, comms, security, access, audit,
        sessions, attendance, grading, exams, scoring, live, finance, inbox,
    )
}

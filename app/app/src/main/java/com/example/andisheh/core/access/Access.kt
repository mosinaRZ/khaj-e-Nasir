package com.example.andisheh.core.access

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/* ═════════════════════════ Access (RBAC با دامنه) ═════════════════════════
 * مطابق spec — پیوست الف:
 *  • کلید مجوز به شکل «حوزه.عمل»؛ دامنه‌ها: O = کل آموزشگاه، C = یک دوره، S = خود فرد.
 *  • بررسی نهایی همیشه سمت سرور است؛ این لایه فقط برای «نمایش/پنهان‌سازی» و تجربه‌ی کاربری است.
 *  • «هیچ‌کس مجوزی را نمی‌تواند بدهد که ندارد» ← AccessPolicy.covers.
 *
 * مرز لایه‌ها: این فایل هیچ وابستگی به UI/Room/شبکه ندارد؛ با اتصال بک‌اند، فهرست Grant از /v1/me/access
 * می‌آید و فقط ساخت AccessPolicy عوض می‌شود.
 */

internal enum class Scope(val letter: String, val label: String) {
    ORG("O", "کل آموزشگاه"),
    COURSE("C", "دوره"),
    SELF("S", "خود فرد"),
}

internal data class Grant(val key: String, val scope: Scope = Scope.ORG, val scopeId: String? = null)

/** کلیدهای مجوز؛ دقیقاً هم‌نام با internal/domain/perms_*.go در بک‌اند */
internal object Perm {
    // کاربران و حساب
    const val USERS_VIEW = "users.view"
    const val USERS_VIEW_SENSITIVE = "users.view_sensitive"
    const val USERS_CREATE = "users.create"
    const val USERS_UPDATE = "users.update"
    const val USERS_DEACTIVATE = "users.deactivate"
    const val USERS_RELATIONS = "users.relations.manage"
    const val USERS_IMPERSONATE = "users.impersonate"
    const val DEVICES_VIEW = "devices.view"
    const val DEVICES_REVOKE = "devices.revoke"

    // نقش و دسترسی
    const val ROLES_VIEW = "roles.view"
    const val ROLES_MANAGE = "roles.manage"
    const val GRANTS_ASSIGN = "grants.assign"
    const val AUDIT_VIEW = "audit.view"

    // تنظیمات پایه
    const val ROOMS_MANAGE = "rooms.manage"
    const val TERMS_MANAGE = "terms.manage"
    const val HOLIDAYS_MANAGE = "holidays.manage"
    const val SETTINGS_MANAGE = "settings.manage"

    // دوره و جلسه
    const val COURSES_VIEW = "courses.view"
    const val COURSES_CREATE = "courses.create"
    const val COURSES_UPDATE = "courses.update"
    const val COURSES_ARCHIVE = "courses.archive"
    const val COURSES_MEMBERS = "courses.members.manage"
    const val COURSES_TEACHERS = "courses.teachers.assign"
    const val COURSES_MONITOR = "courses.monitor.assign"
    const val COURSES_SCHEDULE = "courses.schedule.manage"
    const val COURSES_TOPICS = "courses.topics.manage"
    const val COURSES_CONFLICT_OVERRIDE = "courses.conflict.override"
    const val SESSIONS_UPDATE = "sessions.update"
    const val SESSIONS_SUSPEND = "sessions.suspend"
    const val SESSIONS_CANCEL = "sessions.cancel"
    const val SESSIONS_NOT_HELD = "sessions.mark_not_held"
    const val SESSIONS_MAKEUP = "sessions.makeup.create"

    // حضور و غیاب
    const val ATTENDANCE_RECORD = "attendance.record"
    const val ATTENDANCE_EDIT = "attendance.edit"
    const val ATTENDANCE_VIEW = "attendance.view"
    const val ABSENCE_NOTICES_VIEW = "absence_notices.view"

    // تکلیف، نمره، آزمون
    const val ASSIGNMENTS_MANAGE = "assignments.manage"
    const val ASSIGNMENTS_VIEW = "assignments.view"
    const val GRADES_RECORD = "grades.record"
    const val GRADES_EDIT = "grades.edit"
    const val GRADES_VIEW = "grades.view"
    const val EXAMS_MANAGE = "exams.manage"
    const val EXAMS_VIEW = "exams.view"

    // امتیاز
    const val SCORES_GIVE = "scores.give"
    const val SCORES_REVERSE = "scores.reverse"
    const val SCORES_VIEW = "scores.view"
    const val SCORING_RULES = "scoring.rules.manage"
    const val SCORING_EVENTS = "scoring.events.manage"
    const val LEADERBOARD_VIEW = "leaderboard.view"

    // آنلاین و ضبط
    const val LIVE_HOST = "live.host"
    const val LIVE_JOIN = "live.join"
    const val LIVE_MODERATE = "live.moderate"
    const val LIVE_BAN = "live.ban"
    const val RECORDINGS_VIEW = "recordings.view"
    const val RECORDINGS_DOWNLOAD = "recordings.download"
    const val RECORDINGS_PURGE = "recordings.purge"

    // ارتباطات
    const val CHAT_START_ANY = "chat.start_any"
    const val CHAT_START_STAFF = "chat.start_staff"
    const val CHAT_MODERATE = "chat.moderate"
    const val ANNOUNCEMENTS_MANAGE = "announcements.manage"
    const val SMS_SEND_SINGLE = "sms.send_single"
    const val SMS_SEND_BULK_SERVICE = "sms.send_bulk_service"
    const val SMS_SEND_BULK_PROMO = "sms.send_bulk_promo"
    const val SMS_BULK_APPROVE = "sms.bulk.approve"
    const val SMS_TEMPLATES = "sms.templates.manage"
    const val SMS_LOGS_VIEW = "sms.logs.view"
    const val ADS_MANAGE = "ads.manage"

    // مالی و حقوق
    const val FINANCE_DASHBOARD = "finance.dashboard.view"
    const val FINANCE_FEES = "finance.fees.manage"
    const val FINANCE_PAYMENTS_RECORD = "finance.payments.record"
    const val FINANCE_PAYMENTS_VIEW = "finance.payments.view"
    const val FINANCE_EXPENSES = "finance.expenses.manage"
    const val FINANCE_REVERSAL = "finance.reversal.create"
    const val PAYROLL_CONTRACTS = "payroll.contracts.manage"
    const val PAYROLL_COMPUTE = "payroll.run.compute"
    const val PAYROLL_REVIEW = "payroll.run.review"
    const val PAYROLL_DECIDE = "payroll.run.decide"
    const val PAYROLL_ADJUSTMENTS = "payroll.adjustments.manage"
    const val PAYROLL_PAYSLIPS_VIEW = "payroll.payslips.view"

    // گزارش و امنیت
    const val REPORTS_VIEW = "reports.view"
    const val REPORTS_EXPORT = "reports.export"
    const val SECURITY_DASHBOARD = "security.dashboard.view"
    const val SECURITY_SESSIONS_REVOKE = "security.sessions.revoke"
    const val SECURITY_LOCKOUTS = "security.lockouts.manage"
}

/* ═════════════════════════ Catalog (برای نمایش در «مجوزهای من») ═════════════════════════ */

internal data class PermDef(
    val key: String,
    val label: String,
    val scopes: Set<Scope>,
    val sensitive: Boolean,
)

internal data class PermGroupDef(val id: String, val title: String, val items: List<PermDef>)

internal object PermCatalog {
    private fun d(key: String, label: String, scopes: String, sensitive: Boolean = false): PermDef =
        PermDef(
            key, label,
            scopes.map { ch ->
                when (ch) {
                    'O' -> Scope.ORG
                    'C' -> Scope.COURSE
                    else -> Scope.SELF
                }
            }.toSet(),
            sensitive,
        )

    val groups: List<PermGroupDef> = listOf(
        PermGroupDef("users", "کاربران و حساب", listOf(
            d(Perm.USERS_VIEW, "دیدن فهرست و پروفایل کاربران", "OC"),
            d(Perm.USERS_VIEW_SENSITIVE, "دیدن شماره‌ی ملی و تاریخ تولد", "O", true),
            d(Perm.USERS_CREATE, "ثبت کاربر جدید", "O"),
            d(Perm.USERS_UPDATE, "ویرایش اطلاعات کاربر", "O"),
            d(Perm.USERS_DEACTIVATE, "غیرفعال/فعال‌سازی حساب", "O"),
            d(Perm.USERS_RELATIONS, "رابطه‌ی والد و فرزند", "O"),
            d(Perm.USERS_IMPERSONATE, "ورود به‌جای کاربر", "O", true),
            d(Perm.DEVICES_VIEW, "دیدن دستگاه‌های حساب دیگران", "O"),
            d(Perm.DEVICES_REVOKE, "خروج اجباری دستگاه", "O"),
        )),
        PermGroupDef("roles", "نقش و دسترسی", listOf(
            d(Perm.ROLES_VIEW, "دیدن نقش‌ها و مجوزها", "O"),
            d(Perm.ROLES_MANAGE, "ساخت و ویرایش نقش", "O", true),
            d(Perm.GRANTS_ASSIGN, "تخصیص نقش یا مجوز", "OC", true),
            d(Perm.AUDIT_VIEW, "دیدن Audit log", "O", true),
        )),
        PermGroupDef("settings", "تنظیمات پایه", listOf(
            d(Perm.ROOMS_MANAGE, "اتاق‌ها و ظرفیت", "O"),
            d(Perm.TERMS_MANAGE, "ترم‌ها", "O"),
            d(Perm.HOLIDAYS_MANAGE, "تعطیلات رسمی", "O"),
            d(Perm.SETTINGS_MANAGE, "سیاست‌ها و قالب‌های اعلان", "O"),
        )),
        PermGroupDef("courses", "دوره و جلسه", listOf(
            d(Perm.COURSES_VIEW, "دیدن دوره", "OCS"),
            d(Perm.COURSES_CREATE, "ایجاد دوره", "O"),
            d(Perm.COURSES_UPDATE, "ویرایش مشخصات دوره", "OC"),
            d(Perm.COURSES_ARCHIVE, "بایگانی دوره", "O"),
            d(Perm.COURSES_MEMBERS, "افزودن/حذف دانشجو", "OC"),
            d(Perm.COURSES_TEACHERS, "تعیین استاد", "O"),
            d(Perm.COURSES_MONITOR, "تعیین مبصر", "OC"),
            d(Perm.COURSES_SCHEDULE, "الگوی برنامه و تولید جلسه", "OC"),
            d(Perm.COURSES_TOPICS, "سرفصل هر جلسه", "OC"),
            d(Perm.COURSES_CONFLICT_OVERRIDE, "عبور از مانع تداخل", "O", true),
            d(Perm.SESSIONS_UPDATE, "ویرایش زمان/اتاق/نوع جلسه", "OC"),
            d(Perm.SESSIONS_SUSPEND, "تعلیق جلسه", "OC"),
            d(Perm.SESSIONS_CANCEL, "لغو جلسه", "OC"),
            d(Perm.SESSIONS_NOT_HELD, "ثبت «تشکیل‌نشده»", "OC"),
            d(Perm.SESSIONS_MAKEUP, "ساخت جلسه‌ی جبرانی", "OC"),
        )),
        PermGroupDef("attendance", "حضور و غیاب", listOf(
            d(Perm.ATTENDANCE_RECORD, "ثبت حضور و غیاب", "OC"),
            d(Perm.ATTENDANCE_EDIT, "ویرایش پس از ثبت", "OC"),
            d(Perm.ATTENDANCE_VIEW, "دیدن حضور و غیاب", "OCS"),
            d(Perm.ABSENCE_NOTICES_VIEW, "دیدن اطلاع غیبت", "OC"),
        )),
        PermGroupDef("grading", "تکلیف، نمره و آزمون", listOf(
            d(Perm.ASSIGNMENTS_MANAGE, "تعریف و ویرایش تکلیف", "OC"),
            d(Perm.ASSIGNMENTS_VIEW, "دیدن تکالیف", "OCS"),
            d(Perm.GRADES_RECORD, "ثبت نمره", "OC"),
            d(Perm.GRADES_EDIT, "ویرایش نمره‌ی ثبت‌شده", "OC"),
            d(Perm.GRADES_VIEW, "دیدن نمره‌ها", "OCS"),
            d(Perm.EXAMS_MANAGE, "مدیریت آزمون حضوری و یادآوری", "OC"),
            d(Perm.EXAMS_VIEW, "دیدن آزمون‌ها", "OCS"),
        )),
        PermGroupDef("scoring", "امتیاز و لیدربورد", listOf(
            d(Perm.SCORES_GIVE, "ثبت امتیاز مثبت/منفی", "OC"),
            d(Perm.SCORES_REVERSE, "خنثی‌سازی امتیاز", "OC"),
            d(Perm.SCORES_VIEW, "دیدن امتیاز", "OCS"),
            d(Perm.SCORING_RULES, "قوانین امتیاز خودکار", "O"),
            d(Perm.SCORING_EVENTS, "رویداد با ضریب", "O"),
            d(Perm.LEADERBOARD_VIEW, "دیدن لیدربورد", "O"),
        )),
        PermGroupDef("live", "کلاس آنلاین و ضبط", listOf(
            d(Perm.LIVE_HOST, "برگزاری کلاس", "OC"),
            d(Perm.LIVE_JOIN, "ورود به کلاس", "CS"),
            d(Perm.LIVE_MODERATE, "مدیریت حین جلسه", "C"),
            d(Perm.LIVE_BAN, "بن از جلسات آنلاین", "OC"),
            d(Perm.RECORDINGS_VIEW, "دیدن ضبط‌ها", "C"),
            d(Perm.RECORDINGS_DOWNLOAD, "دانلود ضبط", "C"),
            d(Perm.RECORDINGS_PURGE, "پاک‌سازی دستی ضبط", "O", true),
        )),
        PermGroupDef("comms", "ارتباطات", listOf(
            d(Perm.CHAT_START_ANY, "شروع گفت‌وگو با هر کاربر", "OC"),
            d(Perm.CHAT_START_STAFF, "گفت‌وگو با استاد/مدیر", "S"),
            d(Perm.CHAT_MODERATE, "نظارت بر گفت‌وگوها", "O", true),
            d(Perm.ANNOUNCEMENTS_MANAGE, "اطلاعیه‌ی همگانی", "OC"),
            d(Perm.SMS_SEND_SINGLE, "پیامک تکی", "OC"),
            d(Perm.SMS_SEND_BULK_SERVICE, "پیامک انبوه خدماتی", "OC"),
            d(Perm.SMS_SEND_BULK_PROMO, "پیامک انبوه تبلیغاتی", "O"),
            d(Perm.SMS_BULK_APPROVE, "تأیید ارسال انبوه", "O"),
            d(Perm.SMS_TEMPLATES, "قالب‌های پیامک", "O"),
            d(Perm.SMS_LOGS_VIEW, "گزارش و وضعیت تحویل پیامک", "O"),
            d(Perm.ADS_MANAGE, "پوسترهای تبلیغ دوره", "O"),
        )),
        PermGroupDef("finance", "مالی و حقوق", listOf(
            d(Perm.FINANCE_DASHBOARD, "داشبورد مالی", "O", true),
            d(Perm.FINANCE_FEES, "شهریه، اقساط و تخفیف", "O", true),
            d(Perm.FINANCE_PAYMENTS_RECORD, "ثبت پرداخت دریافتی", "O", true),
            d(Perm.FINANCE_PAYMENTS_VIEW, "دیدن پرداخت‌ها و مانده", "OS", true),
            d(Perm.FINANCE_EXPENSES, "ثبت هزینه", "O", true),
            d(Perm.FINANCE_REVERSAL, "تراکنش اصلاحی", "O", true),
            d(Perm.PAYROLL_CONTRACTS, "قرارداد و قواعد پرداخت", "O", true),
            d(Perm.PAYROLL_COMPUTE, "تولید پیش‌نویس حقوق", "O", true),
            d(Perm.PAYROLL_REVIEW, "بازبینی حقوق", "O", true),
            d(Perm.PAYROLL_DECIDE, "تصمیم نهایی حقوق", "O", true),
            d(Perm.PAYROLL_ADJUSTMENTS, "پاداش و کسورات", "O", true),
            d(Perm.PAYROLL_PAYSLIPS_VIEW, "دیدن رسید حقوق", "OS", true),
        )),
        PermGroupDef("insight", "گزارش و امنیت", listOf(
            d(Perm.REPORTS_VIEW, "آمار و گزارش", "OCS"),
            d(Perm.REPORTS_EXPORT, "خروجی PDF/Excel", "OCS"),
            d(Perm.SECURITY_DASHBOARD, "داشبورد امنیتی", "O", true),
            d(Perm.SECURITY_SESSIONS_REVOKE, "خروج اجباری نشست‌ها", "O", true),
            d(Perm.SECURITY_LOCKOUTS, "رفع قفل حساب", "O", true),
        )),
    )

    val all: List<PermDef> = groups.flatMap { it.items }
    fun find(key: String): PermDef? = all.firstOrNull { it.key == key }
    fun label(key: String): String = find(key)?.label ?: key
}

/* ═════════════════════════ Policy ═════════════════════════ */

internal class AccessPolicy(val grants: List<Grant>) {
    private val byKey: Map<String, List<Grant>> = grants.groupBy { it.key }

    /** مجوز را در هر دامنه‌ای دارد؟ (فقط برای «نمایش منو» مناسب است، نه برای تصمیم روی یک دوره) */
    fun has(key: String): Boolean = byKey.containsKey(key)

    fun hasAny(vararg keys: String): Boolean = keys.any { has(it) }

    fun hasOrg(key: String): Boolean = byKey[key]?.any { it.scope == Scope.ORG } == true

    /** در دامنه‌ی آموزشگاه یا دوره (نه «خود فرد»)؛ برای صفحه‌های کارکنان */
    fun hasWide(key: String): Boolean = byKey[key]?.any { it.scope != Scope.SELF } == true

    fun hasAnyWide(vararg keys: String): Boolean = keys.any { hasWide(it) }

    /** برای دوره‌ی مشخص: دامنه‌ی O یا C با همان شناسه */
    fun can(key: String, courseId: String?): Boolean {
        val list = byKey[key] ?: return false
        return list.any { g ->
            g.scope == Scope.ORG || (g.scope == Scope.COURSE && courseId != null && g.scopeId == courseId)
        }
    }

    fun canSelf(key: String): Boolean = byKey[key]?.any { it.scope == Scope.SELF } == true

    /** شناسه‌ی دوره‌هایی که مجوز فقط در همان‌ها (دامنه‌ی C) داده شده */
    fun courseIds(key: String): Set<String> =
        byKey[key].orEmpty().filter { it.scope == Scope.COURSE }.mapNotNull { it.scopeId }.toSet()

    fun widest(key: String): Scope? {
        val list = byKey[key] ?: return null
        return when {
            list.any { it.scope == Scope.ORG } -> Scope.ORG
            list.any { it.scope == Scope.COURSE } -> Scope.COURSE
            else -> Scope.SELF
        }
    }

    /** «هیچ‌کس مجوزی را نمی‌دهد که ندارد، و دامنه‌ی واگذارشده بزرگ‌تر از دامنه‌ی خودش نیست» */
    fun covers(g: Grant): Boolean {
        val list = byKey[g.key] ?: return false
        return list.any { mine ->
            mine.scope == Scope.ORG ||
                (mine.scope == g.scope && (mine.scope != Scope.COURSE || mine.scopeId == g.scopeId))
        }
    }

    companion object {
        val NONE = AccessPolicy(emptyList())
    }
}

/* ═════════════════════════ Role presets (پیوست الف-۱۲) ═════════════════════════ */

internal object RolePresets {
    const val OWNER = "owner"
    const val MANAGER = "manager"
    const val TEACHER = "teacher"
    const val MONITOR = "monitor"
    const val ACCOUNTANT = "accountant"
    const val SECRETARY = "secretary"
    const val SUPPORT = "assistant"
    const val STUDENT = "student"

    fun label(roleId: String): String = when (roleId) {
        OWNER -> "رییس"
        MANAGER -> "مدیر"
        TEACHER -> "استاد"
        MONITOR -> "مبصر"
        ACCOUNTANT -> "حسابدار"
        SECRETARY -> "منشی"
        SUPPORT -> "پشتیبان"
        STUDENT -> "دانشجو"
        else -> roleId
    }

    private fun org(vararg keys: String): List<Grant> = keys.map { Grant(it, Scope.ORG) }

    private fun inCourses(courseIds: List<String>, vararg keys: String): List<Grant> =
        courseIds.flatMap { cid -> keys.map { k -> Grant(k, Scope.COURSE, cid) } }

    private fun self(vararg keys: String): List<Grant> = keys.map { Grant(it, Scope.SELF) }

    /** همه‌ی مجوزها در دامنه‌ی O (رییس) */
    fun owner(): List<Grant> = PermCatalog.all.map { Grant(it.key, Scope.ORG) }

    fun grantsFor(roleId: String, courseIds: List<String> = emptyList()): List<Grant> = when (roleId) {
        OWNER -> owner()

        MANAGER -> org(
            Perm.USERS_VIEW, Perm.USERS_CREATE, Perm.USERS_UPDATE, Perm.USERS_DEACTIVATE, Perm.USERS_RELATIONS,
            Perm.DEVICES_VIEW,
            Perm.COURSES_VIEW, Perm.COURSES_CREATE, Perm.COURSES_UPDATE, Perm.COURSES_ARCHIVE,
            Perm.COURSES_MEMBERS, Perm.COURSES_TEACHERS, Perm.COURSES_MONITOR, Perm.COURSES_SCHEDULE, Perm.COURSES_TOPICS,
            Perm.SESSIONS_UPDATE, Perm.SESSIONS_SUSPEND, Perm.SESSIONS_CANCEL, Perm.SESSIONS_NOT_HELD, Perm.SESSIONS_MAKEUP,
            Perm.ATTENDANCE_RECORD, Perm.ATTENDANCE_EDIT, Perm.ATTENDANCE_VIEW, Perm.ABSENCE_NOTICES_VIEW,
            Perm.ASSIGNMENTS_MANAGE, Perm.ASSIGNMENTS_VIEW, Perm.GRADES_RECORD, Perm.GRADES_EDIT, Perm.GRADES_VIEW,
            Perm.EXAMS_MANAGE, Perm.EXAMS_VIEW,
            Perm.SCORES_GIVE, Perm.SCORES_REVERSE, Perm.SCORES_VIEW, Perm.SCORING_EVENTS, Perm.LEADERBOARD_VIEW,
            Perm.LIVE_HOST, Perm.LIVE_BAN, Perm.RECORDINGS_VIEW, Perm.RECORDINGS_DOWNLOAD,
            Perm.CHAT_START_ANY, Perm.ANNOUNCEMENTS_MANAGE,
            Perm.SMS_SEND_SINGLE, Perm.SMS_SEND_BULK_SERVICE, Perm.SMS_LOGS_VIEW, Perm.ADS_MANAGE,
            Perm.REPORTS_VIEW, Perm.REPORTS_EXPORT,
        ) + self(Perm.PAYROLL_PAYSLIPS_VIEW)

        TEACHER -> inCourses(
            courseIds,
            Perm.COURSES_VIEW, Perm.COURSES_TOPICS,
            Perm.ATTENDANCE_RECORD, Perm.ATTENDANCE_EDIT, Perm.ATTENDANCE_VIEW, Perm.ABSENCE_NOTICES_VIEW,
            Perm.ASSIGNMENTS_MANAGE, Perm.ASSIGNMENTS_VIEW, Perm.GRADES_RECORD, Perm.GRADES_EDIT, Perm.GRADES_VIEW,
            Perm.EXAMS_MANAGE, Perm.EXAMS_VIEW,
            Perm.SCORES_GIVE, Perm.SCORES_REVERSE, Perm.SCORES_VIEW,
            Perm.LIVE_HOST, Perm.LIVE_MODERATE, Perm.LIVE_BAN, Perm.RECORDINGS_VIEW, Perm.RECORDINGS_DOWNLOAD,
            Perm.CHAT_START_ANY, Perm.ANNOUNCEMENTS_MANAGE,
            Perm.SMS_SEND_SINGLE, Perm.SMS_SEND_BULK_SERVICE,
            Perm.REPORTS_VIEW, Perm.REPORTS_EXPORT,
        ) + org(Perm.LEADERBOARD_VIEW) + self(Perm.PAYROLL_PAYSLIPS_VIEW)

        // مبصر نقش سراسری نیست؛ مجوز موقت در دامنه‌ی همان دوره (و بالای مجوزهای پایه‌ی دانشجو)
        MONITOR -> inCourses(
            courseIds,
            Perm.ATTENDANCE_RECORD, Perm.ATTENDANCE_VIEW, Perm.ANNOUNCEMENTS_MANAGE,
        )

        ACCOUNTANT -> org(
            Perm.FINANCE_DASHBOARD, Perm.FINANCE_FEES, Perm.FINANCE_PAYMENTS_RECORD, Perm.FINANCE_PAYMENTS_VIEW,
            Perm.FINANCE_EXPENSES, Perm.FINANCE_REVERSAL,
            Perm.PAYROLL_COMPUTE, Perm.PAYROLL_REVIEW,
            Perm.REPORTS_VIEW,
            Perm.COURSES_VIEW,
        ) + self(Perm.PAYROLL_PAYSLIPS_VIEW)

        SECRETARY -> org(
            Perm.USERS_CREATE, Perm.USERS_VIEW, Perm.COURSES_VIEW, Perm.COURSES_MEMBERS,
            Perm.SMS_SEND_SINGLE, Perm.ADS_MANAGE,
        ) + self(Perm.PAYROLL_PAYSLIPS_VIEW)

        SUPPORT -> org(
            Perm.USERS_VIEW, Perm.DEVICES_VIEW, Perm.DEVICES_REVOKE, Perm.CHAT_MODERATE,
        )

        // پایه‌ی دانشجو (دامنه‌ی S)؛ ضبط‌ها در دامنه‌ی دوره‌های عضو
        STUDENT -> self(
            Perm.COURSES_VIEW, Perm.ATTENDANCE_VIEW, Perm.ASSIGNMENTS_VIEW, Perm.GRADES_VIEW, Perm.EXAMS_VIEW,
            Perm.SCORES_VIEW, Perm.FINANCE_PAYMENTS_VIEW, Perm.LIVE_JOIN, Perm.CHAT_START_STAFF, Perm.REPORTS_VIEW,
        ) + org(Perm.LEADERBOARD_VIEW) + inCourses(courseIds, Perm.RECORDINGS_VIEW, Perm.RECORDINGS_DOWNLOAD)

        else -> emptyList()
    }
}

/* ═════════════════════════ Account & session ═════════════════════════ */

internal data class StaffAccount(
    val id: String,
    /** شناسه‌ی AppUser در SchoolStore (برای رییس: "owner") */
    val userId: String,
    val name: String,
    val phone: String,
    val roleLabels: List<String>,
    val grants: List<Grant>,
    val isOwner: Boolean = false,
    /** شرح کوتاه برای انتخاب نقش آزمایشی (فقط نسخه‌ی نمونه) */
    val blurb: String = "",
) {
    val roleLine: String get() = roleLabels.joinToString(" · ")
}

/**
 * نگه‌دارنده‌ی نشست فعلی. با اتصال به بک‌اند، signIn نتیجه‌ی احراز هویت (JWT + /me/access) را می‌گیرد.
 * [onChange] برای هماهنگ‌کردن نام کنشگر در Audit log استفاده می‌شود.
 */
internal class AccessSession(private val onChange: (StaffAccount?) -> Unit = {}) {
    var account by mutableStateOf<StaffAccount?>(null)
        private set

    var policy: AccessPolicy by mutableStateOf(AccessPolicy.NONE)
        private set

    val signedIn: Boolean get() = account != null

    fun signIn(a: StaffAccount) {
        account = a
        policy = AccessPolicy(a.grants)
        onChange(a)
    }

    fun signOut() {
        account = null
        policy = AccessPolicy.NONE
        onChange(null)
    }
}

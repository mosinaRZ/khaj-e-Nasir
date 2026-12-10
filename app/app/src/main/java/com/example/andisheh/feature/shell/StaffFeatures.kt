package com.example.andisheh.feature.shell

import com.example.andisheh.core.access.AccessPolicy
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.Routes

/* ═════════════════════════ ثبت ویژگی‌های کارکنان ═════════════════════════
 * هر ویژگی: شناسه‌ی مسیر، گروه، «کد» تک‌حرفی/دوحرفی به‌جای آیکن (سوئیسی)، و قانون نمایش بر پایه‌ی مجوز.
 * قانون نمایش فقط «منو» را کنترل می‌کند؛ هر اقدام داخل صفحه دوباره با can(key, courseId) سنجیده می‌شود
 * (و سرور در نسخه‌ی واقعی مرجع نهایی است).
 */

internal data class StaffFeature(
    val id: String,
    val title: String,
    val code: String,
    val group: String,
    val blurb: String,
    /** نام فارسی مجوزی که نبودنش پیام «دسترسی ندارید» را می‌سازد */
    val needed: String,
    val allowed: (AccessPolicy) -> Boolean,
)

internal object StaffFeatures {
    const val G_EDU = "آموزش"
    const val G_ASSESS = "سنجش"
    const val G_LIVE = "آنلاین و ارتباط"
    const val G_FIN = "مالی"
    const val G_PEOPLE = "افراد و پشتیبانی"
    val groups = listOf(G_EDU, G_ASSESS, G_LIVE, G_FIN, G_PEOPLE)

    private fun f(id: String, title: String, code: String, group: String, blurb: String, needed: String, rule: (AccessPolicy) -> Boolean) =
        StaffFeature(id, title, code, group, blurb, needed, rule)

    val all: List<StaffFeature> = listOf(
        f(Routes.CLASSES, "دوره‌ها", "DR", G_EDU, "فهرست و جزئیات دوره‌های من", PermCatalog.label(Perm.COURSES_VIEW)) { it.hasAnyWide(Perm.COURSES_VIEW) },
        f(Routes.ATTENDANCE, "حضور و غیاب", "HG", G_EDU, "ثبت سریع، آفلاین و ویرایش با دلیل", PermCatalog.label(Perm.ATTENDANCE_RECORD)) {
            it.hasAnyWide(Perm.ATTENDANCE_RECORD, Perm.ATTENDANCE_VIEW, Perm.ATTENDANCE_EDIT)
        },
        f(Routes.SESSIONS, "جلسه‌ها", "JL", G_EDU, "موضوع، تعلیق، لغو و جبرانی", PermCatalog.label(Perm.SESSIONS_UPDATE)) {
            it.hasAnyWide(Perm.SESSIONS_UPDATE, Perm.SESSIONS_SUSPEND, Perm.SESSIONS_CANCEL, Perm.SESSIONS_NOT_HELD, Perm.SESSIONS_MAKEUP, Perm.COURSES_TOPICS)
        },
        f(Routes.GRADING, "تکلیف و نمره", "TN", G_ASSESS, "تکلیف‌ها، نمره‌گذاری و تاریخچه", PermCatalog.label(Perm.ASSIGNMENTS_VIEW)) {
            it.hasAnyWide(Perm.ASSIGNMENTS_MANAGE, Perm.ASSIGNMENTS_VIEW, Perm.GRADES_RECORD, Perm.GRADES_VIEW)
        },
        f(Routes.EXAMS, "آزمون‌ها", "AZ", G_ASSESS, "زمان‌بندی و ثبت نتایج", PermCatalog.label(Perm.EXAMS_VIEW)) { it.hasAnyWide(Perm.EXAMS_MANAGE, Perm.EXAMS_VIEW) },
        f(Routes.SCORING, "امتیاز و رتبه‌بندی", "AM", G_ASSESS, "امتیاز دستی، خنثی‌سازی و جدول رتبه", PermCatalog.label(Perm.SCORES_VIEW)) {
            it.hasAnyWide(Perm.SCORES_GIVE, Perm.SCORES_VIEW, Perm.SCORES_REVERSE) || it.has(Perm.LEADERBOARD_VIEW)
        },
        f(Routes.REPORTS, "گزارش‌ها", "GZ", G_ASSESS, "شاخص‌های دوره و آموزشگاه", PermCatalog.label(Perm.REPORTS_VIEW)) { it.hasAnyWide(Perm.REPORTS_VIEW) },
        f(Routes.LIVE, "کلاس آنلاین", "ON", G_LIVE, "لابی، برگزاری، مدیریت و ضبط‌ها", PermCatalog.label(Perm.LIVE_HOST)) {
            it.hasAnyWide(Perm.LIVE_HOST, Perm.LIVE_MODERATE, Perm.RECORDINGS_VIEW)
        },
        f(Routes.CHAT, "گفتگو", "GF", G_LIVE, "پیام مستقیم با کارکنان و دانشجویان", PermCatalog.label(Perm.CHAT_START_STAFF)) { it.hasAny(Perm.CHAT_START_ANY, Perm.CHAT_START_STAFF) },
        f(Routes.ANNOUNCE, "اطلاعیه‌ها", "AT", G_LIVE, "اطلاعیه برای دوره‌ها", PermCatalog.label(Perm.ANNOUNCEMENTS_MANAGE)) { it.hasAnyWide(Perm.ANNOUNCEMENTS_MANAGE) },
        f(Routes.SMS, "پیامک", "PK", G_LIVE, "تکی، انبوه و گزارش ارسال", PermCatalog.label(Perm.SMS_SEND_SINGLE)) {
            it.hasAnyWide(Perm.SMS_SEND_SINGLE, Perm.SMS_SEND_BULK_SERVICE, Perm.SMS_SEND_BULK_PROMO, Perm.SMS_LOGS_VIEW)
        },
        f(Routes.ADS, "تبلیغ و پوستر", "PO", G_LIVE, "پوسترهای تبلیغاتی", PermCatalog.label(Perm.ADS_MANAGE)) { it.hasWide(Perm.ADS_MANAGE) },
        f(Routes.CHAT_MONITOR, "نظارت بر گفتگوها", "NZ", G_LIVE, "بازبینی و پنهان‌سازی پیام", PermCatalog.label(Perm.CHAT_MODERATE)) { it.hasWide(Perm.CHAT_MODERATE) },
        f(Routes.FINANCE, "مالی", "ML", G_FIN, "اقساط، پرداخت، هزینه و داشبورد", PermCatalog.label(Perm.FINANCE_DASHBOARD)) {
            it.hasAnyWide(Perm.FINANCE_DASHBOARD, Perm.FINANCE_PAYMENTS_VIEW, Perm.FINANCE_PAYMENTS_RECORD, Perm.FINANCE_EXPENSES, Perm.FINANCE_FEES)
        },
        f(Routes.PAYROLL, "حقوق و دستمزد", "HQ", G_FIN, "قرارداد، محاسبه و تأیید", PermCatalog.label(Perm.PAYROLL_COMPUTE)) {
            it.hasAnyWide(Perm.PAYROLL_CONTRACTS, Perm.PAYROLL_COMPUTE, Perm.PAYROLL_REVIEW, Perm.PAYROLL_DECIDE, Perm.PAYROLL_ADJUSTMENTS)
        },
        f(Routes.PAYSLIPS, "رسید حقوق من", "RH", G_FIN, "فیش‌های تأییدشده‌ی خودم", PermCatalog.label(Perm.PAYROLL_PAYSLIPS_VIEW)) { it.has(Perm.PAYROLL_PAYSLIPS_VIEW) },
        f(Routes.USERS, "کاربران", "KR", G_PEOPLE, "فهرست، جزئیات و ثبت‌نام", PermCatalog.label(Perm.USERS_VIEW)) { it.hasWide(Perm.USERS_VIEW) },
        f(Routes.SUPPORT, "میز پشتیبانی", "PS", G_PEOPLE, "جست‌وجوی کاربر، دستگاه‌ها و ابطال نشست", PermCatalog.label(Perm.DEVICES_VIEW)) {
            it.hasWide(Perm.DEVICES_VIEW) || it.hasWide(Perm.SECURITY_LOCKOUTS)
        },
    )

    fun find(id: String): StaffFeature? = all.firstOrNull { it.id == id }
    fun visible(p: AccessPolicy): List<StaffFeature> = all.filter { it.allowed(p) }
}

package com.example.andisheh.feature.account.domain.model

/**
 * «زمینه‌ی دانشجو»: داده‌ی همه‌ی صفحه‌ها بر پایه‌ی [studentId] خوانده می‌شود.
 * دانشجو: خودش. والد: فرزندِ انتخاب‌شده (در هر بار باز شدن اپ پرسیده می‌شود — spec §۵.۱).
 * فقط context کلاینت است، نه حساب جدا.
 */
internal data class StudentContext(
    val studentId: String,
    val studentName: String,
    val actorId: String,           // حساب واردشده (دانشجو یا والد)
    val actorName: String,
    val viaParent: Boolean,
    val readOnly: Boolean = false, // ورود به‌جای کاربر (impersonation): هیچ نوشتنی مجاز نیست
)

/** گزینه‌ی قابل‌انتخاب در «انتخاب فرزند» */
internal data class ContextOption(
    val studentId: String,
    val name: String,
    val isSelf: Boolean,
    val hasOwnPhone: Boolean,
    val courseCount: Int,
)

internal enum class SessionKind {
    OWNER,    // رییس → پنل مدیریت (HomeShell)
    FAMILY,   // دانشجو/والد → اپ کاربر
    STAFF,    // استاد/پشتیبان → پنل‌های آینده
}

internal data class AppSession(
    val userId: String,
    val name: String,
    val phone: String,
    val kind: SessionKind,
    val roles: List<String>,
    val impersonated: Boolean = false,
    val deviceId: String? = null,
)

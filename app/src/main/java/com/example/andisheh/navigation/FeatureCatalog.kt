package com.example.andisheh.navigation

import com.example.andisheh.core.model.log

/* ═════════════════════════ Feature catalog ═════════════════════════
 * نقشه‌ی کامل صفحات «منوی مدیریت» (بر اساس نمودارهای ارسالی).
 * Placement:
 *  - Dashboard : در «فهرست امکانات» داشبورد نمایش داده می‌شود
 *  - Bar       : روی نوار شناور پایین است (فهرست کاربران، ارسال پیامک، نظارت بر گفتگوها)
 *  - Settings  : در تب تنظیمات قرار می‌گیرد (اتاق‌ها، ترم‌ها، تعطیلات رسمی)
 */

internal enum class Placement { Dashboard, Bar, Settings }

internal data class Feature(
    val id: String,
    val title: String,
    val groupId: String,
    val placement: Placement = Placement.Dashboard,
)

internal data class FeatureGroup(
    val id: String,
    val title: String,
    val subtitle: String,
    val pages: Int,
    val ownerOnly: Boolean,
    val features: List<Feature>,
) {
    val onDashboard: List<Feature> get() = features.filter { it.placement == Placement.Dashboard }
}

internal object FeatureCatalog {
    private fun f(id: String, title: String, g: String, p: Placement = Placement.Dashboard) = Feature(id, title, g, p)

    val groups: List<FeatureGroup> = listOf(
        FeatureGroup("users", "کاربران", "جزئیات، ساخت و پیوند خانوادگی", 4, false, listOf(
            f("u.list", "فهرست و فیلتر کاربران", "users", Placement.Bar),
            f("u.details", "جزئیات کاربر و دستگاه‌ها", "users"),
            f("u.edit", "ساخت و ویرایش کاربر", "users"),
            f("u.link", "رابطه‌ی والد و فرزند", "users"),
        )),
        FeatureGroup("edu", "آموزش", "دوره‌ها، جلسه‌ها، امتیاز", 9, false, listOf(
            f("e.list", "فهرست دوره‌ها", "edu"),
            f("e.detail", "جزئیات دوره", "edu"),
            f("e.edit", "ساخت و ویرایش دوره", "edu"),
            f("e.members", "اعضا و بررسی تداخل", "edu"),
            f("e.staff", "استاد و مبصر", "edu"),
            f("e.pattern", "الگوی برنامه و تولید جلسه", "edu"),
            f("e.session", "ویرایش جلسه و جبرانی", "edu"),
            f("e.rules", "قوانین امتیاز خودکار", "edu"),
            f("e.events", "رویدادهای امتیاز با ضریب", "edu"),
        )),
        FeatureGroup("comms", "ارتباطات", "پیامک، تبلیغ و اطلاعیه", 8, false, listOf(
            f("m.bulk", "ارسال پیامک انبوه با پیش‌نمایش", "comms", Placement.Bar),
            f("m.categories", "دسته‌ها و تأیید ارسال", "comms"),
            f("m.report", "گزارش ارسال پیامک", "comms"),
            f("m.templates", "قالب‌های پیامک", "comms"),
            f("m.posters", "فهرست پوسترهای تبلیغ", "comms"),
            f("m.posterEdit", "ساخت و ویرایش پوستر", "comms"),
            f("m.notice", "ساخت و مدیریت اطلاعیه", "comms"),
            f("m.monitor", "نظارت بر گفت‌وگوها", "comms", Placement.Bar),
        )),
        FeatureGroup("report", "گزارش و تنظیمات", "گزارش‌ها و پیکربندی", 6, false, listOf(
            f("r.center", "گزارش آموزشگاه", "report"),
            f("r.course", "گزارش دوره", "report"),
            f("s.rooms", "اتاق‌ها", "report", Placement.Settings),
            f("s.terms", "ترم‌ها", "report", Placement.Settings),
            f("s.holidays", "تعطیلات رسمی", "report", Placement.Settings),
        )),
        FeatureGroup("fin", "مالی و حقوق", "شهریه، هزینه و حقوق", 9, true, listOf(
            f("f.dash", "داشبورد مالی", "fin"),
            f("f.tuition", "تعریف شهریه و اقساط", "fin"),
            f("f.payments", "ثبت پرداخت و رسید", "fin"),
            f("f.expenses", "هزینه‌ها", "fin"),
            f("f.dues", "سررسیدها و بدهی‌ها", "fin"),
            f("f.contracts", "قراردادهای کارکنان", "fin"),
            f("f.months", "فهرست ماه‌های حقوق", "fin"),
            f("f.monthDetail", "جزئیات ماه و تصمیم رییس", "fin"),
            f("f.slip", "رسید حقوق", "fin"),
        )),
        FeatureGroup("sec", "دسترسی و امنیت", "نقش، مجوز و لاگ", 8, true, listOf(
            f("a.roles", "فهرست نقش‌ها", "sec"),
            f("a.roleEdit", "ویرایش نقش و مجوزها", "sec"),
            f("a.assign", "تخصیص نقش یا مجوز", "sec"),
            f("a.audit", "گزارش تغییرات (Audit log)", "sec"),
            f("a.dash", "داشبورد امنیتی", "sec"),
            f("a.logins", "ورودهای موفق و ناموفق", "sec"),
            f("a.sessions", "نشست‌های فعال و خروج اجباری", "sec"),
            f("a.impersonate", "ورود به‌جای کاربر", "sec"),
        )),
    )

    val all: List<Feature> = groups.flatMap { it.features }
    fun find(id: String): Feature? = all.firstOrNull { it.id == id }
    fun group(id: String): FeatureGroup? = groups.firstOrNull { it.id == id }
}

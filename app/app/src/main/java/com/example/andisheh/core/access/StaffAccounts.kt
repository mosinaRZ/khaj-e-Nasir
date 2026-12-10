package com.example.andisheh.core.access

import com.example.andisheh.core.model.SchoolStore

/**
 * ساخت StaffAccount (مجوزها + دامنه) از روی کاربر واردشده؛ جایگزین حساب‌های آزمایشی پوسته‌ی کارکنان.
 * نقش‌ها از SchoolStore می‌آیند و مجوز هر نقش از RolePresets (پیوست الف-۱۲ spec):
 *  - استاد: مجوزها فقط در دامنه‌ی دوره‌هایی که خودش استاد آن‌هاست
 *  - مبصر: نقش سراسری نیست؛ هر دانشجویی که مبصر یک دوره است مجوز موقت همان دوره را دارد
 *  - مدیر/حسابدار/منشی/پشتیبان: دامنه‌ی کل آموزشگاه
 * با اتصال به سرور، این‌جا از /me/access ساخته می‌شود و سرور مرجع نهایی مجوز است.
 */
internal object StaffAccounts {

    fun forOwner(): StaffAccount =
        StaffAccount("acc-owner", "owner", "رییس آموزشگاه", "09120000000", listOf("رییس"), RolePresets.owner(), true)

    fun forUser(school: SchoolStore, userId: String): StaffAccount? {
        val u = school.user(userId) ?: return null
        val taught = school.courses.filter { it.teacherId == u.id }.map { it.id }
        val monitored = school.courses.filter { it.monitorId == u.id }.map { it.id }

        val grants = mutableListOf<Grant>()
        val labels = mutableListOf<String>()
        fun add(roleId: String, courseIds: List<String> = emptyList()) {
            grants += RolePresets.grantsFor(roleId, courseIds)
            labels += RolePresets.label(roleId)
        }
        if ("manager" in u.roles) add(RolePresets.MANAGER)
        if ("teacher" in u.roles) add(RolePresets.TEACHER, taught)
        if ("accountant" in u.roles) add(RolePresets.ACCOUNTANT)
        if ("secretary" in u.roles) add(RolePresets.SECRETARY)
        if ("assistant" in u.roles) add(RolePresets.SUPPORT)
        if (monitored.isNotEmpty()) add(RolePresets.MONITOR, monitored)
        if (labels.isEmpty()) return null

        return StaffAccount(
            id = "acc-${u.id}",
            userId = u.id,
            name = u.name,
            phone = u.phone,
            roleLabels = labels,
            grants = grants.distinct(),
        )
    }
}

package com.example.andisheh.core.access

import com.example.andisheh.core.model.SchoolStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** نگاشت نقش‌های واقعی کاربر (SchoolStore) به مجوز + دامنه برای پنل کارکنان */
class StaffAccountsTest {
    private val school = SchoolStore()

    @Test fun ownerHasEveryPermission() {
        val acc = StaffAccounts.forOwner()
        assertTrue(acc.isOwner)
        assertEquals(PermCatalog.all.size, acc.grants.map { it.key }.distinct().size)
    }

    @Test fun teacherIsScopedToOwnCourses() {
        val teacher = StaffAccounts.forUser(school, "u7")
        assertNotNull(teacher)
        val taught = school.courses.filter { it.teacherId == "u7" }.map { it.id }.toSet()
        assertTrue(taught.isNotEmpty())
        val p = AccessPolicy(teacher.grants)
        taught.forEach { assertTrue(p.can(Perm.ATTENDANCE_RECORD, it)) }
        val other = school.courses.first { it.id !in taught }.id
        assertFalse(p.can(Perm.ATTENDANCE_RECORD, other))
    }

    @Test fun studentWhoMonitorsACourseGetsOnlyThatCourse() {
        val monitor = StaffAccounts.forUser(school, "u1")
        assertNotNull(monitor)
        val monitored = school.courses.filter { it.monitorId == "u1" }.map { it.id }.toSet()
        val p = AccessPolicy(monitor.grants)
        monitored.forEach { assertTrue(p.can(Perm.ATTENDANCE_RECORD, it)) }
        assertFalse(p.hasOrg(Perm.FINANCE_DASHBOARD))
    }

    @Test fun plainStudentOrParentHasNoStaffPanel() {
        // u2: دانشجو و مبصر هیچ دوره‌ای نیست؛ اگر مبصر باشد پنل دارد — فقط نبودن هر دو نقش را می‌سنجیم
        val u2 = school.user("u2")
        assertNotNull(u2)
        val monitors = school.courses.any { it.monitorId == "u2" }
        if (!monitors && u2.roles.all { it == "student" || it == "parent" }) {
            assertNull(StaffAccounts.forUser(school, "u2"))
        }
    }

    @Test fun accountantHasFinanceButNoAttendance() {
        val acc = StaffAccounts.forUser(school, "u11")
        assertNotNull(acc)
        val p = AccessPolicy(acc.grants)
        assertTrue(p.hasOrg(Perm.FINANCE_DASHBOARD))
        assertFalse(p.has(Perm.ATTENDANCE_RECORD))
    }
}

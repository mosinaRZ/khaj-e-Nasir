package com.example.andisheh.core.access

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessPolicyTest {
    private val teacher = AccessPolicy(listOf(Grant(Perm.ATTENDANCE_RECORD, Scope.COURSE, "c1"), Grant(Perm.PAYROLL_PAYSLIPS_VIEW, Scope.SELF, null)))

    @Test fun courseScopeCoversOnlyItsCourses() {
        assertTrue(teacher.can(Perm.ATTENDANCE_RECORD, "c1"))
        assertFalse(teacher.can(Perm.ATTENDANCE_RECORD, "c2"))
    }

    @Test fun orgScopeCoversEveryCourse() {
        val p = AccessPolicy(listOf(Grant(Perm.FINANCE_DASHBOARD, Scope.ORG, null)))
        assertTrue(p.can(Perm.FINANCE_DASHBOARD, "any"))
        assertTrue(p.hasOrg(Perm.FINANCE_DASHBOARD))
    }

    @Test fun selfScopeIsNotWide() {
        assertTrue(teacher.canSelf(Perm.PAYROLL_PAYSLIPS_VIEW))
        assertFalse(teacher.hasWide(Perm.PAYROLL_PAYSLIPS_VIEW))
    }

    @Test fun missingPermissionDeniesEverything() {
        assertFalse(AccessPolicy.NONE.has(Perm.USERS_VIEW))
        assertEquals(emptySet<String>(), AccessPolicy.NONE.courseIds(Perm.USERS_VIEW))
    }
}

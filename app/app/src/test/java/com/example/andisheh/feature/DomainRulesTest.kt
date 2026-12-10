package com.example.andisheh.feature

import com.example.andisheh.feature.attendance.domain.model.AttendanceStatus
import com.example.andisheh.feature.attendance.domain.usecase.statusForLateMinutes
import com.example.andisheh.feature.attendance.domain.usecase.validateNoticeReason
import com.example.andisheh.feature.auth.domain.usecase.isValidPhone
import com.example.andisheh.feature.auth.domain.usecase.validatePassword
import com.example.andisheh.feature.scoring.domain.model.StandingRow
import com.example.andisheh.feature.scoring.domain.usecase.rankStandings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DomainRulesTest {
    @Test fun graceWindow() {
        assertEquals(AttendanceStatus.PRESENT, statusForLateMinutes(0))
        assertEquals(AttendanceStatus.PRESENT, statusForLateMinutes(15))
        assertEquals(AttendanceStatus.LATE, statusForLateMinutes(16))
        assertEquals(AttendanceStatus.LATE, statusForLateMinutes(11, grace = 10))
    }

    @Test fun tiesShareRank() {
        val rows = listOf(
            StandingRow("a", "الف", 10), StandingRow("b", "ب", 10),
            StandingRow("c", "ج", 7), StandingRow("d", "د", 3),
        )
        assertEquals(listOf(1, 1, 3, 4), rankStandings(rows, "c").map { it.rank })
        assertEquals(true, rankStandings(rows, "c").first { it.studentId == "c" }.isMe)
    }

    @Test fun passwordPolicy() {
        assertNotNull(validatePassword("abc123"))
        assertNotNull(validatePassword("abcdefgh"))
        assertNotNull(validatePassword("12345678"))
        assertNull(validatePassword("demo1234"))
        assertNull(validatePassword("رمز۱۲۳۴۵۶۷۸"))
    }

    @Test fun phoneAndNotice() {
        assertEquals(true, isValidPhone("۰۹۱۲۸۴۱۲۲۰۱"))
        assertEquals(false, isValidPhone("0212345678"))
        assertNotNull(validateNoticeReason("ab"))
        assertNull(validateNoticeReason("بیماری"))
    }
}

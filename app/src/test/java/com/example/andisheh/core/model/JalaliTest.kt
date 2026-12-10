package com.example.andisheh.core.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JalaliTest {
    @Test fun nowruzConversions() {
        assertEquals(Triple(1404, 1, 1), Jalali.fromGregorian(2025, 3, 21))
        assertEquals(Triple(1403, 12, 30), Jalali.fromGregorian(2025, 3, 20))
        assertEquals(Triple(1405, 1, 1), Jalali.fromGregorian(2026, 3, 21))
    }

    @Test fun roundTrip() {
        assertEquals(LocalDate.of(2025, 3, 21), Jalali.toDate(1404, 1, 1))
        val d = LocalDate.of(2026, 12, 6)
        val (y, m, day) = Jalali.fromDate(d)
        assertEquals(d, Jalali.toDate(y, m, day))
    }

    @Test fun parseAcceptsPersianAndLatinDigits() {
        val expected = LocalDate.of(2025, 3, 21)
        assertEquals(expected, Jalali.parse("۱۴۰۴/۰۱/۰۱"))
        assertEquals(expected, Jalali.parse("1404/01/01"))
    }

    @Test fun parseRejectsInvalid() {
        assertNull(Jalali.parse("1404/13/01"))
        assertNull(Jalali.parse("abc"))
        assertNull(Jalali.parse("1404/01"))
    }

    @Test fun weekdayIndexStartsFromSaturday() {
        // ۲۱ مارس ۲۰۲۵ جمعه بود
        assertEquals(6, Jalali.weekdayIndex(LocalDate.of(2025, 3, 21)))
        assertEquals(0, Jalali.weekdayIndex(LocalDate.of(2025, 3, 22)))
    }

    @Test fun nationalIdChecksum() {
        assertTrue(isValidIranianNationalId("0499370899"))
        assertFalse(isValidIranianNationalId("1234567890"))
        assertFalse(isValidIranianNationalId("1111111111"))
        assertFalse(isValidIranianNationalId("12345"))
    }
}

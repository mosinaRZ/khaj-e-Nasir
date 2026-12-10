package com.example.andisheh.core

import com.example.andisheh.core.common.countdownFa
import com.example.andisheh.core.common.rials
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.core.model.toJalali
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreLogicTest {
    @Test fun leapYears() {
        assertTrue(JalaliCalendar.isLeap(1403))
        assertFalse(JalaliCalendar.isLeap(1404))
        assertEquals(30, JalaliCalendar.monthLength(1403, 12))
        assertEquals(29, JalaliCalendar.monthLength(1404, 12))
        assertEquals(31, JalaliCalendar.monthLength(1404, 1))
        assertEquals(30, JalaliCalendar.monthLength(1404, 7))
    }

    @Test fun nowruzAndWeekday() {
        val d = LocalDate.of(2025, 3, 21).toJalali()
        assertEquals(Triple(1404, 1, 1), Triple(d.year, d.month, d.day))
        assertEquals(6, JalaliCalendar.leadingBlanks(1404, 1)) // جمعه
    }

    @Test fun shiftWraps() {
        assertEquals(1405 to 1, JalaliCalendar.shift(1404, 12, 1))
        assertEquals(1403 to 12, JalaliCalendar.shift(1404, 1, -1))
    }

    @Test fun rialsFormatting() {
        assertEquals("۱۲٬۵۰۰٬۰۰۰ ریال", 12_500_000L.rials())
        assertEquals("۰ ریال", 0L.rials())
    }

    @Test fun countdown() {
        val t = LocalDateTime.of(2026, 1, 1, 10, 0)
        assertEquals("۴۵ دقیقه", countdownFa(t, t.plusMinutes(45)))
        assertEquals("۲ روز و ۳ ساعت", countdownFa(t, t.plusDays(2).plusHours(3)))
        assertEquals("اکنون", countdownFa(t, t))
    }
}

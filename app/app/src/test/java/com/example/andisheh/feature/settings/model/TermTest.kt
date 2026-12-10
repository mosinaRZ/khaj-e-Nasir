package com.example.andisheh.feature.settings.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TermTest {
    private val t = Term("t1", "ترم", LocalDate.of(2025, 9, 23), LocalDate.of(2025, 12, 21))

    @Test fun daysIsInclusive() = assertEquals(90, t.days)

    @Test fun containsBoundaries() {
        assertTrue(t.contains(t.start))
        assertTrue(t.contains(t.end))
        assertFalse(t.contains(t.end.plusDays(1)))
    }

    @Test fun overlapDetection() {
        val touching = Term("t2", "", t.end, t.end.plusDays(30))
        val apart = Term("t3", "", t.end.plusDays(1), t.end.plusDays(30))
        assertTrue(t.overlaps(touching))
        assertFalse(t.overlaps(apart))
    }

    @Test fun phases() {
        assertEquals(TermPhase.UPCOMING, t.phase(t.start.minusDays(1)))
        assertEquals(TermPhase.CURRENT, t.phase(t.start))
        assertEquals(TermPhase.PAST, t.phase(t.end.plusDays(1)))
    }

    @Test fun titleFromStartDate() = assertEquals("ترم پاییز ۱۴۰۴", termTitleFor(t.start))

    @Test fun hoursFormatting() {
        assertEquals("۲", fmtHours(120))
        assertEquals("۱٫۵", fmtHours(90))
    }
}

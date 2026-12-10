package com.example.andisheh.core.designsystem

import kotlin.test.Test
import kotlin.test.assertEquals

class PersianTextTest {
    @Test fun digitsToPersian() {
        assertEquals("۱۲۳۰", "1230".toFa())
        assertEquals("۷", 7.fa())
    }

    @Test fun normalizeUnifiesArabicLettersAndDigits() {
        assertEquals("یک12", normalizeFa("يك۱٢"))
        assertEquals("abc", normalizeFa("ABC"))
    }
}

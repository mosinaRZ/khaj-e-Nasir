package com.example.andisheh.core.common

import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * منبع زمان برنامه. همه‌ی منطق وابسته به «اکنون» (جلسه‌ی جاری، شمارش معکوس آزمون، سررسید قسط…)
 * از این رابط می‌خواند تا در تست قابل تثبیت باشد. (spec §۴: ذخیره UTC، نمایش جلالی — در نسخه‌ی
 * متصل به سرور، این‌جا ساعت UTC ← منطقه‌ی زمانی دستگاه تبدیل می‌شود.)
 */
internal interface AppClock {
    fun now(): LocalDateTime
    fun today(): LocalDate = now().toLocalDate()
}

internal object SystemAppClock : AppClock {
    override fun now(): LocalDateTime = LocalDateTime.now()
}

/** برای تست */
internal class FixedAppClock(private val at: LocalDateTime) : AppClock {
    override fun now(): LocalDateTime = at
}

/** جریانی که هر [periodMs] میلی‌ثانیه «اکنون» را می‌فرستد (برای شمارش معکوس زنده) */
internal fun AppClock.ticker(periodMs: Long = 30_000L): Flow<LocalDateTime> = flow {
    while (true) {
        emit(now())
        delay(periodMs)
    }
}

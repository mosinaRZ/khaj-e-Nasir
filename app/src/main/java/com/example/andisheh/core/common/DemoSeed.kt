package com.example.andisheh.core.common

import kotlin.math.abs

/**
 * داده‌ی نمونه‌ی «قطعی» (deterministic): با یک seed متنی همیشه همان عدد برمی‌گردد؛
 * پس حضور و غیاب، نمره و … بین اجراها و بین ریپازیتوری‌های نمونه هماهنگ می‌ماند.
 * فقط برای Fake*Repository ها؛ با اتصال به سرور حذف می‌شود.
 */
internal fun demoInt(seed: String, bound: Int): Int {
    var h = 1125899906842597L
    for (c in seed) h = 31 * h + c.code
    return (abs(h % bound.coerceAtLeast(1)).toInt())
}

internal fun <T> demoPick(seed: String, items: List<T>): T = items[demoInt(seed, items.size)]

/** درصدی از ۰..۹۹: مثلاً demoChance("x", 20) در حدود ۲۰٪ مواقع true است */
internal fun demoChance(seed: String, percent: Int): Boolean = demoInt(seed, 100) < percent

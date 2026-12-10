package com.example.andisheh.core.common

/**
 * شدت/لحن معنایی برای لایه‌ی domain؛ لایه‌ی UI با `Severity.tone()` آن را به رنگ تبدیل می‌کند
 * (domain نباید به designsystem وابسته باشد).
 */
internal enum class Severity { NEUTRAL, ACCENT, POSITIVE, CAUTION, NEGATIVE }

package com.example.andisheh.feature.auth.domain.usecase

import com.example.andisheh.core.designsystem.normalizeFa

/** قانون گذرواژه: حداقل ۸ نویسه، شامل حرف و رقم؛ null = معتبر */
internal fun validatePassword(raw: String): String? {
    val p = normalizeFa(raw)
    return when {
        p.length < 8 -> "گذرواژه حداقل ۸ نویسه باشد"
        p.none { it.isDigit() } -> "گذرواژه باید حداقل یک رقم داشته باشد"
        p.none { it.isLetter() } -> "گذرواژه باید حداقل یک حرف داشته باشد"
        else -> null
    }
}

/** شماره‌ی همراه ایران: ۰۹ + ۹ رقم */
internal fun normalizePhone(raw: String): String = normalizeFa(raw).filter { it.isDigit() }

internal fun isValidPhone(raw: String): Boolean = Regex("^09\\d{9}$").matches(normalizePhone(raw))

/** قدرت گذرواژه ۰..۴ برای نوار قدرت */
internal fun passwordStrength(raw: String): Int {
    val p = normalizeFa(raw)
    var s = 0
    if (p.length >= 8) s++
    if (p.length >= 12) s++
    if (p.any { it.isDigit() } && p.any { it.isLetter() }) s++
    if (p.any { !it.isLetterOrDigit() } || (p.any { it.isUpperCase() } && p.any { it.isLowerCase() })) s++
    return s
}

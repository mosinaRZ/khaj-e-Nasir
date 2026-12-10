package com.example.andisheh.core.common

/** نتیجه‌ی عملیات نوشتن؛ پیام خطا فارسی و آماده‌ی نمایش به کاربر است */
internal sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Fail(val message: String) : Outcome<Nothing>
}

internal inline fun <T> Outcome<T>.onOk(block: (T) -> Unit): Outcome<T> {
    if (this is Outcome.Ok) block(value)
    return this
}

internal inline fun <T> Outcome<T>.onFail(block: (String) -> Unit): Outcome<T> {
    if (this is Outcome.Fail) block(message)
    return this
}

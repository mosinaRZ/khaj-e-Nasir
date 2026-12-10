package com.example.andisheh.core.common

/** پیکربندی ثابت برنامه (تا اتصال به بک‌اند و BuildConfig) */
internal object AppConfig {
    /** نسخه‌ی برنامه؛ با versionCode در build.gradle.kts هماهنگ نگه دارید (هدر X-App-Version) */
    const val VERSION_CODE = 1
    const val VERSION_NAME = "0.2.0"

    /** حالت نمایشی: حساب‌های آزمایشی در صفحه‌ی ورود و نمایش کد OTP. قبل از انتشار false شود. */
    const val DEMO_MODE = true
    const val MAX_DEVICES = 3
    const val DEMO_OTP = "12345"
    const val OWNER_ID = "owner"
}

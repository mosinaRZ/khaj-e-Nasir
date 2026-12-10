package com.example.andisheh.feature.appupdate.domain.repository

/** پیکربندی سرور (`/v1/app/config`): حداقل نسخه‌ی پشتیبانی‌شده؛ کلاینت قدیمی صفحه‌ی «به‌روزرسانی لازم است» می‌بیند (spec §۷.۶) */
internal data class RemoteAppConfig(val minVersionCode: Int, val latestVersionName: String, val updateUrl: String, val message: String)

internal interface AppConfigRepository {
    fun current(): RemoteAppConfig
}

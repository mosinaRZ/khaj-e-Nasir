package com.example.andisheh.feature.appupdate.data.repository

import com.example.andisheh.feature.appupdate.domain.repository.AppConfigRepository
import com.example.andisheh.feature.appupdate.domain.repository.RemoteAppConfig

internal class FakeAppConfigRepository : AppConfigRepository {
    override fun current() = RemoteAppConfig(
        minVersionCode = 1,
        latestVersionName = "0.2.0",
        updateUrl = "https://example.com/khajenasir-man",
        message = "برای ادامه‌ی کار، نسخه‌ی جدید برنامه را نصب کنید.",
    )
}

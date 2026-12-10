package com.example.andisheh.feature.appupdate.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.common.AppConfig
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.feature.appupdate.domain.repository.RemoteAppConfig
import com.example.andisheh.core.designsystem.swBg

/** پاسخ HTTP 426 / نسخه‌ی قدیمی: «به‌روزرسانی لازم است» (spec §۷.۶) */
@Composable
internal fun UpdateRequiredScreen(config: RemoteAppConfig) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(14.dp).swBg(Sw.Accent))
        SwText("به‌روزرسانی لازم است", SwType.Display)
        SwText(config.message, SwType.Body, Sw.InkMuted)
        SwText("نسخه‌ی شما ${AppConfig.VERSION_NAME.toFa()} · نسخه‌ی جدید ${config.latestVersionName.toFa()}", SwType.Label, Sw.InkMuted)
        SwButton("دریافت نسخه‌ی جدید", {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(config.updateUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
    }
}

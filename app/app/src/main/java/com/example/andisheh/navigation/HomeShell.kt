package com.example.andisheh.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.ui.ChatMonitorScreen
import com.example.andisheh.feature.comms.ui.NoticesScreen
import com.example.andisheh.feature.comms.ui.PostersScreen
import com.example.andisheh.feature.comms.ui.SmsScreen
import com.example.andisheh.feature.comms.ui.smsTabFor
import com.example.andisheh.feature.dashboard.ui.DashboardScreen
import com.example.andisheh.feature.education.ui.CourseManagementScreen
import com.example.andisheh.feature.reports.ui.ReportsScreen
import com.example.andisheh.feature.reports.ui.reportTabFor
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.feature.security.ui.AccessSecurityScreen
import com.example.andisheh.feature.security.ui.secTabFor
import com.example.andisheh.feature.settings.model.SettingsStore
import com.example.andisheh.feature.settings.ui.SettingsScreen
import com.example.andisheh.feature.settings.ui.settingsTabFor
import com.example.andisheh.feature.users.ui.UserManagementScreen
import com.example.andisheh.core.designsystem.SwBackBar
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwNavBar
import com.example.andisheh.core.designsystem.SwNavEntry
import com.example.andisheh.core.designsystem.SwSpace
import com.example.andisheh.core.designsystem.Tone

/** ترتیب در RTL از راست: کاربران، گفتگو، خانه (وسط)، پیامک، تنظیمات */
internal enum class ShellTab(val label: String, val icon: ImageVector) {
    Users("کاربران", Icons.Default.Person),
    Chat("گفتگو", Icons.Default.Email),
    Home("خانه", Icons.Default.Home),
    Messages("پیامک", Icons.AutoMirrored.Filled.Send),
    Settings("تنظیمات", Icons.Default.Settings),
}

@Composable
internal fun HomeShell(
    store: SchoolStore,
    sec: SecurityStore,
    settings: SettingsStore = remember(store) { SettingsStore(store) },
    comms: CommsStore = remember(store, settings, sec) { CommsStore(store, settings, sec) },
    chatBadge: Int = comms.reviewCount,
    chatContent: @Composable () -> Unit = { ChatMonitorScreen(comms) },
    messagesContent: @Composable () -> Unit = { SmsScreen(store, comms, settings) },
    settingsContent: @Composable () -> Unit = { SettingsScreen(store, settings) },
    /** صفحه‌های گروه «مالی و حقوق» (فقط رییس)؛ بدون تأمین، «به‌زودی» نشان داده می‌شود */
    financeContent: @Composable (Feature) -> Unit = { ComingSoon(it.title) },
) {
    var tab by rememberSaveable { mutableStateOf(ShellTab.Home) }
    var feature by remember { mutableStateOf<Feature?>(null) }

    BackHandler(enabled = feature != null) { feature = null }
    BackHandler(enabled = feature == null && tab != ShellTab.Home) { tab = ShellTab.Home }

    Box(Modifier.fillMaxSize()) {
        val f = feature
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val who = sec.impersonating
            if (who != null) ImpersonationBanner(who.name, sec.impersonationReason) { sec.endImpersonation() }
            Box(Modifier.weight(1f)) {
                if (f != null) {
                    FeatureHost(store, sec, settings, comms, f, financeContent, onBack = { feature = null })
                } else when (tab) {
                    ShellTab.Home -> DashboardScreen(store, sec, onOpenFeature = { feature = it }, onOpenTab = { tab = it })
                    ShellTab.Users -> UserManagementScreen(store)
                    ShellTab.Chat -> chatContent()
                    ShellTab.Messages -> messagesContent()
                    ShellTab.Settings -> settingsContent()
                }
            }
        }
        FloatingNav(
            selected = tab,
            chatBadge = chatBadge,
            onSelect = { feature = null; tab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/* ═════════════════════════ Floating bar ═════════════════════════ */

@Composable
internal fun FloatingNav(
    selected: ShellTab,
    chatBadge: Int,
    onSelect: (ShellTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    SwNavBar(
        entries = ShellTab.entries.map {
            SwNavEntry(it.name, it.label, it.icon, badge = if (it == ShellTab.Chat) chatBadge else 0, emphasized = it == ShellTab.Home)
        },
        selectedId = selected.name,
        onSelect = { id -> onSelect(ShellTab.valueOf(id)) },
        modifier = modifier,
    )
}

/* ═════════════════════════ Feature host ═════════════════════════ */

@Composable
private fun FeatureHost(store: SchoolStore, sec: SecurityStore, settings: SettingsStore, comms: CommsStore, f: Feature, financeContent: @Composable (Feature) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SwBackBar("داشبورد  ·  ${f.title}", onBack)
        Box(Modifier.weight(1f)) {
            when (f.groupId) {
                "edu" -> CourseManagementScreen(store)
                "fin" -> financeContent(f)
                "users" -> UserManagementScreen(store)
                "sec" -> AccessSecurityScreen(store, sec, secTabFor(f.id))
                "comms" -> when (f.id) {
                    "m.posters" -> PostersScreen(store, comms, settings)
                    "m.posterEdit" -> PostersScreen(store, comms, settings, startCreate = true)
                    "m.notice" -> NoticesScreen(comms)
                    "m.monitor" -> ChatMonitorScreen(comms)
                    else -> SmsScreen(store, comms, settings, smsTabFor(f.id))
                }
                "report" ->
                    if (f.placement == Placement.Settings) SettingsScreen(store, settings, settingsTabFor(f.id))
                    else ReportsScreen(store, settings, reportTabFor(f.id))
                else -> ComingSoon(f.title)
            }
        }
    }
}

@Composable
private fun ImpersonationBanner(name: String, reason: String, onEnd: () -> Unit) {
    SwBanner("ورود به‌جای $name · $reason", tone = Tone.Negative, action = "پایان", onAction = onEnd)
}

@Composable
internal fun ComingSoon(title: String) {
    Column(Modifier.fillMaxSize()) {
        SwHeader("آموزشگاه هوشمند خواجه نصیر", title)
        Column(Modifier.padding(SwSpace.Screen)) {
            SwEmpty("این صفحه در گام بعدی ساخته می‌شود", "مسیر ناوبری آماده است؛ کافی است صفحه‌ی «$title» را به FeatureHost وصل کنید.")
        }
    }
}

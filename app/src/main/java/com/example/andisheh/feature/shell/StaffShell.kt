package com.example.andisheh.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.LocalStaffNav
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffNav
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBackBar
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.SwNoAccess
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.rememberTick
import com.example.andisheh.core.designsystem.SwBadge
import com.example.andisheh.feature.account.ui.AccountScreen
import com.example.andisheh.feature.attendance.ui.StaffAttendanceScreen
import com.example.andisheh.feature.calendar.ui.StaffCalendarScreen
import com.example.andisheh.feature.classes.ui.ClassDetailScreen
import com.example.andisheh.feature.classes.ui.ClassesScreen
import com.example.andisheh.feature.comms.ui.ChatMonitorScreen
import com.example.andisheh.feature.comms.ui.PostersScreen
import com.example.andisheh.feature.comms.ui.StaffAnnouncementsScreen
import com.example.andisheh.feature.comms.ui.StaffChatScreen
import com.example.andisheh.feature.comms.ui.StaffSmsScreen
import com.example.andisheh.feature.exams.ui.StaffExamsScreen
import com.example.andisheh.feature.finance.ui.StaffFinanceScreen
import com.example.andisheh.feature.grading.ui.GradingScreen
import com.example.andisheh.feature.home.ui.StaffHomeScreen
import com.example.andisheh.feature.inbox.ui.InboxScreen
import com.example.andisheh.feature.live.ui.LiveScreen
import com.example.andisheh.feature.payroll.ui.PayrollScreen
import com.example.andisheh.feature.payroll.ui.PayslipsScreen
import com.example.andisheh.feature.reports.ui.StaffReportsScreen
import com.example.andisheh.feature.scoring.ui.ScoringScreen
import com.example.andisheh.feature.sessions.ui.SessionsScreen
import com.example.andisheh.feature.users.ui.StaffUsersScreen
import com.example.andisheh.feature.users.ui.SupportScreen
import com.example.andisheh.core.designsystem.SwNavBar
import com.example.andisheh.core.designsystem.SwNavEntry
import com.example.andisheh.core.designsystem.SwSpace
import androidx.compose.foundation.layout.statusBarsPadding

/* ═════════════════════════ پوسته‌ی کارکنان ═════════════════════════
 * ناوبری: نوار شناور پویا (فقط تب‌هایی که مجوزش هست) + پشته‌ی مسیر برای صفحه‌های عمیق‌تر.
 * هر مسیر قبل از نمایش دوباره با StaffFeatures.allowed سنجیده می‌شود (دفاع در عمق)؛ مسیر ناشناخته → خانه.
 */

private data class TabDef(val id: String, val label: String, val icon: ImageVector)

@Composable
internal fun StaffShell(
    env: StaffEnv,
    onLogout: () -> Unit,
    switchPanel: Pair<String, () -> Unit>? = null,
    changePassword: ((String, String, (String?) -> Unit) -> Unit)? = null,
    impersonatedName: String? = null,
    onEndImpersonation: () -> Unit = {},
) {
    val policy = env.policy
    val tabs = remember(policy) {
        buildList {
            add(TabDef(Routes.HOME, "خانه", Icons.Default.Home))
            add(TabDef(Routes.CALENDAR, "تقویم", Icons.Default.DateRange))
            if (StaffFeatures.find(Routes.CLASSES)?.allowed?.invoke(policy) == true) add(TabDef(Routes.CLASSES, "دوره‌ها", Icons.Default.List))
            if (StaffFeatures.find(Routes.CHAT)?.allowed?.invoke(policy) == true) add(TabDef(Routes.CHAT, "گفتگو", Icons.Default.Email))
            add(TabDef(Routes.ACCOUNT, "حساب", Icons.Default.Person))
        }
    }
    val tabIds = tabs.map { it.id }
    var tab by remember { mutableStateOf(Routes.HOME) }
    val stack = remember { mutableStateListOf<StaffRoute>() }

    val nav = remember(tabIds) {
        object : StaffNav {
            override fun open(route: StaffRoute) {
                if (route.id in tabIds && route.courseId == null && route.itemId == null && route.tab == null) {
                    stack.clear(); tab = route.id
                } else if (stack.lastOrNull() != route) stack.add(route)
            }
            override fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else tab = Routes.HOME }
        }
    }

    BackHandler(enabled = stack.isNotEmpty() || tab != Routes.HOME) { nav.back() }

    val current: StaffRoute = stack.lastOrNull() ?: StaffRoute(tab)
    val tick = rememberTick()

    CompositionLocalProvider(LocalStaffNav provides nav) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                if (impersonatedName != null) {
                    SwBanner("ورود به‌جای $impersonatedName — همه‌ی اقدام‌ها با نام او در Audit log ثبت می‌شود", tone = Tone.Negative, action = "پایان", onAction = onEndImpersonation)
                }
                if (stack.isNotEmpty()) {
                    val title = StaffFeatures.find(current.id)?.title ?: when (current.id) {
                        Routes.CLASS_DETAIL -> "جزئیات دوره"
                        Routes.INBOX -> "اعلان‌ها"
                        else -> "بازگشت"
                    }
                    SwBackBar(title) { nav.back() }
                }
                Box(Modifier.weight(1f)) {
                    Crossfade(targetState = current, label = "staffRoute") { r -> FeatureHost(env, r, onLogout, switchPanel, changePassword) }
                }
            }
            StaffNavBar(
                tabs = tabs, selected = if (stack.isEmpty()) tab else tabs.firstOrNull { it.id == tab }?.id ?: Routes.HOME,
                badges = mapOf(Routes.HOME to env.inbox.unreadCount(env.ctx)),
                onSelect = { id -> tick(); stack.clear(); tab = id },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun StaffNavBar(tabs: List<TabDef>, selected: String, badges: Map<String, Int>, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    SwNavBar(
        entries = tabs.map { SwNavEntry(it.id, it.label, it.icon, badge = badges[it.id] ?: 0, emphasized = it.id == Routes.HOME) },
        selectedId = selected,
        onSelect = onSelect,
        modifier = modifier,
    )
}

/* ═════════════════════════ Host ═════════════════════════ */

@Composable
private fun FeatureHost(
    env: StaffEnv,
    route: StaffRoute,
    onLogout: () -> Unit,
    switchPanel: Pair<String, () -> Unit>?,
    changePassword: ((String, String, (String?) -> Unit) -> Unit)?,
) {
    val feature = StaffFeatures.find(route.id)
    val open = when (route.id) {
        Routes.HOME, Routes.CALENDAR, Routes.ACCOUNT, Routes.INBOX -> true
        Routes.CLASS_DETAIL -> StaffFeatures.find(Routes.CLASSES)?.allowed?.invoke(env.policy) == true
        else -> feature?.allowed?.invoke(env.policy) == true
    }
    if (!open) {
        Column(Modifier.fillMaxSize().padding(SwSpace.Screen)) { SwNoAccess(feature?.needed ?: PermCatalog.label(Perm.COURSES_VIEW)) }
        return
    }
    when (route.id) {
        Routes.HOME -> StaffHomeScreen(env, route)
        Routes.CALENDAR -> StaffCalendarScreen(env, route)
        Routes.ACCOUNT -> AccountScreen(env, route, onLogout, switchPanel, changePassword)
        Routes.INBOX -> InboxScreen(env, route)
        Routes.CLASSES -> ClassesScreen(env, route)
        Routes.CLASS_DETAIL -> ClassDetailScreen(env, route)
        Routes.ATTENDANCE -> StaffAttendanceScreen(env, route)
        Routes.SESSIONS -> SessionsScreen(env, route)
        Routes.GRADING -> GradingScreen(env, route)
        Routes.EXAMS -> StaffExamsScreen(env, route)
        Routes.SCORING -> ScoringScreen(env, route)
        Routes.REPORTS -> StaffReportsScreen(env, route)
        Routes.LIVE -> LiveScreen(env, route)
        Routes.CHAT -> StaffChatScreen(env, route)
        Routes.ANNOUNCE -> StaffAnnouncementsScreen(env, route)
        Routes.SMS -> StaffSmsScreen(env, route)
        Routes.ADS -> PostersScreen(env.school, env.comms, env.settings)
        Routes.CHAT_MONITOR -> ChatMonitorScreen(env.comms)
        Routes.FINANCE -> StaffFinanceScreen(env, route)
        Routes.PAYROLL -> PayrollScreen(env, route)
        Routes.PAYSLIPS -> PayslipsScreen(env, route)
        Routes.USERS -> StaffUsersScreen(env, route)
        Routes.SUPPORT -> SupportScreen(env, route)
        else -> StaffHomeScreen(env, StaffRoute(Routes.HOME))
    }
}

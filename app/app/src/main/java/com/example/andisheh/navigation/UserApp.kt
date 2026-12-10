package com.example.andisheh.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.feature.account.ui.DevicesScreen
import com.example.andisheh.feature.account.ui.MoreScreen
import com.example.andisheh.feature.account.ui.ProfileScreen
import com.example.andisheh.feature.attendance.ui.AttendanceScreen
import com.example.andisheh.feature.calendar.ui.CalendarScreen
import com.example.andisheh.feature.comms.ui.ChatScreen
import com.example.andisheh.feature.comms.ui.MessagesScreen
import com.example.andisheh.feature.comms.ui.NotificationsScreen
import com.example.andisheh.feature.comms.ui.viewmodel.MessagesBadgeViewModel
import com.example.andisheh.feature.dashboard.ui.HomeScreen
import com.example.andisheh.feature.education.ui.ClassDetailScreen
import com.example.andisheh.feature.education.ui.LiveJoinScreen
import com.example.andisheh.feature.education.ui.MyClassesScreen
import com.example.andisheh.feature.exams.ui.ExamsScreen
import com.example.andisheh.feature.finance.ui.FinanceScreen
import com.example.andisheh.feature.grading.ui.GradesScreen
import com.example.andisheh.feature.recordings.ui.RecordingsScreen
import com.example.andisheh.feature.reports.ui.ReportCardScreen
import com.example.andisheh.feature.scoring.ui.ScoresScreen
import com.example.andisheh.navigation.route.AttendanceRoute
import com.example.andisheh.navigation.route.ChatRoute
import com.example.andisheh.navigation.route.ClassDetailRoute
import com.example.andisheh.navigation.route.DevicesRoute
import com.example.andisheh.navigation.route.ExamsRoute
import com.example.andisheh.navigation.route.FinanceRoute
import com.example.andisheh.navigation.route.GradesRoute
import com.example.andisheh.navigation.route.LiveJoinRoute
import com.example.andisheh.navigation.route.MainRoute
import com.example.andisheh.navigation.route.NotificationsRoute
import com.example.andisheh.navigation.route.ProfileRoute
import com.example.andisheh.navigation.route.RecordingsRoute
import com.example.andisheh.navigation.route.ReportCardRoute
import com.example.andisheh.navigation.route.ScoresRoute
import com.example.andisheh.navigation.route.toRoute as linkRoute
import com.example.andisheh.feature.comms.domain.model.DeepLink
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwNavBar
import com.example.andisheh.core.designsystem.SwNavEntry
import com.example.andisheh.core.designsystem.Tone

/** ترتیب در RTL از راست: کلاس‌ها، تقویم، خانه (وسط)، پیام‌ها، بیشتر */
internal enum class UserTab(val label: String, val icon: ImageVector) {
    Classes("کلاس‌ها", Icons.AutoMirrored.Filled.List),
    Calendar("تقویم", Icons.Default.DateRange),
    Home("خانه", Icons.Default.Home),
    Messages("پیام‌ها", Icons.AutoMirrored.Filled.Send),
    More("بیشتر", Icons.Default.Menu),
}

private const val DUR = 320

/** اپ دانشجو/والد: یک NavHost با تب‌های شناور و صفحه‌های push شده */
@Composable
internal fun UserApp(impersonatedName: String?, onEndImpersonation: () -> Unit, switchPanel: Pair<String, () -> Unit>? = null) {
    val nav = rememberNavController()
    Column(Modifier.fillMaxSize().then(if (impersonatedName != null) Modifier.statusBarsPadding() else Modifier)) {
        if (impersonatedName != null) ImpersonationBar(impersonatedName, onEndImpersonation)
        NavHost(
            navController = nav,
            startDestination = MainRoute,
            modifier = Modifier.weight(1f),
            enterTransition = { slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(DUR)) + fadeIn(tween(DUR)) },
            exitTransition = { fadeOut(tween(DUR)) },
            popEnterTransition = { fadeIn(tween(DUR)) },
            popExitTransition = { slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(DUR)) + fadeOut(tween(DUR)) },
        ) {
            composable<MainRoute> { MainTabs(nav, switchPanel) }
            composable<ClassDetailRoute> { e ->
                val r = e.toRoute<ClassDetailRoute>()
                ClassDetailScreen(
                    courseId = r.courseId,
                    onBack = { nav.popBackStack() },
                    onOpenAttendance = { nav.navigate(AttendanceRoute(r.courseId)) },
                    onOpenRecordings = { id -> nav.navigate(RecordingsRoute(id)) },
                    onJoinLive = { c, s -> nav.navigate(LiveJoinRoute(c, s)) },
                )
            }
            composable<LiveJoinRoute> { e ->
                val r = e.toRoute<LiveJoinRoute>()
                LiveJoinScreen(r.courseId, r.sessionId, onBack = { nav.popBackStack() })
            }
            composable<AttendanceRoute> { e -> AttendanceScreen({ nav.popBackStack() }, e.toRoute<AttendanceRoute>().courseId) }
            composable<RecordingsRoute> { e -> RecordingsScreen({ nav.popBackStack() }, e.toRoute<RecordingsRoute>().courseId) }
            composable<GradesRoute> { e -> GradesScreen({ nav.popBackStack() }, e.toRoute<GradesRoute>().showGradesFirst) }
            composable<ExamsRoute> { e -> ExamsScreen({ nav.popBackStack() }, e.toRoute<ExamsRoute>().examId) }
            composable<ScoresRoute> { ScoresScreen({ nav.popBackStack() }) }
            composable<FinanceRoute> { FinanceScreen({ nav.popBackStack() }) }
            composable<ReportCardRoute> { ReportCardScreen({ nav.popBackStack() }) }
            composable<NotificationsRoute> { NotificationsScreen({ nav.popBackStack() }) { link -> nav.openLink(link) } }
            composable<ChatRoute> { e -> ChatScreen(e.toRoute<ChatRoute>().threadId, { nav.popBackStack() }) }
            composable<ProfileRoute> { ProfileScreen({ nav.popBackStack() }) }
            composable<DevicesRoute> { DevicesScreen({ nav.popBackStack() }) }
        }
    }
}

private fun NavHostController.openLink(link: DeepLink) {
    link.linkRoute()?.let { navigate(it) }
}

@Composable
private fun MainTabs(nav: NavHostController, switchPanel: Pair<String, () -> Unit>?) {
    var tabName by rememberSaveable { mutableStateOf(UserTab.Home.name) }
    val tab = UserTab.valueOf(tabName)
    BackHandler(enabled = tab != UserTab.Home) { tabName = UserTab.Home.name }
    val badge by appViewModel { c -> MessagesBadgeViewModel(c) }.unread.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        when (tab) {
            UserTab.Home -> HomeScreen(
                onOpenClass = { nav.navigate(ClassDetailRoute(it)) },
                onOpenExams = { nav.navigate(ExamsRoute(it)) },
                onOpenGrades = { nav.navigate(GradesRoute()) },
                onOpenScores = { nav.navigate(ScoresRoute) },
                onOpenAttendance = { nav.navigate(AttendanceRoute()) },
                onOpenFinance = { nav.navigate(FinanceRoute) },
                onOpenNotifications = { nav.navigate(NotificationsRoute) },
                onJoinLive = { c, s -> nav.navigate(LiveJoinRoute(c, s)) },
            )
            UserTab.Classes -> MyClassesScreen(onOpenClass = { nav.navigate(ClassDetailRoute(it)) })
            UserTab.Calendar -> CalendarScreen(onOpenLink = { nav.openLink(it) })
            UserTab.Messages -> MessagesScreen(
                onOpenThread = { nav.navigate(ChatRoute(it)) },
                onOpenNotifications = { nav.navigate(NotificationsRoute) },
            )
            UserTab.More -> MoreScreen(
                onOpenProfile = { nav.navigate(ProfileRoute) },
                onOpenDevices = { nav.navigate(DevicesRoute) },
                onOpenReport = { nav.navigate(ReportCardRoute) },
                onOpenAttendance = { nav.navigate(AttendanceRoute()) },
                onOpenGrades = { nav.navigate(GradesRoute()) },
                onOpenExams = { nav.navigate(ExamsRoute()) },
                onOpenScores = { nav.navigate(ScoresRoute) },
                onOpenFinance = { nav.navigate(FinanceRoute) },
                onOpenRecordings = { nav.navigate(RecordingsRoute()) },
                switchPanel = switchPanel,
            )
        }
        UserNavBar(tab, badge, { tabName = it.name }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun UserNavBar(selected: UserTab, badge: Int, onSelect: (UserTab) -> Unit, modifier: Modifier = Modifier) {
    SwNavBar(
        entries = UserTab.entries.map {
            SwNavEntry(it.name, it.label, it.icon, badge = if (it == UserTab.Messages) badge else 0, emphasized = it == UserTab.Home)
        },
        selectedId = selected.name,
        onSelect = { id -> onSelect(UserTab.valueOf(id)) },
        modifier = modifier,
    )
}

@Composable
private fun ImpersonationBar(name: String, onEnd: () -> Unit) {
    SwBanner("ورود به‌جای «$name» · فقط‌خواندنی", tone = Tone.Negative, action = "پایان", onAction = onEnd)
}

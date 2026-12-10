package com.example.andisheh.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.countdownFa
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.common.rialsCompact
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCountUp
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwListRow
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatTile
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.comms.ui.PosterCarousel
import com.example.andisheh.feature.dashboard.ui.viewmodel.HomeViewModel
import com.example.andisheh.core.designsystem.swBg

@Composable
internal fun HomeScreen(
    onOpenClass: (String) -> Unit,
    onOpenExams: (String?) -> Unit,
    onOpenGrades: () -> Unit,
    onOpenScores: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenNotifications: () -> Unit,
    onJoinLive: (courseId: String, sessionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = appViewModel { c -> HomeViewModel(c) }
    val s by vm.state.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        SwTopBar(
            if (s.studentName.isBlank()) "خانه" else "سلام، ${s.studentName.substringBefore(' ')}",
            kicker = JalaliCalendar.long(s.now.toLocalDate()),
            actions = {
                Box(Modifier.padding(horizontal = 8.dp)) {
                    SwButton(
                        if (s.unreadNotifications > 0) "اعلان‌ها (${s.unreadNotifications.fa()})" else "اعلان‌ها",
                        onOpenNotifications, kind = BtnKind.Text,
                    )
                }
            },
        )
        if (s.isLoading) { SwSkeletonList(); return@Column }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = SwTabListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.viaParent) item { SwBanner("در حال مشاهده‌ی ${s.studentName}", tone = Tone.Accent) }

            // قهرمان: جلسه‌ی بعدی
            item {
                SwEnter(0) {
                    val n = s.next
                    SwInkCard(onClick = n?.let { (c, _) -> { onOpenClass(c.courseId) } }) {
                        if (n == null) {
                            SwText("جلسه‌ی پیش‌رویی ندارید", SwType.Heading, Color.White)
                            SwText("وقتی کلاس جدیدی ثبت شود، اینجا می‌بینید.", SwType.Small, Color.White.copy(alpha = 0.7f))
                        } else {
                            val (c, sess) = n
                            SwText(if (s.nextIsLive) "اکنون در حال برگزاری" else "جلسه‌ی بعدی", SwType.Label, Color.White.copy(alpha = 0.7f))
                            SwText(c.title, SwType.Display, Color.White, maxLines = 2)
                            SwText(
                                "${JalaliCalendar.relative(sess.date, s.now.toLocalDate())} · ${hmFa(sess.start)} · ${sess.room}",
                                SwType.Body, Color.White.copy(alpha = 0.85f),
                            )
                            if (!s.nextIsLive) SwText("شروع تا ${countdownFa(s.now, sess.start)} دیگر", SwType.Label, Color.White.copy(alpha = 0.7f))
                            if (s.nextIsLive && sess.mode == com.example.andisheh.feature.education.domain.model.SessionMode.ONLINE && !s.readOnly) {
                                SwButton("ورود به کلاس آنلاین", { onJoinLive(c.courseId, sess.id) }, Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }

            // حلقه‌ها
            item {
                SwEnter(1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val att = s.attendance
                        SwCard(Modifier.weight(1f), onClick = onOpenAttendance) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwRing(att?.rate ?: 0f, size = 84.dp, stroke = 8.dp) { SwText(percentFa(att?.rate ?: 0f), SwType.Title) }
                                SwText("حضور", SwType.Label, Sw.InkMuted)
                            }
                        }
                        val sc = s.score
                        SwCard(Modifier.weight(1f), onClick = onOpenScores) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwRing(
                                    if (sc == null || sc.population == 0) 0f else 1f - (sc.rank - 1f) / sc.population,
                                    size = 84.dp, stroke = 8.dp, color = Sw.Ink,
                                ) { SwCountUp(sc?.total ?: 0, style = SwType.Title) }
                                SwText(if (sc == null) "امتیاز" else "امتیاز · رتبه ${sc.rank.fa()}", SwType.Label, Sw.InkMuted)
                            }
                        }
                    }
                }
            }

            // آزمون پیش‌رو
            s.nextExam?.let { e ->
                item {
                    SwEnter(2) {
                        SwCard(onClick = { onOpenExams(e.id) }) {
                            SwListRow(
                                e.title,
                                subtitle = "${e.courseTitle} · ${JalaliCalendar.relative(e.startsAt.toLocalDate(), s.now.toLocalDate())} ${hmFa(e.startsAt)}",
                                meta = "تا ${countdownFa(s.now, e.startsAt)} دیگر",
                                leading = { Box(Modifier.padding(4.dp).height(36.dp).swBg(Sw.Negative).padding(horizontal = 2.dp)) },
                            )
                        }
                    }
                }
            }

            // تکلیف‌های باز
            if (s.openAssignments.isNotEmpty()) {
                item { SwSectionTitle("تکلیف‌های باز", trailing = s.openAssignments.size.fa()) }
                item {
                    SwCard {
                        Column {
                            s.openAssignments.take(3).forEach { a ->
                                SwListRow(
                                    a.title,
                                    subtitle = a.courseTitle,
                                    meta = a.dueAt?.let { "مهلت: ${JalaliCalendar.relative(it.toLocalDate(), s.now.toLocalDate())} ${hmFa(it)}" },
                                    onClick = onOpenGrades,
                                )
                            }
                        }
                    }
                }
            }

            // مالی
            s.finance?.takeIf { it.netRials > 0 }?.let { f ->
                item {
                    SwCard(onClick = onOpenFinance) {
                        Row(Modifier.fillMaxWidth()) {
                            SwStatTile(f.remainingRials.rialsCompact(), "مانده‌ی شهریه", Modifier.weight(1f), if (f.overdueCount > 0) Tone.Negative else Tone.Neutral,
                                hint = if (f.overdueCount > 0) "${f.overdueCount.fa()} قسط معوق" else null)
                            SwStatTile(f.nextDue?.dueDate?.let { JalaliCalendar.short(it) } ?: "—", "سررسید بعدی", Modifier.weight(1f))
                        }
                    }
                }
            }

            // اطلاعیه‌ها
            if (s.announcements.isNotEmpty()) {
                item { SwSectionTitle("اطلاعیه‌ها") }
                item {
                    SwCard {
                        Column {
                            s.announcements.forEach { a ->
                                SwListRow(a.title, subtitle = a.body, meta = if (a.pinned) "سنجاق‌شده" else a.priority.label.takeIf { a.priority != com.example.andisheh.feature.comms.domain.model.AnnouncementPriority.NORMAL })
                            }
                        }
                    }
                }
            }

            if (s.posters.isNotEmpty()) item { PosterCarousel(s.posters) }
        }
    }
}

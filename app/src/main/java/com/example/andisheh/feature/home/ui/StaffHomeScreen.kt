package com.example.andisheh.feature.home.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.AttentionItem
import com.example.andisheh.core.access.CalEvent
import com.example.andisheh.core.access.LocalStaffNav
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.fmtHm
import com.example.andisheh.core.common.fmtJalaliLong
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwAgendaRow
import com.example.andisheh.core.designsystem.SwBadge
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwList
import com.example.andisheh.core.designsystem.SwProgress
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.swBlock
import com.example.andisheh.feature.sessions.model.Occurrence
import com.example.andisheh.feature.sessions.model.SessionState
import com.example.andisheh.feature.shell.StaffFeature
import com.example.andisheh.feature.shell.StaffFeatures
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ خانه‌ی کارکنان ═════════════════════════
 * «اکنون / بعدی» با شمارش معکوس زنده، شاخص‌های متناسب نقش، «نیازمند اقدام» (از AttentionSource ها)،
 * برنامه‌ی امروز (از CalendarSource ها) و شبکه‌ی ویژگی‌های مجاز. همه‌چیز از مجوزهای کاربر فیلتر می‌شود.
 */

@Composable
internal fun StaffHomeScreen(env: StaffEnv, route: StaffRoute) {
    val nav = LocalStaffNav.current
    val me = env.me
    val ctx = env.ctx
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }

    val myCourses = env.courses(Perm.COURSES_VIEW, Perm.ATTENDANCE_RECORD, Perm.LIVE_HOST)
    val next = env.sessions.nextOf(myCourses, now)
    val today = LocalDate.now()
    val agenda: List<CalEvent> = env.calendarSources.flatMap { it.events(today, today, ctx) }
        .sortedWith(compareBy({ it.startMin ?: Int.MAX_VALUE }, { it.title }))
    val attention: List<AttentionItem> = env.attentionSources.flatMap { it.items(ctx) }
    val unread = env.inbox.unreadCount(ctx)
    val firstName = me.name.split(" ").firstOrNull { it !in setOf("دکتر", "مهندس", "استاد") } ?: me.name
    val features = StaffFeatures.visible(env.policy)

    Column(Modifier.fillMaxSize()) {
        SwHeader(me.roleLine, "سلام، $firstName") {
            Box {
                SwIconButton(Icons.Default.Notifications, "اعلان‌ها") { nav.open(StaffRoute(Routes.INBOX)) }
                if (unread > 0) SwBadge(unread, Modifier.align(Alignment.TopEnd))
            }
        }
        Box(Modifier.weight(1f)) {
            SwList {
                item { HeroNext(next, now) { o -> nav.open(StaffRoute(Routes.ATTENDANCE, courseId = o.course.id, sessionId = o.id)) } }
                item {
                    SwStatRow(
                        listOf(
                            agenda.size.fa() to "برنامه‌ی امروز",
                            attention.sumOf { it.count }.fa() to "نیازمند اقدام",
                            myCourses.size.fa() to "دوره‌های من",
                        )
                    )
                }
                if (attention.isNotEmpty()) swBlock("نیازمند اقدام", attention.size.fa()) {
                    attention.forEach { a -> AttentionCard(a) { a.route?.let { nav.open(it) } } }
                }
                swBlock("برنامه‌ی امروز", fmtJalaliLong(today)) {
                    if (agenda.isEmpty()) SwEmpty("امروز برنامه‌ای ندارید", "رویدادهای مجاز شما (جلسه، آزمون، مهلت) اینجا می‌آید.")
                    else agenda.forEach { e ->
                        SwAgendaRow(
                            time = e.startMin?.let { fmtHm(it) } ?: "—", title = e.title, subtitle = e.subtitle, tone = e.tone,
                            trailing = e.kind.label, onClick = e.route?.let { r -> { nav.open(r) } },
                        )
                    }
                }
                StaffFeatures.groups.forEach { g ->
                    val inGroup = features.filter { it.group == g }
                    if (inGroup.isNotEmpty()) swBlock(g, inGroup.size.fa()) {
                        inGroup.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { f -> FeatureCard(f, Modifier.weight(1f)) { nav.open(StaffRoute(f.id)) } }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroNext(next: Occurrence?, now: LocalDateTime, onOpen: (Occurrence) -> Unit) {
    if (next == null) {
        SwEmpty("جلسه‌ی پیش‌رویی ندارید", "وقتی جلسه‌ای برنامه‌ریزی شود، شمارش معکوس آن اینجا نمایش داده می‌شود.")
        return
    }
    val live = next.state == SessionState.IN_PROGRESS || (!now.isBefore(next.startsAt) && now.isBefore(next.endsAt))
    val mins = Duration.between(now, next.startsAt).toMinutes()
    val countdown = when {
        live -> "در حال برگزاری"
        mins < 1 -> "همین حالا"
        mins < 60 -> "${mins.toInt().fa()} دقیقه‌ی دیگر"
        mins < 24 * 60 -> "${(mins / 60).toInt().fa()} ساعت و ${(mins % 60).toInt().fa()} دقیقه‌ی دیگر"
        else -> "${(mins / (24 * 60)).toInt().fa()} روز دیگر"
    }
    val total = (next.slot.endMin - next.slot.startMin).coerceAtLeast(1)
    val elapsed = if (live) Duration.between(next.startsAt, now).toMinutes().toFloat() / total else 0f
    Column(
        Modifier.fillMaxWidth().clip(SwShape).background(Sw.HeroBrush).clickable { onOpen(next) }.padding(16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).swBg(if (live) Sw.Positive else Sw.Accent))
            SwText(if (live) "اکنون" else "جلسه‌ی بعدی", SwType.Label, Color.White.copy(alpha = 0.7f))
        }
        SwText(next.course.title, SwType.Heading, Color.White)
        SwText("${next.title} · ${next.slot.format()} · ${next.room}", SwType.Small, Color.White.copy(alpha = 0.8f))
        if (next.topic.isNotBlank()) SwText("موضوع: ${next.topic}", SwType.Small, Color.White.copy(alpha = 0.8f))
        SwText(countdown, SwType.Title, if (live) Sw.Positive else Color.White)
        if (live) SwProgress(elapsed, color = Sw.Positive)
        SwText("برای حضور و غیاب لمس کنید", SwType.Label, Color.White.copy(alpha = 0.6f))
    }
}

@Composable
private fun AttentionCard(a: AttentionItem, onClick: () -> Unit) {
    SwCard(onClick = if (a.route != null) onClick else null) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 36.dp).swBg(a.tone.color))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(a.title, SwType.Title, maxLines = 1)
                SwText(a.detail, SwType.Small, Sw.InkMuted, maxLines = 2)
            }
            SwBadge(a.count, tone = if (a.tone == Tone.Neutral) Tone.Accent else a.tone)
        }
    }
}

@Composable
private fun FeatureCard(f: StaffFeature, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(SwShape).border(1.dp, Sw.Hairline, SwShape).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.swBg(Sw.AccentTint).padding(horizontal = 6.dp, vertical = 2.dp)) { SwText(f.code, SwType.Mono, Sw.Accent) }
        SwText(f.title, SwType.Title, maxLines = 1)
        SwText(f.blurb, SwType.Label, Sw.InkMuted, maxLines = 2)
    }
}

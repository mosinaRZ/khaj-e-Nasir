package com.example.andisheh.feature.education.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwPress
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.education.domain.model.SessionMode
import com.example.andisheh.feature.education.domain.model.SessionState
import com.example.andisheh.feature.education.domain.usecase.nextSessionAcross
import com.example.andisheh.feature.education.domain.usecase.timeline
import com.example.andisheh.feature.education.ui.state.MyClassesState
import com.example.andisheh.feature.education.ui.viewmodel.MyClassesViewModel
import java.time.LocalDateTime

/** تبِ «کلاس‌های من» (spec §۵.۴): جلسه‌ی فعلی، پیشرفت و جلسه‌ی بعدیِ هر کلاس */
@Composable
internal fun MyClassesScreen(onOpenClass: (String) -> Unit, modifier: Modifier = Modifier) {
    val vm = appViewModel { c -> MyClassesViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize()) {
        SwTopBar("کلاس‌های من", kicker = "برنامه و جلسه‌ها")
        when {
            state.isLoading -> SwSkeletonList()
            state.classes.isEmpty() -> Box(Modifier.padding(16.dp)) {
                SwEmpty("هنوز در دوره‌ای ثبت‌نام نشده است", "ثبت‌نام حضوری انجام می‌شود؛ برای ثبت‌نام با آموزشگاه تماس بگیرید.")
            }
            else -> ClassesList(state, vm::setFilter, onOpenClass)
        }
    }
}

@Composable
private fun ClassesList(state: MyClassesState, onFilter: (Int) -> Unit, onOpenClass: (String) -> Unit) {
    val hero = nextSessionAcross(state.classes, state.now)
    val visible = state.classes.filter { c ->
        if (state.filter == 0) true else {
            val t = c.timeline(state.now)
            val mode = (t.current ?: t.next)?.mode
            mode == if (state.filter == 1) SessionMode.IN_PERSON else SessionMode.ONLINE
        }
    }
    LazyColumn(contentPadding = SwTabListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "hero") { SwEnter(0) { HeroCard(hero, state.now, onOpenClass) } }
        item(key = "filter") { SwSegmented(listOf("همه", "حضوری", "آنلاین"), state.filter, onFilter) }
        if (visible.isEmpty()) {
            item(key = "empty") { SwEmpty("کلاسی با این فیلتر نیست", "فیلتر را عوض کنید.") }
        }
        itemsIndexed(visible, key = { _, c -> c.courseId }) { index, c ->
            SwEnter(index + 1) { ClassCard(c, state.now) { onOpenClass(c.courseId) } }
        }
    }
}

@Composable
private fun HeroCard(hero: Pair<ClassInfo, ClassSession>?, now: LocalDateTime, onOpen: (String) -> Unit) {
    if (hero == null) {
        SwInkCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText("جلسه‌ی پیش‌رو", SwType.Label, Color.White.copy(alpha = 0.7f))
                SwText("فعلاً جلسه‌ی برنامه‌ریزی‌شده‌ای نیست", SwType.Heading, Color.White)
            }
        }
        return
    }
    val (info, s) = hero
    val live = s.stateAt(now) == SessionState.IN_PROGRESS
    SwInkCard(onClick = { onOpen(info.courseId) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText(
                if (live) "هم‌اکنون در حال برگزاری" else "جلسه‌ی بعدی · ${countdownFa(now, s.start)} دیگر",
                SwType.Label, Color.White.copy(alpha = 0.7f),
            )
            SwText(
                if (live) "الان جلسه‌ی ${s.number.fa()} ${info.title}" else "جلسه‌ی ${s.number.fa()} ${info.title}",
                SwType.Heading, Color.White,
            )
            SwText(
                "${JalaliCalendar.weekdayShort(s.date)} · ${hmFa(s.start)} – ${hmFa(s.end)} · ${s.mode.label} · ${s.room}",
                SwType.Small, Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ClassCard(c: ClassInfo, now: LocalDateTime, onClick: () -> Unit) {
    val t = c.timeline(now)
    val upNext = t.current ?: t.next
    SwPress(onClick) {
        SwCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SwText(c.title, SwType.Title, modifier = Modifier.weight(1f), maxLines = 1)
                    SwStatus(c.statusLabel, c.statusSeverity.tone())
                }
                SwText("${c.teacherName} · ${c.room}", SwType.Small, Sw.InkMuted, maxLines = 1)
                SwText(c.scheduleLabel(), SwType.Label, Sw.InkMuted, maxLines = 1)
                SwProgressRow("پیشرفت دوره", "${t.heldCount.fa()} از ${t.liveCount.fa()} جلسه", t.progress)
                if (upNext != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SwTag(upNext.mode.label, selected = upNext.mode == SessionMode.ONLINE)
                        SwText(
                            "جلسه‌ی ${upNext.number.fa()} · ${JalaliCalendar.relative(upNext.date, now.toLocalDate())} ${hmFa(upNext.start)}",
                            SwType.Label, Sw.Ink, maxLines = 1,
                        )
                    }
                } else {
                    SwText("جلسه‌ی پیش‌رویی ندارد", SwType.Label, Sw.InkMuted)
                }
            }
        }
    }
}

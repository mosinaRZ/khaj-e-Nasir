package com.example.andisheh.feature.education.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwKeyValue
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.education.domain.usecase.timeline
import com.example.andisheh.feature.education.ui.state.ClassDetailState
import com.example.andisheh.feature.education.ui.viewmodel.ClassDetailViewModel

@Composable
internal fun ClassDetailScreen(
    courseId: String,
    onBack: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenRecordings: (String) -> Unit,
    onJoinLive: (courseId: String, sessionId: String) -> Unit,
) {
    val vm = appViewModel(key = "class-$courseId") { c -> ClassDetailViewModel(c, courseId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val info = state.info
    SwScreen(title = info?.title ?: "کلاس", kicker = info?.category, onBack = onBack) {
        when {
            state.isLoading -> SwSkeletonList()
            info == null -> Box(Modifier.padding(16.dp)) { SwEmpty("این کلاس پیدا نشد", "ممکن است دسترسی شما به این دوره برداشته شده باشد.") }
            else -> DetailContent(state, info, onOpenAttendance, onOpenRecordings, onJoinLive)
        }
    }
}

@Composable
private fun DetailContent(
    state: ClassDetailState,
    info: ClassInfo,
    onOpenAttendance: () -> Unit,
    onOpenRecordings: (String) -> Unit,
    onJoinLive: (String, String) -> Unit,
) {
    val haptic = rememberHaptic()
    var tab by rememberSaveable { mutableStateOf("upcoming") }
    val t = info.timeline(state.now)
    val joinable = joinableSession(t.current ?: t.next, state.now)
    val shown: List<ClassSession> = when (tab) {
        "past" -> t.past
        "all" -> info.sessions.sortedBy { it.start }
        else -> listOfNotNull(t.current) + t.upcoming
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = SwListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "info") {
            SwEnter(0) {
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            SwRing(t.progress, size = 88.dp, stroke = 9.dp) {
                                SwText(percentFa(t.progress), SwType.Title, maxLines = 1)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText("${t.heldCount.fa()} از ${t.liveCount.fa()} جلسه برگزار شده", SwType.Title)
                                val n = t.currentNumber
                                if (n != null) SwText("الان جلسه‌ی ${n.fa()} هستیم", SwType.Small, Sw.Accent)
                                SwText(info.statusLabel, SwType.Label, Sw.InkMuted)
                            }
                        }
                        SwText(info.description, SwType.Small, Sw.InkMuted)
                        SwKeyValue("استاد", info.teacherName)
                        if (info.monitorName != null) SwKeyValue("مبصر", info.monitorName)
                        SwKeyValue("مکان", info.room)
                        SwKeyValue("برنامه‌ی هفتگی", info.scheduleLabel())
                        SwKeyValue("مهلت ورود", "${info.graceMinutes.fa()} دقیقه (پس از آن «متأخر»)")
                    }
                }
            }
        }
        if (joinable != null) {
            item(key = "join") {
                SwEnter(1) {
                    SwCard(selected = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SwText("جلسه‌ی ${joinable.number.fa()} آنلاین است", SwType.Title)
                            SwText("ورود از ۱۵ دقیقه قبل از شروع باز است. جلسه ضبط می‌شود.", SwType.Small, Sw.InkMuted)
                            SwButton("ورود به کلاس آنلاین", { haptic(); onJoinLive(info.courseId, joinable.id) }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        item(key = "links") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwButton("حضور و غیاب", onOpenAttendance, Modifier.weight(1f), BtnKind.Secondary)
                SwButton("ضبط‌های کلاس", { onOpenRecordings(info.courseId) }, Modifier.weight(1f), BtnKind.Secondary)
            }
        }
        item(key = "tabs") {
            SwTabs(
                listOf("upcoming" to "پیش‌رو (${t.upcoming.size.fa()})", "past" to "گذشته (${t.past.size.fa()})", "all" to "همه"),
                tab,
            ) { tab = it }
        }
        if (shown.isEmpty()) {
            item(key = "none") { SwEmpty("جلسه‌ای نیست", "در این بخش جلسه‌ای ثبت نشده است.") }
        }
        items(shown, key = { it.id }) { s ->
            SwCard(selected = s.id == t.current?.id) { SessionRow(s, state.now) }
        }
    }
}

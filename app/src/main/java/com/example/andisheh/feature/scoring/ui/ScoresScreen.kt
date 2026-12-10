package com.example.andisheh.feature.scoring.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.decimalFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCompareBar
import com.example.andisheh.core.designsystem.SwCountUp
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwSparkline
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.scoring.domain.model.LeaderRow
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.model.ScoreEventInfo
import com.example.andisheh.feature.scoring.domain.model.ScoreItem
import com.example.andisheh.feature.scoring.domain.model.ScoreSource
import com.example.andisheh.feature.scoring.domain.usecase.DefaultScoringRules
import com.example.andisheh.feature.scoring.ui.state.ScoresState
import com.example.andisheh.feature.scoring.ui.viewmodel.ScoresViewModel
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.launch
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwSpace
import com.example.andisheh.core.designsystem.SwTabListPad
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.andisheh.core.designsystem.swBg

private fun signed(v: Int): String = if (v > 0) "+${v.fa()}" else if (v < 0) "−${(-v).fa()}" else v.fa()

@Composable
internal fun ScoresScreen(onBack: () -> Unit) {
    val vm = appViewModel { c -> ScoresViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("mine") }

    SwScreen("امتیاز من", kicker = "امتیاز و لیدربورد", onBack = onBack) {
        SwTabs(listOf("mine" to "امتیاز من", "board" to "لیدربورد"), tab, { tab = it })
        when {
            state.isLoading -> SwSkeletonList()
            tab == "mine" -> MineTab(state)
            else -> BoardTab(state, onScope = { vm.setScope(it) })
        }
    }
}

/* ═════════════════════════ امتیاز من ═════════════════════════ */

@Composable
private fun MineTab(state: ScoresState) {
    val ov = state.overview
    var rulesOpen by rememberSaveable { mutableStateOf(false) }
    val byDay = state.ledger.groupBy { it.at.toLocalDate() }.toList().sortedByDescending { it.first }
    val activeEvents = state.events.filter { !state.today.isBefore(it.start) && !state.today.isAfter(it.end) }
    val upcomingEvents = state.events.filter { state.today.isBefore(it.start) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = SwListPad,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (ov != null) {
            item(key = "hero") { SwEnter(0) { ScoreHero(ov.total, ov.rank, ov.population, ov.weekDelta) } }
            item(key = "compare") {
                SwEnter(1) {
                    SwCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val top = max(max(ov.total.toDouble(), ov.average), 1.0) * 1.2
                            SwCompareBar(
                                label = "امتیاز شما در برابر میانگین آموزشگاه",
                                value = (ov.total.coerceAtLeast(0) / top).toFloat(),
                                marker = (ov.average.coerceAtLeast(0.0) / top).toFloat(),
                                valueText = signed(ov.total),
                            )
                            val diff = ov.deltaFromAverage
                            val text = when {
                                abs(diff) < 0.5 -> "امتیاز شما تقریباً برابر میانگین آموزشگاه (${decimalFa(ov.average)}) است."
                                diff > 0 -> "${decimalFa(diff)} امتیاز بالاتر از میانگین آموزشگاه (${decimalFa(ov.average)})."
                                else -> "${decimalFa(-diff)} امتیاز پایین‌تر از میانگین آموزشگاه (${decimalFa(ov.average)})."
                            }
                            SwText(text, SwType.Small, if (diff >= 0) Sw.Positive else Sw.Caution)
                            if (state.trend.size >= 2) {
                                SwText("روند امتیاز شما", SwType.Label, Sw.InkMuted)
                                SwSparkline(state.trend)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwTag("${ov.positiveCount.fa()} امتیاز مثبت")
                                SwTag("${ov.negativeCount.fa()} امتیاز منفی")
                            }
                        }
                    }
                }
            }
        }
        if (activeEvents.isNotEmpty() || upcomingEvents.isNotEmpty()) {
            item(key = "events") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeEvents.forEach { e -> SwBanner(eventText(e, true), tone = Tone.Accent) }
                    upcomingEvents.forEach { e -> SwBanner(eventText(e, false), tone = Tone.Neutral) }
                }
            }
        }
        item(key = "rules") {
            SwCard(Modifier.animateContentSize()) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { rulesOpen = !rulesOpen }.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SwText("قواعد امتیازدهی خودکار", SwType.Title)
                        SwText(if (rulesOpen) "بستن" else "نمایش", SwType.Label, Sw.Accent)
                    }
                    if (rulesOpen) {
                        SwDivider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RuleLine("حضور به‌موقع (شامل مهلت ۱۵ دقیقه‌ای)", DefaultScoringRules.ON_TIME)
                            RuleLine("تأخیر (پس از مهلت ۱۵ دقیقه‌ای)", DefaultScoringRules.LATE)
                            RuleLine("غیبت غیرموجه", DefaultScoringRules.ABSENT_UNEXCUSED)
                            RuleLine("غیبت با اطلاع قبلی", DefaultScoringRules.ABSENT_EXCUSED)
                            RuleLine("تکلیف انجام‌شده", DefaultScoringRules.ASSIGNMENT_DONE)
                            RuleLine("تکلیف انجام‌نشده", DefaultScoringRules.ASSIGNMENT_NOT_DONE)
                            SwText("مقادیر پیش‌فرض‌اند و آموزشگاه می‌تواند آن‌ها را تغییر دهد. امتیاز سقف و کف ندارد.", SwType.Label, Sw.InkMuted)
                        }
                    }
                }
            }
        }
        if (byDay.isEmpty()) {
            item(key = "empty") { SwEmpty("هنوز امتیازی ثبت نشده", "با حضور و انجام تکالیف، امتیاز شما این‌جا ثبت می‌شود.") }
        } else {
            byDay.forEach { (day, list) ->
                item(key = "day-$day") { SwSectionTitle(JalaliCalendar.relative(day, state.today), JalaliCalendar.long(day)) }
                items(list, key = { it.id }) { item -> LedgerRow(item) }
            }
        }
    }
}

private fun eventText(e: ScoreEventInfo, active: Boolean): String {
    val mult = "×" + decimalFa(e.multiplier)
    val where = e.courseTitle ?: "همه‌ی دوره‌ها"
    return if (active) "رویداد فعال: ${e.title} — امتیاز مثبت $mult ($where) تا ${JalaliCalendar.short(e.end)}"
    else "رویداد پیش‌رو: ${e.title} — $mult ($where) از ${JalaliCalendar.short(e.start)}"
}

@Composable
private fun RuleLine(label: String, points: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SwText(label, SwType.Small, modifier = Modifier.weight(1f))
        SwText(signed(points), SwType.Label, if (points > 0) Sw.Positive else if (points < 0) Sw.Negative else Sw.InkMuted)
    }
}

@Composable
private fun ScoreHero(total: Int, rank: Int, population: Int, weekDelta: Int) {
    SwInkCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText("مجموع امتیاز شما", SwType.Label, Color.White.copy(alpha = 0.7f))
            SwCountUp(total, style = SwType.Display.copy(fontSize = 44.sp), color = Color.White, format = { signed(it).removePrefix("+") })
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                SwText("رتبه‌ی ${rank.fa()} از ${population.fa()}", SwType.Title, Color.White)
                SwText("۷ روز اخیر: ${signed(weekDelta)}", SwType.Label, if (weekDelta >= 0) Sw.OnHeroSoft else Color(0xFFFFB4AB))
            }
        }
    }
}

@Composable
private fun LedgerRow(item: ScoreItem) {
    val tone = when {
        item.reversed -> Sw.InkMuted
        item.delta > 0 -> Sw.Positive
        item.delta < 0 -> Sw.Negative
        else -> Sw.InkMuted
    }
    SwCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(56.dp).swBg(tone.copy(alpha = 0.10f)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                SwText(signed(item.delta), SwType.Heading, tone, maxLines = 1)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwText(
                    if (item.reversed) "${item.title} (باطل‌شده)" else item.title,
                    SwType.Title, if (item.reversed) Sw.InkMuted else Sw.Ink, maxLines = 2,
                )
                SwText(item.reason, SwType.Small, Sw.InkMuted, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwTag(if (item.source == ScoreSource.AUTO) "خودکار" else "دستی")
                    if (item.multiplier > 1.0) SwTag("ضریب ×${decimalFa(item.multiplier)}", selected = true)
                    item.courseTitle?.let { SwTag(it) }
                }
            }
        }
    }
}

/* ═════════════════════════ لیدربورد ═════════════════════════ */

@Composable
private fun BoardTab(state: ScoresState, onScope: (LeaderScope) -> Unit) {
    val haptic = rememberHaptic()
    val listState = rememberLazyListState()
    val coroutine = rememberCoroutineScope()
    val rest = state.leaders.drop(3)
    val me = state.leaders.firstOrNull { it.isMe }
    val meInTop = state.leaders.take(3).any { it.isMe }
    val meVisible by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == "row-me" } }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = SwTabListPad,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "scope") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwSegmented(
                        LeaderScope.entries.map { it.label },
                        LeaderScope.entries.indexOf(state.scope),
                        { haptic(); onScope(LeaderScope.entries[it]) },
                    )
                    SwText(
                        if (state.scope == LeaderScope.CURRENT_TERM) (state.termTitle ?: "ترم جاری") + " · نام واقعی، بدون نام مستعار"
                        else "مجموع همه‌ی ترم‌ها · نام واقعی، بدون نام مستعار",
                        SwType.Label, Sw.InkMuted,
                    )
                }
            }
            if (state.leaders.isEmpty()) {
                item(key = "empty") { SwEmpty("لیدربورد خالی است", "با ثبت امتیازها، رتبه‌بندی این‌جا نمایش داده می‌شود.") }
            } else {
                item(key = "podium") { SwEnter(0) { Podium(state.leaders.take(3)) } }
                items(rest, key = { if (it.isMe) "row-me" else "row-${it.studentId}" }) { r -> BoardRow(r) }
            }
        }
        if (me != null && !meInTop && !meVisible) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Tight).navigationBarsPadding().swBg(Sw.Hero).clickable {
                    val idx = state.leaders.indexOfFirst { it.isMe } - 3 + 2
                    coroutine.launch { listState.animateScrollToItem(idx.coerceAtLeast(0)) }
                }.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwText("رتبه‌ی شما: ${me.rank.fa()}", SwType.Title, Color.White)
                SwText("${signed(me.total)} امتیاز · برو به ردیف من", SwType.Label, Sw.OnHeroSoft)
            }
        }
    }
}

@Composable
private fun Podium(top: List<LeaderRow>) {
    // چیدمان: رتبه‌ی ۱ در وسط، ۲ و ۳ در دو طرف
    val byRank = top.sortedBy { it.rank }
    val order = listOfNotNull(byRank.getOrNull(1), byRank.getOrNull(0), byRank.getOrNull(2))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        order.forEach { r ->
            val h = when (r.rank) { 1 -> 120.dp; 2 -> 96.dp; else -> 76.dp }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText(r.name, SwType.Label, if (r.isMe) Sw.Accent else Sw.Ink, align = TextAlign.Center, maxLines = 2)
                Box(
                    Modifier.fillMaxWidth().height(h).swBg(if (r.rank == 1) Sw.Accent else if (r.isMe) Sw.AccentDeep else Sw.Hero),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SwText(r.rank.fa(), SwType.Display, if (r.rank == 1) Sw.OnAccent else Color.White, maxLines = 1)
                        SwText(signed(r.total), SwType.Label, Color.White.copy(alpha = 0.85f), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardRow(r: LeaderRow) {
    SwCard(selected = r.isMe) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(r.rank.fa(), SwType.Heading, if (r.isMe) Sw.Accent else Sw.InkMuted, Modifier.width(36.dp), maxLines = 1)
            SwText(if (r.isMe) "${r.name} (شما)" else r.name, SwType.Title, modifier = Modifier.weight(1f), maxLines = 1)
            SwText(signed(r.total), SwType.Title, if (r.total < 0) Sw.Negative else Sw.Ink, maxLines = 1)
        }
    }
}

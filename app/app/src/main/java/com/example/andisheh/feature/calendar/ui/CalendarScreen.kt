package com.example.andisheh.feature.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwListRow
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JALALI_MONTHS
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.core.model.toJalali
import com.example.andisheh.feature.calendar.domain.model.CalendarKind
import com.example.andisheh.feature.calendar.ui.viewmodel.CalendarViewModel
import com.example.andisheh.feature.comms.domain.model.DeepLink
import java.time.LocalDate
import com.example.andisheh.core.designsystem.SwShapeSm
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.swBg

private val WEEK_HEAD = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

@Composable
internal fun CalendarScreen(onOpenLink: (DeepLink) -> Unit, modifier: Modifier = Modifier) {
    val vm = appViewModel { c -> CalendarViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val todayJ = state.today.toJalali()
    var ym by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    var selectedEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    val (year, month) = ym ?: (todayJ.year to todayJ.month)
    val selected: LocalDate = selectedEpoch?.let { LocalDate.ofEpochDay(it) } ?: state.today

    Column(modifier.fillMaxSize()) {
        SwTopBar("تقویم", kicker = JalaliCalendar.long(state.today))
        if (state.isLoading) { SwSkeletonList(); return@Column }

        val byDate = remember(state.events) { state.events.groupBy { it.date } }
        val dayEvents = byDate[selected].orEmpty()

        LazyColumn(Modifier.fillMaxSize(), contentPadding = SwTabListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SwCard {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Box(Modifier.clickable { ym = JalaliCalendar.shift(year, month, -1) }.padding(8.dp)) { SwText("›", SwType.Heading) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { ym = null; selectedEpoch = null }) {
                                SwText(JalaliCalendar.monthTitle(year, month), SwType.Heading)
                                SwText("برگشت به امروز", SwType.Label, Sw.Accent)
                            }
                            Box(Modifier.clickable { ym = JalaliCalendar.shift(year, month, 1) }.padding(8.dp)) { SwText("‹", SwType.Heading) }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            WEEK_HEAD.forEach { SwText(it, SwType.Label, Sw.InkMuted, Modifier.weight(1f), align = TextAlign.Center) }
                        }
                        val blanks = JalaliCalendar.leadingBlanks(year, month)
                        val len = JalaliCalendar.monthLength(year, month)
                        val first = JalaliCalendar.firstOfMonth(year, month)
                        val cells = blanks + len
                        val rows = (cells + 6) / 7
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth()) {
                                for (c in 0 until 7) {
                                    val idx = r * 7 + c
                                    val day = idx - blanks + 1
                                    if (day < 1 || day > len) { Box(Modifier.weight(1f).aspectRatio(1f)); continue }
                                    val date = first.plusDays((day - 1).toLong())
                                    val evs = byDate[date].orEmpty()
                                    val isHoliday = evs.any { it.kind == CalendarKind.HOLIDAY } || c == 6
                                    val isSel = date == selected
                                    val isToday = date == state.today
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                                            .clip(SwShapeSm)
                                            .swBg(when { isSel -> Sw.Hero; isHoliday -> Sw.AccentTint; else -> Sw.Paper })
                                            .border(1.dp, if (isToday) Sw.Accent else Sw.Hairline, SwShapeSm)
                                            .clickable { selectedEpoch = date.toEpochDay() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            SwText(day.fa(), SwType.Small, if (isSel) Color.White else Sw.Ink)
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                evs.map { it.kind }.distinct().take(3).forEach { k ->
                                                    Box(Modifier.size(5.dp).swBg(k.severity.tone().color))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CalendarKind.entries.forEach { k ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(7.dp).swBg(k.severity.tone().color))
                            SwText(k.label, SwType.Label, Sw.InkMuted, maxLines = 1)
                        }
                    }
                }
            }
            item { SwSectionTitle(JalaliCalendar.relative(selected, state.today), trailing = if (dayEvents.isEmpty()) null else "${dayEvents.size.fa()} رویداد") }
            if (dayEvents.isEmpty()) {
                item { SwText("برای این روز رویدادی ثبت نشده است.", SwType.Body, Sw.InkMuted) }
            } else {
                items(dayEvents, key = { it.id }) { e ->
                    SwCard {
                        SwListRow(
                            e.title, subtitle = e.subtitle, meta = e.timeLabel,
                            leading = { Box(Modifier.size(10.dp).swBg(e.kind.severity.tone().color)) },
                            trailing = { SwText(e.kind.label, SwType.Label, Sw.InkMuted) },
                            chevron = e.link != null,
                            onClick = e.link?.let { l -> { onOpenLink(l) } },
                        )
                    }
                }
            }
        }
    }
}

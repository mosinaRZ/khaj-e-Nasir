package com.example.andisheh.feature.calendar.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.CalEvent
import com.example.andisheh.core.access.CalKind
import com.example.andisheh.core.access.LocalStaffNav
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.fmtHm
import com.example.andisheh.core.common.fmtJalaliLong
import com.example.andisheh.core.common.jalaliMonthLength
import com.example.andisheh.core.common.jalaliMonthName
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwAgendaRow
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwList
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberTick
import com.example.andisheh.core.designsystem.swBlock
import com.example.andisheh.core.model.Jalali
import java.time.LocalDate
import com.example.andisheh.core.designsystem.SwShapeSm
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ تقویم ═════════════════════════
 * ماه جلالی با نقطه‌ی رنگی برای هر نوع رویداد. رویدادها فقط از CalendarSource ها و فقط آنچه مجوز کاربر
 * اجازه می‌دهد می‌آید؛ فیلتر نوع رویداد و فهرست روز انتخاب‌شده (لمس برای رفتن به صفحه‌ی مربوط).
 */

private val SHORT_WEEK = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

@Composable
internal fun StaffCalendarScreen(env: StaffEnv, route: StaffRoute) {
    val nav = LocalStaffNav.current
    val tick = rememberTick()
    val today = LocalDate.now()
    val (ty, tm, _) = Jalali.fromDate(today)
    var year by remember { mutableStateOf(ty) }
    var month by remember { mutableStateOf(tm) }
    var selected by remember { mutableStateOf(today) }
    var hidden by remember { mutableStateOf(setOf<CalKind>()) }

    val first = Jalali.toDate(year, month, 1)
    val len = jalaliMonthLength(year, month)
    val last = first.plusDays((len - 1).toLong())
    val all: List<CalEvent> = env.calendarSources.flatMap { it.events(first, last, env.ctx) }
    val events = all.filter { it.kind !in hidden }
    val byDay = events.groupBy { it.date }
    val lead = Jalali.weekdayIndex(first)

    fun shift(delta: Int) {
        tick()
        var m = month + delta
        var y = year
        if (m > 12) { m = 1; y++ } else if (m < 1) { m = 12; y-- }
        month = m; year = y
        selected = Jalali.toDate(y, m, 1)
    }

    Column(Modifier.fillMaxSize()) {
        SwHeader("تقویم", "${jalaliMonthName(month)} ${year.fa()}") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwIconButton(Icons.Default.KeyboardArrowRight, "ماه قبل") { shift(-1) }
                SwIconButton(Icons.Default.KeyboardArrowLeft, "ماه بعد") { shift(1) }
            }
        }
        Box(Modifier.weight(1f)) {
            SwList {
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CalKind.values().forEach { k ->
                            val n = all.count { it.kind == k }
                            SwTag("${k.label} ${n.fa()}", selected = k !in hidden, onClick = { hidden = if (k in hidden) hidden - k else hidden + k })
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            SHORT_WEEK.forEachIndexed { i, w ->
                                SwText(w, SwType.Label, if (i == 6) Sw.Negative else Sw.InkMuted, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                        val cells = lead + len
                        val rows = (cells + 6) / 7
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0 until 7) {
                                    val idx = r * 7 + c
                                    val day = idx - lead + 1
                                    if (day < 1 || day > len) Box(Modifier.weight(1f).aspectRatio(1f))
                                    else {
                                        val d = Jalali.toDate(year, month, day)
                                        DayCell(day, byDay[d].orEmpty(), d == selected, d == today, Modifier.weight(1f)) { tick(); selected = d }
                                    }
                                }
                            }
                        }
                    }
                }
                val dayEvents = byDay[selected].orEmpty().sortedBy { it.startMin ?: Int.MAX_VALUE }
                swBlock(fmtJalaliLong(selected), "${dayEvents.size.fa()} رویداد") {
                    if (dayEvents.isEmpty()) SwEmpty("رویدادی نیست", "برای این روز چیزی برای شما برنامه‌ریزی نشده است.")
                    else dayEvents.forEach { e ->
                        SwAgendaRow(
                            time = e.startMin?.let { fmtHm(it) } ?: "—", title = e.title, subtitle = e.subtitle, tone = e.tone,
                            trailing = e.kind.label, highlight = e.date == today, onClick = e.route?.let { r -> { nav.open(r) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: Int, events: List<CalEvent>, selected: Boolean, today: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Sw.Hero else Sw.Paper, label = "dayBg")
    val hasHoliday = events.any { it.kind == CalKind.HOLIDAY }
    Column(
        modifier.aspectRatio(1f).clip(SwShapeSm).swBg(bg).border(1.dp, if (today) Sw.Accent else Sw.Hairline, SwShapeSm).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        SwText(day.fa(), SwType.Label, if (selected) androidx.compose.ui.graphics.Color.White else if (hasHoliday) Sw.Negative else Sw.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            events.map { it.kind }.distinct().take(3).forEach { k -> Box(Modifier.size(5.dp).swBg(k.tone.color)) }
        }
    }
}

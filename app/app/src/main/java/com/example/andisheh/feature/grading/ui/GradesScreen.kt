package com.example.andisheh.feature.grading.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.countdownFa
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.common.scoreFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCompareBar
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwKeyValue
import com.example.andisheh.core.designsystem.SwPress
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import com.example.andisheh.feature.grading.ui.viewmodel.GradesViewModel
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.swBg

@Composable
internal fun GradesScreen(onBack: () -> Unit, showGradesFirst: Boolean = false) {
    val vm = appViewModel { c -> GradesViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(if (showGradesFirst) "grades" else "assignments") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var openAssignment by rememberSaveable { mutableStateOf<String?>(null) }
    val haptic = rememberHaptic()

    SwScreen("تکلیف و نمرات", kicker = "پیگیری تحصیلی", onBack = onBack) {
        SwTabs(
            tabs = listOf("assignments" to "تکلیف‌ها", "grades" to "نمره‌ها"),
            selected = tab,
            onSelect = { tab = it },
        )
        if (state.isLoading) {
            SwSkeletonList()
            return@SwScreen
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = SwListPad,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tab == "assignments") {
                item(key = "filter") {
                    SwSegmented(listOf("در انتظار", "گذشته", "همه"), filter, { filter = it })
                }
                val list = state.assignments.filter {
                    val due = it.dueAt
                    when (filter) {
                        0 -> due == null || due.isAfter(state.now)
                        1 -> due != null && !due.isAfter(state.now)
                        else -> true
                    }
                }
                if (list.isEmpty()) {
                    item(key = "empty") {
                        SwEmpty("تکلیفی نیست", "تکلیف‌های جدید استاد این‌جا و در تقویم نمایش داده می‌شود.")
                    }
                } else {
                    items(list, key = { it.id }) { a ->
                        SwEnter(1) { AssignmentCard(a, state.now) { haptic(); openAssignment = a.id } }
                    }
                }
            } else {
                item(key = "hero") { SwEnter(0) { GradeHero(state) } }
                if (state.summary.byCourse.isNotEmpty()) {
                    item(key = "bycourse") {
                        Column {
                            SwSectionTitle("میانگین به‌تفکیک دوره", "خط مشکی = میانگین کلاس")
                            Spacer(Modifier.height(12.dp))
                            SwCard {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    state.summary.byCourse.forEach { s ->
                                        SwCompareBar(
                                            label = s.courseTitle,
                                            value = (s.average20 / 20.0).toFloat(),
                                            marker = s.classAverage20?.let { (it / 20.0).toFloat() },
                                            valueText = scoreFa(s.average20),
                                            color = if (s.classAverage20 != null && s.average20 < s.classAverage20) Sw.Caution else Sw.Accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.grades.isEmpty()) {
                    item(key = "empty") { SwEmpty("هنوز نمره‌ای ثبت نشده", "پس از تصحیح حضوری، استاد نمره را در برنامه ثبت می‌کند.") }
                } else {
                    state.grades.groupBy { it.courseTitle }.forEach { (course, list) ->
                        item(key = "h-$course") { SwSectionTitle(course, "${list.size.fa()} مورد") }
                        items(list, key = { it.id }) { g -> GradeRow(g) }
                    }
                }
            }
        }
    }

    val sel = state.assignments.firstOrNull { it.id == openAssignment }
    if (sel != null) AssignmentSheet(sel, state.now) { openAssignment = null }
}

@Composable
private fun GradeHero(state: com.example.andisheh.feature.grading.ui.state.GradesState) {
    val s = state.summary
    SwCard(tint = true) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SwRing(progress = ((s.average20 ?: 0.0) / 20.0).toFloat()) {
                SwText(s.average20?.let { scoreFa(it) } ?: "—", SwType.Heading)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwText("میانگین نمره‌ها (از ۲۰)", SwType.Label, Sw.InkMuted)
                SwText("${s.count.fa()} نمره‌ی ثبت‌شده", SwType.Title)
                val best = s.best
                if (best != null) SwText("بهترین: ${best.title} — ${scoreFa(best.score)} از ${scoreFa(best.maxScore)}", SwType.Small, Sw.Positive, maxLines = 2)
            }
        }
    }
}

@Composable
private fun GradeRow(g: GradeEntry) {
    SwCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwText(g.title, SwType.Title, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwTag(g.kind.label)
                    SwTag(JalaliCalendar.short(g.recordedAt.toLocalDate()))
                }
                if (g.note.isNotBlank()) SwText(g.note, SwType.Small, Sw.InkMuted, maxLines = 2)
                SwText("ثبت: ${g.recordedBy}", SwType.Label, Sw.InkMuted)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(scoreFa(g.score), SwType.Display, if (g.ratio >= 0.5f) Sw.Ink else Sw.Negative, maxLines = 1)
                SwText("از ${scoreFa(g.maxScore)}", SwType.Label, Sw.InkMuted)
            }
        }
    }
}

@Composable
private fun AssignmentCard(a: Assignment, now: LocalDateTime, onClick: () -> Unit) {
    val due = a.dueAt
    val overdue = due != null && due.isBefore(now)
    SwPress(onClick, Modifier.fillMaxWidth()) {
        SwCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwText(a.title, SwType.Title, maxLines = 2)
                        SwText(a.courseTitle, SwType.Small, Sw.InkMuted, maxLines = 1)
                    }
                    SwStatus(a.completion.label, a.completion.severity.tone())
                }
                SwDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (due != null) {
                        SwTag("مهلت: ${JalaliCalendar.short(due.toLocalDate())} ${hmFa(due)}")
                        if (!overdue) {
                            val soon = ChronoUnit.HOURS.between(now, due) <= 48
                            SwText("${countdownFa(now, due)} مانده", SwType.Label, if (soon) Sw.Caution else Sw.InkMuted)
                        } else {
                            SwText("مهلت گذشته", SwType.Label, Sw.InkMuted)
                        }
                    } else {
                        SwTag("بدون مهلت")
                    }
                    if (a.attachmentName != null) SwTag("پیوست")
                }
            }
        }
    }
}

@Composable
private fun AssignmentSheet(a: Assignment, now: LocalDateTime, onDismiss: () -> Unit) {
    SwSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SwText(a.title, SwType.Heading, maxLines = 3)
            SwText(a.courseTitle, SwType.Small, Sw.InkMuted)
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwKeyValue("وضعیت", a.completion.label, valueColor = a.completion.severity.tone().color)
                    a.sessionNumber?.let { SwKeyValue("مربوط به", "جلسه‌ی ${it.fa()}") }
                    a.dueAt?.let { SwKeyValue("مهلت", "${JalaliCalendar.long(it.toLocalDate())} · ${hmFa(it)}") }
                    SwKeyValue("تاریخ ثبت", JalaliCalendar.long(a.createdAt.toLocalDate()))
                }
            }
            SwText("شرح تکلیف", SwType.Title)
            SwText(a.details, SwType.Body, Sw.InkMuted)
            if (a.attachmentName != null) {
                SwCard(tint = true) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SwText(a.attachmentName, SwType.Small, maxLines = 1, modifier = Modifier.weight(1f))
                        SwText("${(a.attachmentSizeKb ?: 0).fa()} کیلوبایت", SwType.Label, Sw.InkMuted)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(12.dp)) {
                SwText("تحویل تکلیف در برنامه انجام نمی‌شود؛ تصحیح و نمره‌دهی حضوری است و استاد نتیجه را این‌جا ثبت می‌کند.", SwType.Small)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

package com.example.andisheh.feature.exams.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.countdownFa
import com.example.andisheh.core.common.durationFa
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.common.scoreFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwKeyValue
import com.example.andisheh.core.designsystem.SwPress
import com.example.andisheh.core.designsystem.SwScreen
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
import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.exams.domain.model.ExamStatus
import com.example.andisheh.feature.exams.domain.usecase.plannedReminders
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.feature.exams.domain.usecase.nextReminder
import com.example.andisheh.feature.exams.ui.viewmodel.ExamsViewModel
import com.example.andisheh.feature.grading.domain.model.GradeEntry
import java.time.LocalDateTime
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.swBg

@Composable
internal fun ExamsScreen(onBack: () -> Unit, initialExamId: String? = null) {
    val vm = appViewModel { c -> ExamsViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf("upcoming") }
    var selectedId by rememberSaveable { mutableStateOf(initialExamId) }
    val haptic = rememberHaptic()

    SwScreen("آزمون‌ها", kicker = "آزمون حضوری", onBack = onBack) {
        if (state.isLoading) {
            SwSkeletonList()
            return@SwScreen
        }
        val list = if (tab == "upcoming") state.upcoming else state.past
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = SwListPad,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero") {
                SwEnter(0) { NextExamHero(state.next, state.now) { id -> haptic(); selectedId = id } }
            }
            item(key = "tabs") {
                SwTabs(
                    tabs = listOf("upcoming" to "پیش‌رو (${state.upcoming.size.fa()})", "past" to "گذشته (${state.past.size.fa()})"),
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
            if (list.isEmpty()) {
                item(key = "empty") {
                    SwEmpty(
                        if (tab == "upcoming") "آزمونی در پیش نیست" else "آزمون گذشته‌ای ثبت نشده",
                        "با تعریف آزمون جدید توسط استاد، این‌جا و در تقویم نمایش داده می‌شود.",
                    )
                }
            } else {
                items(list, key = { it.id }) { e ->
                    SwEnter(1) {
                        ExamCard(e, state.now, state.gradeByExam[e.id]) { haptic(); selectedId = e.id }
                    }
                }
            }
        }
    }

    val selected = (state.upcoming + state.past).firstOrNull { it.id == selectedId }
    if (selected != null) {
        ExamSheet(selected, state.now, state.gradeByExam[selected.id]) { selectedId = null }
    }
}

@Composable
private fun NextExamHero(next: ExamEvent?, now: LocalDateTime, onOpen: (String) -> Unit) {
    if (next == null) {
        SwEmpty("آزمون پیش‌رویی ندارید", "هر زمان آزمونی برای دوره‌های شما ثبت شود، شمارش معکوس آن این‌جا می‌آید.")
        return
    }
    SwInkCard(onClick = { onOpen(next.id) }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText("آزمون بعدی", SwType.Label, Color.White.copy(alpha = 0.7f))
            SwText(next.title, SwType.Heading, Color.White, maxLines = 2)
            SwText(
                "${JalaliCalendar.weekdayShort(next.startsAt.toLocalDate())} · ساعت ${hmFa(next.startsAt)}",
                SwType.Small, Color.White.copy(alpha = 0.85f),
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText(countdownFa(now, next.startsAt), SwType.Display, Color.White, maxLines = 1)
                SwText("مانده", SwType.Label, Color.White.copy(alpha = 0.7f), Modifier.padding(bottom = 6.dp))
            }
            val r = next.nextReminder(now)
            if (r != null) {
                SwText(
                    "یادآوری بعدی: ${countdownFa(now, r.at)} دیگر" + if (r.rule.sms) " (پیامک)" else "",
                    SwType.Label, Sw.OnHeroSoft,
                )
            }
        }
    }
}

@Composable
private fun ExamCard(e: ExamEvent, now: LocalDateTime, grade: GradeEntry?, onClick: () -> Unit) {
    SwPress(onClick, Modifier.fillMaxWidth()) {
        SwCard(selected = e.status == ExamStatus.RESCHEDULED) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwText(e.title, SwType.Title, maxLines = 2)
                        SwText(e.courseTitle, SwType.Small, Sw.InkMuted, maxLines = 1)
                    }
                    SwStatus(e.status.label, e.status.severity.tone())
                }
                SwDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwTag(JalaliCalendar.weekdayShort(e.startsAt.toLocalDate()))
                    SwTag("${hmFa(e.startsAt)} – ${hmFa(e.endsAt)}")
                    SwTag(e.room)
                }
                if (e.endsAt.isAfter(now) && e.status != ExamStatus.CANCELLED) {
                    SwText("${countdownFa(now, e.startsAt)} تا شروع", SwType.Label, Sw.Accent)
                }
                if (grade != null) {
                    SwText("نمره: ${scoreFa(grade.score)} از ${scoreFa(grade.maxScore)}", SwType.Label, Sw.Positive)
                }
            }
        }
    }
}

@Composable
private fun ExamSheet(e: ExamEvent, now: LocalDateTime, grade: GradeEntry?, onDismiss: () -> Unit) {
    SwSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    SwText(e.title, SwType.Heading, maxLines = 2)
                    SwText(e.courseTitle, SwType.Small, Sw.InkMuted)
                }
                SwStatus(e.status.label, e.status.severity.tone())
            }
            if (e.rescheduledFrom != null) {
                Box(Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(12.dp)) {
                    SwText(
                        "زمان آزمون تغییر کرده است؛ زمان قبلی: ${JalaliCalendar.short(e.rescheduledFrom.toLocalDate())} ساعت ${hmFa(e.rescheduledFrom)}",
                        SwType.Small,
                    )
                }
            }
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwKeyValue("تاریخ", JalaliCalendar.long(e.startsAt.toLocalDate()))
                    SwKeyValue("ساعت", "${hmFa(e.startsAt)} – ${hmFa(e.endsAt)}")
                    SwKeyValue("مدت", durationFa(e.durationMin))
                    SwKeyValue("مکان", e.room)
                    if (grade != null) SwKeyValue("نمره", "${scoreFa(grade.score)} از ${scoreFa(grade.maxScore)}", valueColor = Sw.Positive)
                }
            }
            if (e.topics.isNotEmpty()) {
                SwText("مباحث آزمون", SwType.Title)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    e.topics.forEach { SwText("• $it", SwType.Body) }
                }
            }
            if (e.notes.isNotBlank()) {
                SwText("توضیحات", SwType.Title)
                SwText(e.notes, SwType.Body, Sw.InkMuted)
            }
            if (e.status != ExamStatus.CANCELLED && e.status != ExamStatus.DONE) {
                SwText("برنامه‌ی یادآوری", SwType.Title)
                val planned = e.plannedReminders(now)
                val nextAt = e.nextReminder(now)?.at
                SwCard {
                    planned.forEachIndexed { i, p ->
                        if (i > 0) SwDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText("${p.rule.hoursBefore.fa()} ساعت قبل", SwType.Title)
                                SwText(
                                    "${JalaliCalendar.short(p.at.toLocalDate())} · ${hmFa(p.at)} · " +
                                        if (p.rule.sms) "درون‌برنامه + پیامک" else "درون‌برنامه",
                                    SwType.Label, Sw.InkMuted,
                                )
                            }
                            when {
                                p.passed -> SwStatus("ارسال شد", com.example.andisheh.core.designsystem.Tone.Positive)
                                p.at == nextAt -> SwStatus("بعدی", com.example.andisheh.core.designsystem.Tone.Accent)
                                else -> SwStatus("در انتظار", com.example.andisheh.core.designsystem.Tone.Neutral)
                            }
                        }
                    }
                }
                SwText("پیامک یادآوری برای دانشجو و والد ارسال می‌شود (شماره‌های تکراری فقط یک پیامک می‌گیرند).", SwType.Label, Sw.InkMuted)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

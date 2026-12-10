package com.example.andisheh.feature.attendance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.agoFa
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCountUp
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeatGrid
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.attendance.domain.model.AbsenceNotice
import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.AttendanceStatus
import com.example.andisheh.feature.attendance.domain.model.NoticeableSession
import com.example.andisheh.feature.attendance.domain.usecase.DEFAULT_GRACE_MINUTES
import com.example.andisheh.feature.attendance.domain.usecase.summarize
import com.example.andisheh.feature.attendance.ui.state.AttendanceState
import com.example.andisheh.feature.attendance.ui.viewmodel.AttendanceViewModel
import java.time.LocalDateTime
import com.example.andisheh.core.designsystem.swBg

private val WHITE_DIM = Color.White.copy(alpha = 0.7f)

@Composable
internal fun AttendanceScreen(onBack: () -> Unit, initialCourseId: String? = null) {
    val vm = appViewModel { c -> AttendanceViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val haptic = rememberHaptic()
    var course by rememberSaveable { mutableStateOf(initialCourseId) }
    var sheet by rememberSaveable { mutableStateOf(false) }

    SwScreen(
        title = "حضور و غیاب",
        kicker = state.studentName.ifBlank { null },
        onBack = onBack,
    ) {
        if (state.isLoading) {
            SwSkeletonList()
        } else {
            AttendanceContent(
                state = state,
                course = course,
                onCourse = { course = it },
                onNotice = { haptic(); sheet = true },
                onCancel = { id ->
                    vm.cancelNotice(id) { err -> toast(err ?: "اطلاع غیبت لغو شد") }
                },
            )
        }
    }
    if (sheet) {
        NoticeSheet(
            options = state.noticeable,
            onDismiss = { sheet = false },
            onSubmit = { sessionId, reason, onError ->
                vm.submitNotice(sessionId, reason) { err ->
                    if (err == null) {
                        toast("اطلاع غیبت ثبت شد؛ استاد و مبصر آن را می‌بینند")
                        sheet = false
                    } else onError(err)
                }
            },
        )
    }
}

private fun statusColor(r: AttendanceRecord): Color = when {
    r.status == AttendanceStatus.PRESENT -> Sw.Positive
    r.status == AttendanceStatus.LATE -> Sw.Caution
    r.excused -> Sw.InkMuted
    else -> Sw.Negative
}

@Composable
private fun AttendanceContent(
    state: AttendanceState,
    course: String?,
    onCourse: (String?) -> Unit,
    onNotice: () -> Unit,
    onCancel: (String) -> Unit,
) {
    val courses = state.records.map { it.courseId to it.courseTitle }.distinct()
    val records = if (course == null) state.records else state.records.filter { it.courseId == course }
    val notices = if (course == null) state.notices else state.notices.filter { it.courseId == course }
    val summary = summarize(records)
    val now = remember(state) { LocalDateTime.now() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = SwListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.readOnly) {
            item(key = "ro") { SwBanner("ورود به‌جای کاربر — فقط‌خواندنی", tone = Tone.Negative) }
        }
        item(key = "hero") {
            SwEnter(0) {
                SwInkCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            SwRing(summary.rate, size = 96.dp, stroke = 10.dp, track = Color.White.copy(alpha = 0.15f)) {
                                SwText(percentFa(summary.rate), SwType.Heading, Color.White, maxLines = 1)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SwText("نرخ حضور", SwType.Label, WHITE_DIM)
                                SwText("${summary.attended.fa()} از ${summary.recorded.fa()} جلسه", SwType.Title, Color.White)
                                SwText("${summary.streak.fa()} حضور به‌موقع متوالی", SwType.Label, WHITE_DIM)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            CountCell(summary.present, "حاضر")
                            CountCell(summary.late, "متأخر")
                            CountCell(summary.unexcusedAbsent, "غیبت غیرموجه")
                            CountCell(summary.excused, "با اطلاع")
                        }
                    }
                }
            }
        }
        if (courses.size > 1) {
            item(key = "filter") {
                SwTagRow {
                    SwTag("همه", selected = course == null, onClick = { onCourse(null) })
                    courses.forEach { (id, title) -> SwTag(title, selected = course == id, onClick = { onCourse(id) }) }
                }
            }
        }
        item(key = "rule") {
            SwBanner(
                "تا ${DEFAULT_GRACE_MINUTES.fa()} دقیقه پس از شروع جلسه «حاضر» حساب می‌شود؛ دیرتر از آن «متأخر» است. دقیقه‌ی تأخیر همیشه از لحظه‌ی شروع جلسه شمرده می‌شود. ثبت حضور و غیاب دستی و توسط استاد یا مبصر است.",
                tone = Tone.Accent,
            )
        }
        if (records.isNotEmpty()) {
            item(key = "heat") {
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwText("نقشه‌ی جلسه‌ها (قدیمی‌ترین از راست)", SwType.Label, Sw.InkMuted)
                        SwHeatGrid(records.sortedBy { it.date }.map { statusColor(it) }, columns = 12, cell = 18.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Legend(Sw.Positive, "حاضر")
                            Legend(Sw.Caution, "متأخر")
                            Legend(Sw.InkMuted, "با اطلاع")
                            Legend(Sw.Negative, "غایب")
                        }
                    }
                }
            }
        }
        item(key = "nt") {
            Column {
                SwSectionTitle("اطلاع غیبت", "${notices.size.fa()} مورد")
                Box(Modifier.padding(top = 12.dp)) {
                    SwButton(
                        "اطلاع غیبت برای جلسه‌ی آینده", onNotice, Modifier.fillMaxWidth(),
                        kind = BtnKind.Secondary, enabled = !state.readOnly && state.noticeable.any { !it.alreadyNotified },
                    )
                }
            }
        }
        if (notices.isEmpty()) {
            item(key = "nt-empty") { SwEmpty("اطلاع غیبتی ثبت نشده", "اگر در جلسه‌ای غایب خواهید بود، از قبل اطلاع دهید تا امتیاز منفی نگیرید.") }
        }
        items(notices, key = { it.id }) { n -> NoticeCard(n, now, !state.readOnly, onCancel) }
        item(key = "hist") { SwSectionTitle("سابقه‌ی حضور", "${records.size.fa()} جلسه") }
        if (records.isEmpty()) {
            item(key = "hist-empty") { SwEmpty("هنوز حضور و غیابی ثبت نشده", "پس از برگزاری جلسه‌ها اینجا نمایش داده می‌شود.") }
        }
        items(records, key = { it.id }) { r -> RecordRow(r) }
    }
}

@Composable
private fun CountCell(value: Int, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SwCountUp(value, style = SwType.Heading, color = Color.White)
        SwText(label, SwType.Label, WHITE_DIM, maxLines = 1)
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).swBg(color))
        SwText(label, SwType.Label, Sw.InkMuted, maxLines = 1)
    }
}

@Composable
private fun RecordRow(r: AttendanceRecord) {
    val detail = when {
        r.status == AttendanceStatus.ABSENT && r.excused -> "غیبت با اطلاع قبلی"
        r.status == AttendanceStatus.ABSENT -> "بدون اطلاع قبلی"
        r.lateMinutes > DEFAULT_GRACE_MINUTES -> "${r.lateMinutes.fa()} دقیقه تأخیر"
        r.lateMinutes > 0 -> "ورود در مهلت (${r.lateMinutes.fa()} دقیقه پس از شروع)"
        else -> "ورود به‌موقع"
    }
    SwCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).swBg(statusColor(r)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText("جلسه‌ی ${r.sessionNumber.fa()} · ${r.courseTitle}", SwType.Title, maxLines = 1)
                SwText("${JalaliCalendar.weekdayShort(r.date)} · $detail", SwType.Small, Sw.InkMuted, maxLines = 2)
                SwText("ثبت: ${r.recordedBy}", SwType.Label, Sw.InkMuted, maxLines = 1)
            }
            SwStatus(r.status.label, r.status.severity.tone())
        }
    }
}

@Composable
private fun NoticeCard(n: AbsenceNotice, now: LocalDateTime, canEdit: Boolean, onCancel: (String) -> Unit) {
    val future = n.sessionStart.isAfter(now)
    SwCard(tint = future) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SwText("جلسه‌ی ${n.sessionNumber.fa()} · ${n.courseTitle}", SwType.Title, modifier = Modifier.weight(1f), maxLines = 1)
                SwStatus(if (future) "در انتظار جلسه" else "ثبت‌شده", if (future) Tone.Accent else Tone.Neutral)
            }
            SwText("${JalaliCalendar.weekdayShort(n.sessionStart.toLocalDate())} · ${hmFa(n.sessionStart)}", SwType.Small, Sw.InkMuted)
            SwText("دلیل: ${n.reason}", SwType.Small)
            SwText("ثبت توسط ${n.createdBy} · ${agoFa(n.createdAt, now)}", SwType.Label, Sw.InkMuted)
            if (future && canEdit && !n.id.startsWith("an-auto")) {
                SwButton("لغو اطلاع", { onCancel(n.id) }, kind = BtnKind.Danger)
            }
        }
    }
}

@Composable
private fun NoticeSheet(
    options: List<NoticeableSession>,
    onDismiss: () -> Unit,
    onSubmit: (sessionId: String, reason: String, onError: (String) -> Unit) -> Unit,
) {
    val available = options.filter { !it.alreadyNotified }
    var selected by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    SwSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SwText("اطلاع غیبت", SwType.Heading)
            SwText("«فلان جلسه غایب خواهم بود» — برای استاد و مبصر نمایش داده می‌شود و غیبت با اطلاع، امتیاز منفی ندارد.", SwType.Small, Sw.InkMuted)
            if (available.isEmpty()) {
                SwEmpty("جلسه‌ی قابل‌اعلامی نیست", "برای همه‌ی جلسه‌های پیش‌رو قبلاً اطلاع داده شده است.")
            } else {
                available.forEach { o ->
                    SwCard(selected = selected == o.sessionId, onClick = { selected = o.sessionId; error = null }) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText("جلسه‌ی ${o.number.fa()} · ${o.courseTitle}", SwType.Title, maxLines = 1)
                            SwText("${JalaliCalendar.weekdayShort(o.start.toLocalDate())} · ${hmFa(o.start)}", SwType.Small, Sw.InkMuted)
                        }
                    }
                }
                SwField("دلیل غیبت", reason, { reason = it; error = null }, placeholder = "مثلاً: مسافرت خانوادگی", error = error)
                SwButton(
                    "ثبت اطلاع غیبت",
                    {
                        val id = selected
                        if (id == null) error = "یک جلسه را انتخاب کنید" else onSubmit(id, reason) { msg -> error = msg }
                    },
                    Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.size(24.dp))
        }
    }
}

package com.example.andisheh.feature.recordings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.durationFa
import com.example.andisheh.core.common.sizeMbFa
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwProgress
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.recordings.domain.model.RecordingItem
import com.example.andisheh.feature.recordings.domain.model.RecordingState
import com.example.andisheh.feature.recordings.domain.usecase.daysUntilPurge
import com.example.andisheh.feature.recordings.domain.usecase.purgeWarning
import com.example.andisheh.feature.recordings.ui.viewmodel.RecordingsViewModel

/** آرشیو ضبط کلاس‌های آنلاین (spec §۵.۶) */
@Composable
internal fun RecordingsScreen(onBack: () -> Unit, courseId: String? = null) {
    val vm = appViewModel { c -> RecordingsViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val haptic = rememberHaptic()
    val items = state.items.filter { courseId == null || it.courseId == courseId }
    val grouped = items.groupBy { it.courseTitle }

    SwScreen("ضبط کلاس‌ها", kicker = "کلاس آنلاین", onBack = onBack) {
        when {
            state.isLoading -> SwSkeletonList(3)
            items.isEmpty() -> Column(Modifier.padding(16.dp)) {
                SwEmpty("ضبطی وجود ندارد", "پس از برگزاری جلسه‌های آنلاین، ضبط آن‌ها این‌جا قرار می‌گیرد.")
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = SwListPad,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SwBanner(
                        "ضبط‌ها تا ۷ روز پس از آخرین جلسه‌ی دوره نگهداری می‌شوند؛ سپس فقط فایل ضبط پاک می‌شود و جلسه‌ها و حضور و غیاب می‌مانند.",
                        tone = Tone.Accent,
                    )
                }
                grouped.forEach { (course, list) ->
                    item(key = "h-$course") { SwSectionTitle(course, "${list.size.fa()} ضبط") }
                    items(list, key = { it.id }) { r ->
                        SwEnter(0) {
                            RecordingCard(
                                r = r,
                                today = state.today,
                                progress = state.progress[r.id],
                                onPlay = { haptic(); toast("پخش‌کننده در فاز ۲ فعال می‌شود") },
                                onDownload = { haptic(); vm.download(r.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingCard(
    r: RecordingItem,
    today: java.time.LocalDate,
    progress: Float?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    val purged = r.state == RecordingState.PURGED
    SwCard(tint = purged) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SwText("جلسه‌ی ${r.sessionNumber.fa()}  ·  ${JalaliCalendar.short(r.sessionDate)}", SwType.Title)
                SwStatus(r.state.label, r.state.severity.tone())
            }
            if (!r.topic.isNullOrBlank()) SwText(r.topic, SwType.Small, Sw.InkMuted, maxLines = 2)
            SwText("${durationFa(r.durationMin)}  ·  ${sizeMbFa(r.sizeMb)}", SwType.Label, Sw.InkMuted)
            if (r.purgeWarning(today)) {
                val d = r.daysUntilPurge(today) ?: 0L
                SwBanner(
                    if (d <= 0L) "فایل این ضبط امروز پاک می‌شود؛ در صورت نیاز همین حالا دانلود کنید."
                    else "فایل این ضبط ${d.toInt().fa()} روز دیگر پاک می‌شود.",
                    tone = Tone.Caution,
                )
            }
            if (purged) {
                SwText("فایل این ضبط طبق قانون نگهداری پاک شده است.", SwType.Small, Sw.InkMuted)
            } else if (progress != null) {
                SwProgress(progress)
                SwText("در حال دانلود… ${(progress * 100).toInt().fa()}٪", SwType.Label, Sw.Accent)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SwButton("پخش", onPlay, Modifier.weight(1f), enabled = r.state == RecordingState.AVAILABLE)
                    SwButton(
                        if (r.downloaded) "دانلود شده" else "دانلود",
                        onDownload, Modifier.weight(1f), BtnKind.Secondary,
                        enabled = r.state == RecordingState.AVAILABLE && !r.downloaded,
                    )
                }
            }
        }
    }
}

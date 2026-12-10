package com.example.andisheh.feature.education.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.education.domain.model.SessionMode
import com.example.andisheh.feature.education.domain.model.SessionState
import java.time.LocalDateTime
import com.example.andisheh.core.designsystem.swBg

/** «شنبه، دوشنبه · ۱۶:۰۰ – ۱۷:۳۰» */
internal fun ClassInfo.scheduleLabel(): String = weekdays.joinToString("، ") { WEEK[it] } + " · " + timeLabel

/** پنجره‌ی ورود به کلاس آنلاین: ۱۵ دقیقه قبل از شروع تا پایان جلسه */
internal fun joinableSession(session: ClassSession?, now: LocalDateTime): ClassSession? =
    session?.takeIf {
        it.mode == SessionMode.ONLINE && !now.isBefore(it.start.minusMinutes(15)) && now.isBefore(it.end) &&
            (it.state == SessionState.PLANNED)
    }

@Composable
internal fun SessionRow(s: ClassSession, now: LocalDateTime, modifier: Modifier = Modifier) {
    val state = s.stateAt(now)
    val live = state == SessionState.IN_PROGRESS
    Row(
        modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(36.dp).swBg(if (live) Sw.Accent else Sw.AccentTint), contentAlignment = Alignment.Center) {
            SwText(s.number.fa(), SwType.Title, if (live) Sw.OnAccent else Sw.Ink, maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SwText("${JalaliCalendar.weekdayShort(s.date)} · ${hmFa(s.start)} – ${hmFa(s.end)}", SwType.Title, maxLines = 2)
            if (s.topic != null) SwText(s.topic, SwType.Small, Sw.InkMuted, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SwTag(s.mode.label, selected = s.mode == SessionMode.ONLINE)
                SwStatus(state.label, state.severity.tone())
                if (s.makeup) SwTag("جبرانی")
            }
            if (s.note.isNotBlank()) SwText(s.note, SwType.Label, Sw.Caution)
        }
    }
}

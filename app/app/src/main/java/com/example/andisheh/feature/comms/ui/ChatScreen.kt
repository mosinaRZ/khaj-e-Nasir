package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.comms.domain.model.ChatBubble
import com.example.andisheh.feature.comms.ui.viewmodel.ChatViewModel
import java.time.LocalDate
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.swBg

/** گفتگو با استاد/مدیر (spec §۵.۷) */
@Composable
internal fun ChatScreen(threadId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "chat-$threadId") { c -> ChatViewModel(c, threadId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val haptic = rememberHaptic()
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.size - 1)
    }

    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
        SwTopBar(state.title.ifBlank { "گفتگو" }, kicker = state.subtitle.ifBlank { null }, onBack = onBack)
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth()) {
                SwBanner("مدیریت آموزشگاه ممکن است گفتگوها را برای رسیدگی بررسی کند.", tone = com.example.andisheh.core.designsystem.Tone.Neutral)
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.messages, key = { _, m -> m.id }) { index, m ->
                        val day: LocalDate = m.at.toLocalDate()
                        if (index == 0 || state.messages[index - 1].at.toLocalDate() != day) {
                            SwText(JalaliCalendar.relative(day, state.now.toLocalDate()), SwType.Label, Sw.InkMuted, Modifier.fillMaxWidth().padding(vertical = 6.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        Bubble(m)
                    }
                }
            }
        }
        if (state.readOnly) {
            SwBanner("ورود به‌جای کاربر — فقط‌خواندنی")
        } else {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                SwField("", text, { if (it.length <= 1000) text = it }, Modifier.weight(1f), placeholder = "پیام…", singleLine = false)
                SwIconButton(Icons.AutoMirrored.Filled.Send, "ارسال") {
                    haptic()
                    val t = text
                    vm.send(t) { err -> if (err != null) toast(err) else text = "" }
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatBubble) {
    val align = if (m.mine) Alignment.End else Alignment.Start
    Column(Modifier.fillMaxWidth(), horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (!m.mine) SwText("${m.senderName}  ·  ${m.senderRole}", SwType.Label, Sw.InkMuted)
        if (m.onBehalfOf != null) SwText("از طرف ${m.onBehalfOf}", SwType.Label, Sw.Accent)
        Box(
            Modifier.widthIn(max = 280.dp)
                .clip(SwShape)
                .swBg(if (m.mine) Sw.Hero else Sw.Paper)
                .border(1.dp, if (m.mine) Sw.Hero else Sw.Hairline, SwShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) { SwText(m.text, SwType.Body, if (m.mine) Color.White else Sw.Ink) }
        SwText(hmFa(m.at), SwType.Label, Sw.InkMuted)
    }
}

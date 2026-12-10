package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.agoFa
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwAvatar
import com.example.andisheh.core.designsystem.SwBadge
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwFab
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwListRow
import com.example.andisheh.core.designsystem.SwPress
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabBottomPad
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.comms.domain.model.AnnouncementItem
import com.example.andisheh.feature.comms.domain.model.ThreadKind
import com.example.andisheh.feature.comms.domain.model.ThreadSummary
import com.example.andisheh.feature.comms.ui.viewmodel.MessagesViewModel

/** تب «پیام‌ها»: گفتگوها و اطلاعیه‌ها */
@Composable
internal fun MessagesScreen(
    onOpenThread: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = appViewModel { c -> MessagesViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val haptic = rememberHaptic()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SwTopBar("پیام‌ها", kicker = "گفتگو و اطلاعیه") {
                Box {
                    SwIconButton(Icons.Default.Notifications, "اعلان‌ها", onOpenNotifications)
                    SwBadge(state.unreadNotifications, Modifier.align(Alignment.TopEnd))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                SwSegmented(
                    listOf(
                        if (state.unreadThreads > 0) "گفتگوها (${state.unreadThreads.fa()})" else "گفتگوها",
                        if (state.unreadAnnouncements > 0) "اطلاعیه‌ها (${state.unreadAnnouncements.fa()})" else "اطلاعیه‌ها",
                    ),
                    tab,
                ) { tab = it }
            }
            when {
                state.isLoading -> SwSkeletonList(4)
                tab == 0 -> ThreadList(state.threads, state.now, onOpenThread)
                else -> AnnouncementList(state.announcements) { vm.markAnnouncementRead(it) }
            }
        }
        if (tab == 0 && !state.readOnly) {
            SwFab(
                "گفتگوی جدید", Icons.Default.Add, { haptic(); picker = true },
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = SwTabBottomPad - 8.dp),
            )
        }
    }

    if (picker) {
        SwSheet(onDismiss = { picker = false }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText("گفتگو با چه کسی؟", SwType.Heading)
                SwText("فقط با استاد و مدیر آموزشگاه می‌توان گفتگو کرد.", SwType.Small, Sw.InkMuted)
                if (state.contacts.isEmpty()) SwEmpty("مخاطبی پیدا نشد", "برای شما استاد یا مدیری تعریف نشده است.")
                state.contacts.forEach { c ->
                    SwCard(onClick = {
                        picker = false
                        vm.startChat(c.id, onReady = { onOpenThread(it) }, onError = { m -> toast(m) })
                    }) {
                        SwListRow(
                            c.name, subtitle = c.roleLabel,
                            meta = c.courseTitles.joinToString("، ").ifBlank { null },
                            leading = { SwAvatar(c.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadList(threads: List<ThreadSummary>, now: java.time.LocalDateTime, onOpen: (String) -> Unit) {
    if (threads.isEmpty()) {
        Column(Modifier.padding(16.dp)) {
            SwEmpty("هنوز گفتگویی ندارید", "با دکمه‌ی «گفتگوی جدید» با استاد یا مدیر پیام‌رسانی کنید.")
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = SwTabBottomPad + 56.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(threads, key = { it.id }) { t ->
            SwEnter(0) {
                SwPress({ onOpen(t.id) }) {
                    SwCard(selected = t.unread > 0) {
                        SwListRow(
                            t.title,
                            subtitle = t.lastText ?: "بدون پیام",
                            meta = (if (t.kind == ThreadKind.COURSE) "گروه دوره" else t.subtitle) + (t.lastAt?.let { "  ·  " + agoFa(it, now) } ?: ""),
                            leading = { SwAvatar(t.title, accent = t.kind == ThreadKind.COURSE) },
                            trailing = { SwBadge(t.unread) },
                            chevron = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementList(items: List<AnnouncementItem>, onRead: (String) -> Unit) {
    if (items.isEmpty()) {
        Column(Modifier.padding(16.dp)) { SwEmpty("اطلاعیه‌ای نیست", "اطلاعیه‌های آموزشگاه این‌جا نمایش داده می‌شود.") }
        return
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = SwTabBottomPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items, key = { it.id }) { a ->
            val expanded = open == a.id
            SwEnter(0) {
                SwCard(selected = !a.read, onClick = {
                    open = if (expanded) null else a.id
                    if (!a.read) onRead(a.id)
                }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SwStatus(a.priority.label + if (a.pinned) " · سنجاق‌شده" else "", a.priority.severity.tone())
                            a.publishedAt?.let { SwText(JalaliCalendar.short(it.toLocalDate()), SwType.Label, Sw.InkMuted) }
                        }
                        SwText(a.title, SwType.Title)
                        if (expanded) {
                            SwDivider()
                            SwText(a.body, SwType.Body)
                            a.expiresOn?.let { SwText("تا ${JalaliCalendar.long(it)}", SwType.Label, Sw.InkMuted) }
                        } else {
                            SwText(a.body, SwType.Small, Sw.InkMuted, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.agoFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.feature.comms.domain.model.DeepLink
import com.example.andisheh.feature.comms.domain.model.InAppNotification
import com.example.andisheh.feature.comms.ui.viewmodel.NotificationsViewModel
import java.time.LocalDateTime
import com.example.andisheh.core.designsystem.swBg

/** فقط چند آیتم اول با انیمیشن ورود ظاهر می‌شوند تا با اسکرول، لیست دوباره نپرد */
private const val ANIMATED_ITEMS = 6

/** صندوق اعلان‌های درون‌برنامه‌ای */
@Composable
internal fun NotificationsScreen(onBack: () -> Unit, onOpenLink: (DeepLink) -> Unit) {
    val vm = appViewModel { c -> NotificationsViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()

    SwScreen(
        "اعلان‌ها",
        kicker = if (state.unread > 0) "${state.unread.fa()} نخوانده" else "همه خوانده شده",
        onBack = onBack,
        actions = {
            if (state.unread > 0) {
                // ناحیه‌ی لمس حداقل ۴۸dp؛ کلیک روی ظرف بیرونی است تا کل ناحیه فعال باشد
                Box(
                    Modifier
                        .clickable(role = Role.Button, onClick = vm::markAllRead)
                        .minimumInteractiveComponentSize(),
                    contentAlignment = Alignment.Center,
                ) { SwTag("خواندن همه") }
            }
        },
    ) {
        when {
            state.isLoading -> SwSkeletonList(4)

            state.items.isEmpty() -> Column(Modifier.padding(16.dp)) {
                SwEmpty("اعلانی ندارید", "اعلان‌های جلسه، آزمون و نمره این‌جا می‌آید.")
            }

            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = SwListPad,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(state.items, key = { _, n -> n.id }) { index, n ->
                    val open = {
                        if (!n.read) vm.markRead(n.id)
                        n.link?.let(onOpenLink)
                        Unit
                    }
                    if (index < ANIMATED_ITEMS) {
                        SwEnter(index) { NotificationCard(n, state.now, open) }
                    } else {
                        NotificationCard(n, state.now, open)
                    }
                }
            }
        }
    }
}

/** کارت یک اعلان؛ وضعیت خوانده/نخوانده علاوه بر رنگ، برای TalkBack هم اعلام می‌شود */
@Composable
private fun NotificationCard(n: InAppNotification, now: LocalDateTime, onClick: () -> Unit) {
    SwCard(selected = !n.read, onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .semantics(mergeDescendants = true) {
                    stateDescription = if (n.read) "خوانده‌شده" else "نخوانده"
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.padding(top = 6.dp).size(8.dp).swBg(if (n.read) Sw.Hairline else Sw.Accent))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SwTag(n.kind.label)
                    SwText(agoFa(n.at, now), SwType.Label, Sw.InkMuted)
                }
                SwText(n.title, SwType.Title)
                SwText(n.body, SwType.Small, Sw.InkMuted, maxLines = 3)
            }
        }
    }
}

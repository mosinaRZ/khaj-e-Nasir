package com.example.andisheh.feature.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.LocalStaffNav
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwList
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.feature.security.model.agoLabel
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ اعلان‌ها ═════════════════════════
 * اعلان‌های درون‌برنامه‌ای که فقط به مجوزهای کاربر مربوط‌اند؛ لمس یک اعلان آن را «خوانده» می‌کند و به صفحه‌ی مربوط می‌رود.
 */

@Composable
internal fun InboxScreen(env: StaffEnv, route: StaffRoute) {
    val nav = LocalStaffNav.current
    val items = env.inbox.mine(env.ctx)
    val unread = env.inbox.unreadCount(env.ctx)
    Column(Modifier.fillMaxSize()) {
        SwHeader("صندوق", "اعلان‌ها") {
            if (unread > 0) SwButton("خواندن همه", { env.inbox.markAllRead(env.ctx) }, kind = BtnKind.Secondary)
        }
        Box(Modifier.weight(1f)) {
            SwList {
                if (items.isEmpty()) item { SwEmpty("اعلانی نیست", "اعلان‌های مربوط به نقش شما اینجا نمایش داده می‌شود.") }
                else item { SwText("${unread.fa()} خوانده‌نشده از ${items.size.fa()}", SwType.Small, Sw.InkMuted) }
                items.forEach { n ->
                    item(key = n.id) {
                        SwCard(selected = !n.read, onClick = { env.inbox.markRead(n.id); n.route?.let { nav.open(it) } }) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.padding(top = 6.dp).size(8.dp).swBg(if (n.read) Sw.Hairline else n.tone.color))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    SwText(n.title, SwType.Title)
                                    SwText(n.body, SwType.Small, Sw.InkMuted)
                                    SwText(agoLabel(n.at), SwType.Label, Sw.InkMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

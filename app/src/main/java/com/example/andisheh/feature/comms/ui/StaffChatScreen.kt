package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.fmtHm
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.comms.model.ChatThread
import com.example.andisheh.feature.comms.model.ThreadKind

/* ═════════════════════════ گفتگوی کارکنان ═════════════════════════
 * شروع گفتگو: با chat.start_any (هر کاربرِ دامنه‌ی خود) یا chat.start_staff (فقط کارکنان). پیام حاوی واژه‌ی ممنوع رد می‌شود.
 * گروه دوره برای استاد/دانشجوی همان دوره است. مدیر نظارت جدا (chat.moderate) دارد و اینجا گفتگوی دیگران دیده نمی‌شود.
 */

private val STAFF_ROLES = setOf("teacher", "manager", "assistant", "accountant", "secretary", "owner")

@Composable
internal fun StaffChatScreen(env: StaffEnv, route: StaffRoute) {
    val me = env.me.userId
    var openId by remember { mutableStateOf(route.itemId) }
    var picking by remember { mutableStateOf(false) }
    val mine = env.comms.threads.filter { me in it.memberIds }.sortedByDescending { it.last?.time }
    val open = mine.firstOrNull { it.id == openId }
    if (open != null) { Conversation(env, open) { openId = null }; return }

    Column(Modifier.fillMaxSize()) {
        SwHeader("آنلاین و ارتباط", "گفتگو") { SwButton("گفتگوی جدید", { picking = true }) }
        Box(Modifier.weight(1f)) {
            SwList {
                if (mine.isEmpty()) item { SwEmpty("گفتگویی نیست", "با «گفتگوی جدید» با همکاران یا دانشجویان مجاز شروع کنید.") }
                mine.forEach { t ->
                    item(key = t.id) {
                        SwCard(onClick = { openId = t.id }) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                SwStaffAvatar(titleFor(env, t), filled = t.kind == ThreadKind.COURSE)
                                Column(Modifier.weight(1f)) {
                                    SwText(titleFor(env, t), SwType.Title, maxLines = 1)
                                    SwText(t.last?.let { if (it.hidden) "پیام توسط ناظر پنهان شد" else it.text } ?: "هنوز پیامی نیست", SwType.Small, Sw.InkMuted, maxLines = 1)
                                }
                                t.last?.let { SwText(fmtHm(it.time.hour * 60 + it.time.minute), SwType.Label, Sw.InkMuted) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (picking) {
        val any = env.policy.hasWide(Perm.CHAT_START_ANY)
        val scope = if (any) env.courses(Perm.CHAT_START_ANY) else emptyList()
        val orgWide = env.policy.hasOrg(Perm.CHAT_START_ANY)
        val people = env.school.users.filter { u ->
            u.id != me && when {
                orgWide -> true
                any && scope.any { u.id in it.studentIds || it.teacherId == u.id } -> true
                else -> u.roles.any { it in STAFF_ROLES } && env.policy.has(Perm.CHAT_START_STAFF)
            }
        }
        SwPicker("گفتگو با…", people.map { PickItem(it.id, it.name, it.roles.firstOrNull()?.let { r -> roleLabel(r) } ?: "") }, null,
            { id -> openId = env.comms.directWith(me, id); picking = false }, { picking = false })
    }
}

private fun titleFor(env: StaffEnv, t: ChatThread): String = when (t.kind) {
    ThreadKind.COURSE -> env.school.course(t.courseId)?.title ?: "گروه دوره"
    ThreadKind.DIRECT -> t.memberIds.filter { it != env.me.userId }.joinToString("، ") { env.comms.nameOf(it) }.ifBlank { "من" }
}

@Composable
private fun Conversation(env: StaffEnv, t: ChatThread, onBack: () -> Unit) {
    val toast = LocalToast.current
    var text by remember { mutableStateOf("") }
    val state = rememberLazyListState()
    val msgs = t.messages
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) state.animateScrollToItem(msgs.size - 1) }
    Column(Modifier.fillMaxSize()) {
        SwBackBar(titleFor(env, t), onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), state = state, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (msgs.isEmpty()) item { SwEmpty("پیامی نیست", "اولین پیام را بفرستید.") }
            items(msgs, key = { it.id }) { m ->
                val mine = m.senderId == env.me.userId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
                    Column(
                        Modifier.widthIn(max = 280.dp).swBg(if (mine) Sw.AccentTint else Sw.Paper).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!mine && t.kind == ThreadKind.COURSE) SwText(env.comms.nameOf(m.senderId), SwType.Label, Sw.Accent)
                        SwText(if (m.hidden) "این پیام توسط ناظر پنهان شده است" else m.text, SwType.Body, if (m.hidden) Sw.InkMuted else Sw.Ink)
                        SwText(fmtHm(m.time.hour * 60 + m.time.minute), SwType.Label, Sw.InkMuted)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 88.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            SwField("پیام", text, { text = it }, modifier = Modifier.weight(1f), singleLine = false)
            SwButton("ارسال", {
                val err = env.comms.send(t.id, env.me.userId, text)
                if (err != null) toast(err) else text = ""
            })
        }
    }
}

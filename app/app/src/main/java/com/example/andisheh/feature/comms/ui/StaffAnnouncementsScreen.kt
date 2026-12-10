package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.feature.comms.model.NoticeForm
import com.example.andisheh.feature.comms.model.NoticePriority
import com.example.andisheh.feature.comms.model.NoticeStatus

/* ═════════════════════════ اطلاعیه‌ها (کارکنان) ═════════════════════════
 * دامنه‌ی آموزشگاه (O): مدیریت اطلاعیه‌های همگانی (انتشار، بایگانی، سنجاق).
 * دامنه‌ی دوره (C): ارسال اطلاعیه به گروه گفتگوی همان دوره‌ها (فقط دوره‌های مجاز).
 */

@Composable
internal fun StaffAnnouncementsScreen(env: StaffEnv, route: StaffRoute) {
    val key = Perm.ANNOUNCEMENTS_MANAGE
    if (!env.policy.hasWide(key)) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(key)) }; return }
    val org = env.policy.hasOrg(key)
    val toast = LocalToast.current
    var creating by remember { mutableStateOf(false) }
    val courses = env.courses(key)
    var courseId by remember { mutableStateOf(route.courseId?.takeIf { id -> courses.any { it.id == id } } ?: courses.firstOrNull()?.id) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    var priority by remember { mutableStateOf(NoticePriority.NORMAL) }
    var pinned by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        SwHeader("آنلاین و ارتباط", "اطلاعیه‌ها") { if (org) SwButton("اطلاعیه‌ی جدید", { creating = true }) }
        Box(Modifier.weight(1f)) {
            SwList {
                if (!org) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SwText("ارسال به گروه دوره", SwType.Title)
                            SwSelectField("دوره", courses.firstOrNull { it.id == courseId }?.title ?: "انتخاب کنید", { pick = true })
                            SwField("عنوان", title, { title = it })
                            SwField("متن", body, { body = it }, singleLine = false)
                            SwButton("ارسال به دانشجویان دوره", {
                                val cid = courseId
                                val tid = cid?.let { env.comms.courseThread(it) }
                                when {
                                    tid == null -> toast("دوره‌ای انتخاب نشده")
                                    title.trim().length < 2 || body.isBlank() -> toast("عنوان و متن را بنویسید")
                                    else -> env.comms.send(tid, env.me.userId, "📢 ${title.trim()}\n${body.trim()}")?.let(toast)
                                        ?: run { toast("اطلاعیه در گروه دوره ارسال شد"); title = ""; body = "" }
                                }
                            }, Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    val list = env.comms.notices.sortedByDescending { it.updatedAt }
                    if (list.isEmpty()) item { SwEmpty("اطلاعیه‌ای نیست", "اطلاعیه‌های همگانی اینجا نمایش داده می‌شود.") }
                    list.forEach { n ->
                        item(key = n.id) {
                            SwCard {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        SwText((if (n.pinned) "📌 " else "") + n.title, SwType.Title, modifier = Modifier.weight(1f))
                                        SwStatus(n.status.label, n.status.tone)
                                    }
                                    SwText(n.body, SwType.Small, Sw.InkMuted, maxLines = 3)
                                    if (n.status == NoticeStatus.PUBLISHED) SwProgressRow("خوانده‌شده", "${n.readBy.fa()} از ${n.audienceSize.fa()}", n.readRatio)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (n.status != NoticeStatus.PUBLISHED) SwButton("انتشار", { env.comms.setNoticeStatus(n.id, NoticeStatus.PUBLISHED) }, kind = BtnKind.Secondary)
                                        if (n.status == NoticeStatus.PUBLISHED) SwButton("بایگانی", { env.comms.setNoticeStatus(n.id, NoticeStatus.ARCHIVED) }, kind = BtnKind.Secondary)
                                        SwButton(if (n.pinned) "برداشتن سنجاق" else "سنجاق", { env.comms.toggleNoticePin(n.id) }, kind = BtnKind.Text)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (pick) SwPicker("دوره", courses.map { PickItem(it.id, it.title, it.room) }, courseId, { courseId = it; pick = false }, { pick = false })
    if (creating) SwSheet({ creating = false }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("اطلاعیه‌ی همگانی", SwType.Heading)
            SwField("عنوان", title, { title = it })
            SwField("متن", body, { body = it }, singleLine = false)
            SwTagRow { NoticePriority.values().forEach { p -> SwTag(p.label, selected = priority == p, onClick = { priority = p }) } }
            SwSwitchRow("سنجاق", pinned) { pinned = it }
            SwButton("انتشار", {
                val err = env.comms.saveNotice(null, NoticeForm(title, body, priority, emptySet(), pinned, ""), true)
                if (err != null) toast(err) else { toast("منتشر شد"); title = ""; body = ""; creating = false }
            }, Modifier.fillMaxWidth())
        }
    }
}

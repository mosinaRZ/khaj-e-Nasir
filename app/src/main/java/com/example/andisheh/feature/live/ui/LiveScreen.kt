package com.example.andisheh.feature.live.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.*
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.feature.live.model.*
import com.example.andisheh.feature.sessions.model.SessionMode

/* ═════════════════════════ کلاس آنلاین ═════════════════════════
 * لابی ← شروع ← مدیریت شرکت‌کنندگان (میکروفن، دوربین، دست بالا، اخراج، مسدودسازی) ← پایان و ضبط.
 * ضبط‌ها ۷ روز پس از پایان دوره پاک می‌شوند؛ پاک‌سازی زودتر با recordings.purge و دلیل. (رسانه‌ی واقعی در مرحله‌ی اتصال.)
 */

@Composable
internal fun LiveScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    var tab by remember { mutableStateOf(route.tab ?: "room") }
    val tabs = buildList {
        if (p.hasAnyWide(Perm.LIVE_HOST, Perm.LIVE_MODERATE)) add("room" to "اتاق")
        if (p.hasAnyWide(Perm.LIVE_BAN)) add("bans" to "مسدودی‌ها")
        if (p.hasAnyWide(Perm.RECORDINGS_VIEW)) add("rec" to "ضبط‌ها")
    }
    if (tabs.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.LIVE_HOST)) }; return }
    val cur = if (tabs.any { it.first == tab }) tab else tabs.first().first
    Column(Modifier.fillMaxSize()) {
        SwHeader("آنلاین و ارتباط", "کلاس آنلاین")
        SwTabs(tabs, cur) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                when (cur) {
                    "bans" -> bansTab(env)
                    "rec" -> recTab(env)
                    else -> roomTab(env)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.roomTab(env: StaffEnv) {
    val live = env.live
    val room = live.room
    val p = env.policy
    item(key = "room-body") {
        val toast = LocalToast.current
        var banTarget by remember { mutableStateOf<Participant?>(null) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (room == null) {
                val cands = env.courses(Perm.LIVE_HOST).filter { p.can(Perm.LIVE_HOST, it.id) }.flatMap { env.sessions.occurrencesOf(it) }
                    .filter { it.open && it.mode == SessionMode.ONLINE }.sortedBy { it.startsAt }.take(8)
                SwText("جلسه‌های آنلاین قابل برگزاری", SwType.Title)
                if (cands.isEmpty()) SwEmpty("جلسه‌ی آنلاینی نیست", "نوع جلسه را در صفحه‌ی «جلسه‌ها» روی آنلاین بگذارید.")
                cands.forEach { o ->
                    SwCard {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                SwText(o.course.title, SwType.Title, maxLines = 1)
                                SwText("${o.title} · ${dayRelative(o.date)} ${o.slot.format()}", SwType.Label, Sw.InkMuted)
                            }
                            SwButton("باز کردن لابی", { live.openLobby(o.course.id, o.id, env.me.name)?.let(toast) })
                        }
                    }
                }
            } else {
                val canMod = p.can(Perm.LIVE_MODERATE, room.courseId) || p.can(Perm.LIVE_HOST, room.courseId)
                SwCard(tint = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SwText(room.title, SwType.Heading, modifier = Modifier.weight(1f)); SwStatus(room.phase.label, if (room.phase == LivePhase.LIVE) Tone.Positive else Tone.Caution)
                        }
                        SwText("${room.participants.size.fa()} نفر داخل · ${live.waitingFor(room).size.fa()} در انتظار · میزبان: ${room.hostName}", SwType.Small, Sw.InkMuted)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (room.phase == LivePhase.LOBBY) {
                        SwButton("شروع کلاس", { live.start()?.let(toast) }, Modifier.weight(1f))
                        SwButton("لغو لابی", { live.cancelLobby() }, Modifier.weight(1f), kind = BtnKind.Secondary)
                    } else {
                        if (canMod) SwButton("بی‌صدا کردن همه", { live.muteAll() }, Modifier.weight(1f), kind = BtnKind.Secondary)
                        SwButton("پایان کلاس", { live.end(env.me.name)?.let { toast("پایان یافت؛ ضبط در حال پردازش است") } }, Modifier.weight(1f), kind = BtnKind.Danger)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwButton("شبیه‌سازی ورود", { live.simulateJoin() }, kind = BtnKind.Text)
                    if (room.phase == LivePhase.LIVE) SwButton("شبیه‌سازی دست بالا", { live.simulateHand() }, kind = BtnKind.Text)
                }
                room.participants.forEach { pt ->
                    SwCard(selected = pt.hand) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SwStaffAvatar(pt.name, size = 32.dp, filled = pt.isHost)
                            Column(Modifier.weight(1f)) {
                                SwText(pt.name + if (pt.isHost) " (میزبان)" else "", SwType.Title, maxLines = 1)
                                SwText("کیفیت اتصال ${pt.quality.fa()} از ۳" + if (pt.hand) " · دست بالا ✋" else "", SwType.Label, if (pt.hand) Sw.Caution else Sw.InkMuted)
                            }
                            if (canMod && !pt.isHost) {
                                SwTag(if (pt.mic) "میک" else "میک ✕", selected = pt.mic, onClick = { live.toggleMic(pt.id) })
                                SwTag(if (pt.cam) "دوربین" else "دوربین ✕", selected = pt.cam, onClick = { live.toggleCam(pt.id) })
                            }
                        }
                        if (canMod && !pt.isHost) Row(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (pt.hand) SwButton("پایین آوردن دست", { live.lowerHand(pt.id) }, kind = BtnKind.Text)
                            SwButton("اخراج", { live.kick(pt.id) }, kind = BtnKind.Text)
                            if (p.can(Perm.LIVE_BAN, room.courseId)) SwButton("مسدودسازی", { banTarget = pt }, kind = BtnKind.Danger)
                        }
                    }
                }
            }
        }
        banTarget?.let { t -> BanSheet(env, t.userId, t.name, room?.courseId ?: "") { banTarget = null } }
    }
}

@Composable
private fun BanSheet(env: StaffEnv, userId: String, name: String, courseId: String, onClose: () -> Unit) {
    val toast = LocalToast.current
    var kind by remember { mutableStateOf(BanKind.SESSIONS) }
    var n by remember { mutableStateOf(1) }
    var until by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("مسدودسازی — $name", SwType.Heading)
            SwTagRow { BanKind.values().forEach { k -> SwTag(k.label, selected = kind == k, onClick = { kind = k }) } }
            if (kind == BanKind.SESSIONS) SwStepperNumber("تعداد جلسه", n, { n = it }, min = 1, max = 20)
            else SwJalaliField("تا تاریخ", until, { until = it })
            SwField("دلیل (الزامی)", reason, { reason = it })
            SwButton("مسدود کن", {
                val d = com.example.andisheh.core.model.Jalali.parse(until)
                val err = env.live.ban(userId, courseId, kind, d, n, reason, env.me.name)
                if (err != null) toast(err) else { toast("مسدود شد"); onClose() }
            }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.bansTab(env: StaffEnv) {
    val bans = env.live.activeBans().filter { env.policy.can(Perm.LIVE_BAN, it.courseId) }
    if (bans.isEmpty()) item(key = "no-bans") { SwEmpty("مسدودی فعالی نیست", "کاربران مسدودشده‌ی کلاس‌های شما اینجا می‌آیند.") }
    bans.forEach { b ->
        item(key = b.id) {
            val toast = LocalToast.current
            var lifting by remember { mutableStateOf(false) }
            var reason by remember { mutableStateOf("") }
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwText("${b.name} — ${env.school.course(b.courseId)?.title ?: ""}", SwType.Title)
                    SwText("${if (b.kind == BanKind.SESSIONS) "${b.sessionsLeft.fa()} جلسه‌ی باقی‌مانده" else "تا ${b.untilDate?.let { fmtJalaliShort(it) } ?: ""}"} · ${b.reason} · ${b.byName}", SwType.Label, Sw.InkMuted)
                    if (!lifting) SwButton("رفع مسدودی", { lifting = true }, kind = BtnKind.Secondary)
                    else {
                        SwField("دلیل رفع", reason, { reason = it })
                        SwButton("تأیید رفع", { env.live.lift(b.id, reason, env.me.name)?.let(toast) })
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.recTab(env: StaffEnv) {
    val ids = env.courses(Perm.RECORDINGS_VIEW).map { it.id }.toSet()
    val recs = env.live.recordingsOf(ids)
    if (recs.isEmpty()) item(key = "no-rec") { SwEmpty("ضبطی نیست", "پس از پایان کلاس آنلاین، ضبط اینجا ظاهر می‌شود.") }
    recs.forEach { r ->
        item(key = r.id) {
            val toast = LocalToast.current
            var purging by remember { mutableStateOf(false) }
            var reason by remember { mutableStateOf("") }
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SwText(r.title, SwType.Title, modifier = Modifier.weight(1f)); SwStatus(r.status.label, r.status.tone)
                    }
                    SwText("${fmtDuration(r.durationMin)} · ${r.sizeMb.fa()} مگابایت · ضبط ${fmtJalaliShort(r.recordedAt)} · حذف خودکار ${fmtJalaliShort(r.purgeOn)}", SwType.Label, Sw.InkMuted)
                    if (r.status == RecordingStatus.PROCESSING) SwButton("پایان پردازش (نمونه)", { env.live.finishProcessing(r.id) }, kind = BtnKind.Text)
                    if (r.status != RecordingStatus.PURGED && env.policy.can(Perm.RECORDINGS_PURGE, r.courseId)) {
                        if (!purging) SwButton("پاک‌سازی زودهنگام", { purging = true }, kind = BtnKind.Danger)
                        else {
                            SwField("دلیل پاک‌سازی", reason, { reason = it })
                            SwButton("تأیید پاک‌سازی", { env.live.purge(r.id, reason, env.me.name)?.let(toast) }, kind = BtnKind.Danger)
                        }
                    }
                }
            }
        }
    }
}

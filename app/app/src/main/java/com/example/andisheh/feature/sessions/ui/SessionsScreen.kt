package com.example.andisheh.feature.sessions.ui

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
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.TimeSlot
import com.example.andisheh.feature.sessions.model.*

/* ═════════════════════════ جلسه‌ها ═════════════════════════
 * شش وضعیت spec: برنامه‌ریزی‌شده، در حال برگزاری، برگزار شد، تعلیق، لغو، تشکیل‌نشده (با تقصیر).
 * هر اقدام با مجوز و دامنه‌ی همان دوره سنجیده می‌شود. استادِ بدون مجوز تعلیق/لغو «درخواست» می‌دهد و
 * دارنده‌ی مجوز آن را تأیید یا رد می‌کند. جابه‌جایی: مانع تداخل بلوکه می‌کند، هشدار فقط نشان داده می‌شود.
 */

@Composable
internal fun SessionsScreen(env: StaffEnv, route: StaffRoute) {
    val courses = env.courses(Perm.SESSIONS_UPDATE, Perm.SESSIONS_SUSPEND, Perm.SESSIONS_CANCEL, Perm.SESSIONS_NOT_HELD, Perm.SESSIONS_MAKEUP, Perm.COURSES_TOPICS, Perm.COURSES_VIEW)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.SESSIONS_UPDATE)) }; return }
    var courseId by remember { mutableStateOf(route.courseId?.takeIf { id -> courses.any { it.id == id } } ?: courses.first().id) }
    val course = courses.first { it.id == courseId }
    var pick by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf(route.sessionId) }
    val toast = LocalToast.current
    val p = env.policy
    val occs = env.sessions.occurrencesOf(course)
    val deciders = env.sessions.pendingRequests().filter { r ->
        p.can(if (r.kind == RequestKind.SUSPEND) Perm.SESSIONS_SUSPEND else Perm.SESSIONS_CANCEL, r.courseId)
    }

    Column(Modifier.fillMaxSize()) {
        SwHeader("آموزش", "جلسه‌ها")
        Box(Modifier.weight(1f)) {
            SwList {
                if (courses.size > 1) item { SwSelectField("دوره", course.title, { pick = true }) }
                if (deciders.isNotEmpty()) swBlock("درخواست‌های منتظر تصمیم", deciders.size.fa()) {
                    deciders.forEach { r ->
                        SwCard(tint = true) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwText("${r.kind.label} — ${env.school.course(r.courseId)?.title ?: ""}", SwType.Title)
                                SwText("${r.byName}: ${r.reason}", SwType.Small, Sw.InkMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SwButton("تأیید", { env.sessions.resolve(r.id, true, env.me.name)?.let(toast) }, Modifier.weight(1f))
                                    SwButton("رد", { env.sessions.resolve(r.id, false, env.me.name)?.let(toast) }, Modifier.weight(1f), kind = BtnKind.Secondary)
                                }
                            }
                        }
                    }
                }
                swBlock(course.title, "${occs.size.fa()} جلسه") {
                    occs.forEach { o ->
                        SwAgendaRow(
                            time = fmtJalaliShort(o.date), title = o.title + if (o.topic.isNotBlank()) " — ${o.topic}" else "",
                            subtitle = "${o.slot.format()} · ${o.room} · ${o.mode.label}", tone = o.state.tone, trailing = o.state.label,
                            highlight = o.id == sel, onClick = { sel = o.id },
                        )
                    }
                }
            }
        }
    }
    if (pick) SwPicker("دوره", courses.map { PickItem(it.id, it.title, it.room) }, courseId, { courseId = it; sel = null; pick = false }, { pick = false })
    val o = occs.firstOrNull { it.id == sel }
    if (o != null) SessionSheet(env, course, o) { sel = null }
}

private enum class Act { TOPIC, MOVE, SUSPEND, CANCEL, NOTHELD, MAKEUP }

@Composable
private fun SessionSheet(env: StaffEnv, course: Course, o: Occurrence, onClose: () -> Unit) {
    val toast = LocalToast.current
    val p = env.policy
    val s = env.sessions
    var act by remember(o.id) { mutableStateOf<Act?>(null) }
    var text by remember(o.id) { mutableStateOf(o.topic) }
    var date by remember(o.id) { mutableStateOf(Jalali.format(o.date)) }
    var time by remember(o.id) { mutableStateOf(fmtHm(o.slot.startMin)) }
    var dur by remember(o.id) { mutableStateOf(o.slot.endMin - o.slot.startMin) }
    var room by remember(o.id) { mutableStateOf(o.room) }
    var online by remember(o.id) { mutableStateOf(o.mode == SessionMode.ONLINE) }
    var fault by remember(o.id) { mutableStateOf(NotHeldFault.INSTITUTE) }
    val blocked = o.state == SessionState.SUSPENDED || o.state == SessionState.CANCELLED || o.state == SessionState.NOT_HELD
    val editable = o.state == SessionState.PLANNED
    val canSusp = p.can(Perm.SESSIONS_SUSPEND, course.id)
    val canCancel = p.can(Perm.SESSIONS_CANCEL, course.id)
    val force = p.can(Perm.COURSES_CONFLICT_OVERRIDE, course.id)

    fun done(err: String?, ok: String) { if (err != null) toast(err) else { toast(ok); act = null; onClose() } }
    fun newSlot(): TimeSlot? = parseHm(time)?.let { TimeSlot(it, it + dur) }
    val parsed = Jalali.parse(date)
    val report = if (act == Act.MOVE || act == Act.MAKEUP) {
        val sl = newSlot()
        if (parsed != null && sl != null) s.conflictsFor(course.id, if (act == Act.MOVE) o.id else null, parsed, sl, room) else null
    } else null

    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText(o.title, SwType.Heading)
                SwStatus(o.state.label, o.state.tone)
            }
            SwText("${fmtJalaliLong(o.date)} · ${o.slot.format()} · ${o.room}", SwType.Small, Sw.InkMuted)
            if (o.reason.isNotBlank()) SwText("دلیل: ${o.reason}${o.fault?.let { " (${it.label})" } ?: ""}", SwType.Small, Sw.Caution)

            when (act) {
                null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.can(Perm.COURSES_TOPICS, course.id)) SwButton("سرفصل جلسه", { act = Act.TOPIC }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    if (editable && p.can(Perm.SESSIONS_UPDATE, course.id)) SwButton("جابه‌جایی زمان / اتاق / نوع", { act = Act.MOVE }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    if (editable) {
                        SwButton(if (canSusp) "تعلیق جلسه" else "درخواست تعلیق", { act = Act.SUSPEND }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                        SwButton(if (canCancel) "لغو جلسه" else "درخواست لغو", { act = Act.CANCEL }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
                    }
                    if ((editable || o.state == SessionState.IN_PROGRESS) && p.can(Perm.SESSIONS_NOT_HELD, course.id))
                        SwButton("ثبت «تشکیل نشد»", { act = Act.NOTHELD }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    if (o.state == SessionState.SUSPENDED && canSusp) SwButton("رفع تعلیق", { done(s.restore(course.id, o.id), "تعلیق برداشته شد") }, Modifier.fillMaxWidth())
                    if (blocked && !o.isMakeup && p.can(Perm.SESSIONS_MAKEUP, course.id)) SwButton("ساخت جلسه‌ی جبرانی", { act = Act.MAKEUP }, Modifier.fillMaxWidth())
                }
                Act.TOPIC -> {
                    SwField("سرفصل", text, { text = it }, placeholder = "مثلاً: حد و پیوستگی")
                    SwButton("ذخیره", { done(s.setTopic(course.id, o.id, text), "سرفصل ذخیره شد") }, Modifier.fillMaxWidth())
                }
                Act.MOVE, Act.MAKEUP -> {
                    SwJalaliField("تاریخ", date, { date = it })
                    SwTimeField("ساعت شروع", time, { time = it })
                    SwStepperNumber("مدت", dur, { dur = it }, min = 30, max = 300, step = 15, unit = "دقیقه")
                    SwField("اتاق", room, { room = it })
                    SwSwitchRow("آنلاین", online) { online = it }
                    report?.blocking?.forEach { SwText("⛔ $it", SwType.Small, Sw.Negative) }
                    report?.warnings?.forEach { SwText("⚠ $it", SwType.Small, Sw.Caution) }
                    val hasBlock = report?.blocking?.isNotEmpty() == true
                    if (hasBlock && !force) SwText("برای عبور از مانع تداخل مجوز «${PermCatalog.label(Perm.COURSES_CONFLICT_OVERRIDE)}» لازم است.", SwType.Label, Sw.InkMuted)
                    SwButton(if (act == Act.MOVE) "ثبت جابه‌جایی" else "ساخت جبرانی", {
                        val sl = newSlot()
                        when {
                            parsed == null -> toast("تاریخ معتبر نیست")
                            sl == null || sl.endMin > 24 * 60 -> toast("ساعت معتبر نیست")
                            else -> {
                                val m = if (online) SessionMode.ONLINE else SessionMode.INPERSON
                                if (act == Act.MOVE) done(s.reschedule(course.id, o.id, parsed, sl, room, m, force), "جلسه جابه‌جا شد")
                                else done(s.createMakeup(course.id, o.id, parsed, sl, room, m, force), "جلسه‌ی جبرانی ساخته شد")
                            }
                        }
                    }, Modifier.fillMaxWidth())
                }
                Act.SUSPEND, Act.CANCEL, Act.NOTHELD -> {
                    val label = when (act) { Act.SUSPEND -> "تعلیق"; Act.CANCEL -> "لغو"; else -> "تشکیل‌نشدن" }
                    SwField("دلیل $label (الزامی)", text, { text = it })
                    if (act == Act.NOTHELD) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NotHeldFault.values().forEach { f -> SwTag(f.label, selected = fault == f, onClick = { fault = f }) }
                        }
                    }
                    val direct = when (act) { Act.SUSPEND -> canSusp; Act.CANCEL -> canCancel; else -> true }
                    if (!direct) SwText("شما مجوز اجرای مستقیم ندارید؛ درخواست برای مدیر ارسال می‌شود.", SwType.Label, Sw.InkMuted)
                    SwButton(if (direct) "تأیید $label" else "ارسال درخواست", {
                        val err = when {
                            act == Act.NOTHELD -> s.markNotHeld(course.id, o.id, text, fault)
                            !direct -> s.request(course.id, o.id, if (act == Act.SUSPEND) RequestKind.SUSPEND else RequestKind.CANCEL, text, env.me.name)
                            act == Act.SUSPEND -> s.suspend(course.id, o.id, text)
                            else -> s.cancel(course.id, o.id, text)
                        }
                        done(err, if (direct) "ثبت شد" else "درخواست ارسال شد")
                    }, Modifier.fillMaxWidth(), kind = if (act == Act.CANCEL) BtnKind.Danger else BtnKind.Primary)
                }
            }
            if (act != null) SwButton("بازگشت", { act = null; text = o.topic }, Modifier.fillMaxWidth(), kind = BtnKind.Text)
        }
    }
}

package com.example.andisheh.feature.attendance.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.dayRelative
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.Course
import com.example.andisheh.feature.attendance.model.AttDraft
import com.example.andisheh.feature.attendance.model.AttRecord
import com.example.andisheh.feature.attendance.model.AttStatus
import com.example.andisheh.feature.attendance.model.SyncState
import com.example.andisheh.feature.security.model.fmtWhen
import com.example.andisheh.feature.sessions.model.Occurrence
import com.example.andisheh.feature.sessions.model.SessionState

/* ═════════════════════════ حضور و غیاب ═════════════════════════
 * spec §۵.۳: ثبت دستی با «دقیقه‌ی تأخیر از شروع جلسه» (وضعیت مشتق می‌شود)، غایب جدا، «تکلیف تحویل شد».
 * اقدام سریع: «همه حاضر» و «تکرار جلسه‌ی قبل»؛ شمارنده‌ی زنده + پیش‌نمایش پیامک؛ حالت آفلاین (صف) و همگام‌سازی.
 * پس از ثبت فقط با attendance.edit و «دلیل» قابل ویرایش است (نسخه + تاریخچه). مبصر فقط دوره‌ی خودش را می‌بیند.
 */

@Composable
internal fun StaffAttendanceScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    val courses = env.courses(Perm.ATTENDANCE_RECORD, Perm.ATTENDANCE_VIEW, Perm.ATTENDANCE_EDIT)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.ATTENDANCE_RECORD)) }; return }
    var courseId by remember { mutableStateOf(route.courseId?.takeIf { id -> courses.any { it.id == id } } ?: courses.first().id) }
    val course = courses.firstOrNull { it.id == courseId } ?: courses.first()
    val occs = env.sessions.occurrencesOf(course).filter { it.state != SessionState.CANCELLED || env.attendance.isRecorded(it.id) }
    val now = java.time.LocalDateTime.now()
    val defaultOcc = occs.firstOrNull { it.id == route.sessionId }
        ?: env.sessions.nextOf(listOf(course))?.takeIf { it.startsAt.isBefore(now.plusMinutes(31)) }
        ?: occs.lastOrNull { !it.startsAt.isAfter(now) }
        ?: occs.firstOrNull()
    var sessionId by remember(course.id) { mutableStateOf(defaultOcc?.id) }
    val occ = occs.firstOrNull { it.id == sessionId } ?: defaultOcc
    var picker by remember { mutableStateOf(false) }
    val att = env.attendance

    Column(Modifier.fillMaxSize()) {
        SwHeader("آموزش", "حضور و غیاب") {
            SwTag(if (att.offline) "آفلاین" else "آنلاین", selected = att.offline, onClick = { att.offline = !att.offline })
        }
        Box(Modifier.weight(1f)) {
            SwList {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (courses.size > 1) SwSelectField("دوره", course.title, { picker = true })
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            occs.forEach { o ->
                                SwTag("${dayRelative(o.date)} ${o.slot.format().substringBefore(" –")}", selected = o.id == occ?.id, onClick = { sessionId = o.id })
                            }
                        }
                        if (att.queuedCount > 0) {
                            SwCard(tint = true) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    SwText("${att.queuedCount.fa()} ثبت در صف ارسال است", SwType.Small)
                                    SwButton("همگام‌سازی", { att.offline = false; att.flushQueue() }, kind = BtnKind.Secondary, enabled = !att.offline || true)
                                }
                            }
                        }
                    }
                }
                if (occ == null) item { SwEmpty("جلسه‌ای نیست", "این دوره هنوز جلسه‌ای ندارد.") }
                else sessionBody(env, course, occ)
            }
        }
    }
    if (picker) SwPicker("دوره", courses.map { PickItem(it.id, it.title, it.room) }, course.id, { courseId = it; picker = false }, { picker = false })
}

private fun androidx.compose.foundation.lazy.LazyListScope.sessionBody(env: StaffEnv, course: Course, occ: Occurrence) {
    val recorded = env.attendance.isRecorded(occ.id)
    item(key = "head-${occ.id}") { SessionHead(occ) }
    if (recorded || occ.state == SessionState.HELD) item(key = "rec-${occ.id}") { RecordedView(env, course, occ) }
    else if (!occ.open) item(key = "closed-${occ.id}") { SwEmpty("این جلسه ${occ.state.label} است", occ.reason.ifBlank { "برای جلسه‌ی غیرقابل‌برگزاری حضور و غیاب ثبت نمی‌شود." }) }
    else if (!env.policy.can(Perm.ATTENDANCE_RECORD, course.id)) item(key = "noperm-${occ.id}") { SwNoAccess(PermCatalog.label(Perm.ATTENDANCE_RECORD)) }
    else item(key = "form-${occ.id}") { RecordForm(env, course, occ) }
}

@Composable
private fun SessionHead(occ: Occurrence) {
    SwCard(tint = true) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText(occ.title, SwType.Heading)
                SwStatus(occ.state.label, occ.state.tone)
            }
            SwText("${dayRelative(occ.date)} · ${occ.slot.format()} · ${occ.room} · ${occ.mode.label}", SwType.Small, Sw.InkMuted)
            if (occ.topic.isNotBlank()) SwText("موضوع: ${occ.topic}", SwType.Small)
        }
    }
}

@Composable
private fun RecordForm(env: StaffEnv, course: Course, occ: Occurrence) {
    val toast = LocalToast.current
    val tick = rememberTick()
    val att = env.attendance
    val grace = att.graceFor(course.id)
    val drafts = remember(occ.id) { mutableStateMapOf<String, AttDraft>().also { m -> course.studentIds.forEach { m[it] = AttDraft() } } }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(course.id) { att.markNoticesSeen(course.id) }
    val students = course.studentIds.mapNotNull { env.school.user(it) }
    val sts = students.map { (drafts[it.id] ?: AttDraft()).status(grace) }
    val pr = sts.count { it == AttStatus.PRESENT }; val la = sts.count { it == AttStatus.LATE }; val ab = sts.count { it == AttStatus.ABSENT }
    val sms = att.previewSms(course, drafts.toMap(), true)

    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwStatRow(listOf(pr.fa() to "حاضر", la.fa() to "متأخر", ab.fa() to "غایب"))
        SwSegBar(listOf(pr.toFloat() to Sw.Positive, la.toFloat() to Sw.Caution, ab.toFloat() to Sw.Negative))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("همه حاضر", { tick(); course.studentIds.forEach { drafts[it] = AttDraft() } }, Modifier.weight(1f), kind = BtnKind.Secondary)
            val prev = att.previousRecorded(course, occ)
            SwButton("تکرار جلسه‌ی قبل", {
                tick()
                prev.forEach { r -> drafts[r.studentId] = AttDraft(absent = r.status == AttStatus.ABSENT, lateMin = r.lateMin, homework = false) }
            }, Modifier.weight(1f), kind = BtnKind.Secondary, enabled = prev.isNotEmpty())
        }
        SwText("مهلت ورود ${grace.fa()} دقیقه از شروع جلسه؛ بیشتر از آن «متأخر» حساب می‌شود.", SwType.Label, Sw.InkMuted)
        students.forEach { s -> StudentRow(env, course, occ, s.id, s.name, drafts, grace) }
        SwCard(tint = true) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText("پیش‌نمایش پیامک خودکار", SwType.Label, Sw.InkMuted)
                SwText(if (sms.total == 0) "پیامکی ارسال نمی‌شود (همه حاضر)" else "${sms.total.fa()} پیامک: ${sms.students.fa()} دانشجو + ${sms.parents.fa()} والد", SwType.Body)
            }
        }
        SwButton("ثبت نهایی", { confirm = true }, Modifier.fillMaxWidth())
    }
    if (confirm) SwConfirm(
        "ثبت نهایی حضور و غیاب",
        "${pr.fa()} حاضر، ${la.fa()} متأخر، ${ab.fa()} غایب. ${sms.total.fa()} پیامک ارسال می‌شود و امتیازها اعمال می‌شود. پس از ثبت، تغییر فقط با ویرایش و دلیل ممکن است.",
        "ثبت", { confirm = false }, danger = false,
    ) {
        confirm = false
        val err = att.submit(course, occ, drafts.toMap(), env.me.name)
        if (err != null) toast(err) else { tick(); toast(if (att.offline) "در صف آفلاین ذخیره شد" else "حضور و غیاب ثبت شد") }
    }
}

@Composable
private fun StudentRow(env: StaffEnv, course: Course, occ: Occurrence, id: String, name: String, drafts: SnapshotStateMap<String, AttDraft>, grace: Int) {
    val d = drafts[id] ?: AttDraft()
    val st = d.status(grace)
    val notice = env.attendance.noticeOf(occ.id, id)
    SwCard(selected = st != AttStatus.PRESENT) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SwStaffAvatar(name, size = 32.dp)
                Column(Modifier.weight(1f)) {
                    SwText(name, SwType.Title, maxLines = 1)
                    if (notice != null) SwText("اطلاع غیبت: ${notice.reason}", SwType.Label, Sw.Caution, maxLines = 1)
                }
                SwStatus(st.label, st.tone)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SwTag("غایب", selected = d.absent, onClick = { drafts[id] = d.copy(absent = !d.absent, lateMin = 0) })
                SwTag("تکلیف تحویل شد", selected = d.homework && !d.absent, enabled = !d.absent, onClick = { drafts[id] = d.copy(homework = !d.homework) })
            }
            if (!d.absent) SwStepperNumber("تأخیر از شروع جلسه", d.lateMin, { drafts[id] = d.copy(lateMin = it) }, max = 240, step = 5, unit = "دقیقه")
        }
    }
}

@Composable
private fun RecordedView(env: StaffEnv, course: Course, occ: Occurrence) {
    val att = env.attendance
    val canEdit = env.policy.can(Perm.ATTENDANCE_EDIT, course.id)
    var editing by remember { mutableStateOf<AttRecord?>(null) }
    val t = att.tally(occ.id)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwStatRow(listOf(t.present.fa() to "حاضر", t.late.fa() to "متأخر", t.absent.fa() to "غایب"))
        SwSegBar(listOf(t.present.toFloat() to Sw.Positive, t.late.toFloat() to Sw.Caution, t.absent.toFloat() to Sw.Negative))
        if (!canEdit) SwText("ویرایش پس از ثبت نیازمند مجوز «${PermCatalog.label(Perm.ATTENDANCE_EDIT)}» است.", SwType.Label, Sw.InkMuted)
        course.studentIds.mapNotNull { env.school.user(it) }.forEach { s ->
            val r = att.recordOf(occ.id, s.id)
            SwCard {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SwStaffAvatar(s.name, size = 32.dp)
                    Column(Modifier.weight(1f)) {
                        SwText(s.name, SwType.Title, maxLines = 1)
                        if (r != null) SwText(
                            listOfNotNull(
                                if (r.lateMin > 0) "${r.lateMin.fa()} دقیقه تأخیر" else null,
                                if (r.homework) "تکلیف تحویل شد" else null,
                                if (r.edited) "ویرایش‌شده (نسخه ${r.version.fa()})" else null,
                                if (r.sync == SyncState.QUEUED) "در صف" else null,
                                fmtWhen(r.at),
                            ).joinToString(" · "), SwType.Label, Sw.InkMuted,
                        )
                    }
                    if (r == null) SwStatus("ثبت‌نشده", Tone.Neutral) else SwStatus(r.status.label, r.status.tone)
                    if (r != null && canEdit) SwButton("ویرایش", { editing = r }, kind = BtnKind.Text)
                }
            }
        }
    }
    editing?.let { r -> EditSheet(env, course, occ, r) { editing = null } }
}

@Composable
private fun EditSheet(env: StaffEnv, course: Course, occ: Occurrence, r: AttRecord, onClose: () -> Unit) {
    val toast = LocalToast.current
    var d by remember { mutableStateOf(AttDraft(r.status == AttStatus.ABSENT, r.lateMin, r.homework)) }
    var reason by remember { mutableStateOf("") }
    val name = env.school.user(r.studentId)?.name ?: r.studentId
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("ویرایش — $name", SwType.Heading)
            SwText("وضعیت جدید: ${d.status(env.attendance.graceFor(course.id)).label}", SwType.Small, Sw.InkMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwTag("غایب", selected = d.absent, onClick = { d = d.copy(absent = !d.absent, lateMin = 0) })
                SwTag("تکلیف تحویل شد", selected = d.homework && !d.absent, enabled = !d.absent, onClick = { d = d.copy(homework = !d.homework) })
            }
            if (!d.absent) SwStepperNumber("تأخیر از شروع جلسه", d.lateMin, { d = d.copy(lateMin = it) }, max = 240, step = 5, unit = "دقیقه")
            SwField("دلیل ویرایش (الزامی)", reason, { reason = it }, placeholder = "مثلاً: اشتباه در ثبت اولیه")
            if (r.history.isNotEmpty()) SwText("نسخه‌های قبلی: ${r.history.size.fa()}", SwType.Label, Sw.InkMuted)
            SwButton("ثبت ویرایش", {
                val err = env.attendance.edit(course, occ, r.studentId, d, reason, env.me.name)
                if (err != null) toast(err) else { toast("ویرایش ثبت شد؛ امتیاز با رکورد جبرانی اصلاح شد"); onClose() }
            }, Modifier.fillMaxWidth())
        }
    }
}

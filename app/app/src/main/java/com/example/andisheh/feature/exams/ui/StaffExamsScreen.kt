package com.example.andisheh.feature.exams.ui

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
import com.example.andisheh.feature.exams.model.Exam

/* ═════════════════════════ آزمون‌ها ═════════════════════════
 * زمان‌بندی با هشدار تداخل (سالن/دوره/تعطیلی) و تأیید آگاهانه؛ لغو با دلیل؛ ثبت نتایج یک‌باره (exams.manage یا
 * grades.record) و ویرایش بعدی با دلیل و نسخه.
 */

@Composable
internal fun StaffExamsScreen(env: StaffEnv, route: StaffRoute) {
    val courses = env.courses(Perm.EXAMS_VIEW, Perm.EXAMS_MANAGE, Perm.GRADES_RECORD)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.EXAMS_VIEW)) }; return }
    var filter by remember { mutableStateOf(route.courseId) }
    var openId by remember { mutableStateOf(route.itemId) }
    var creating by remember { mutableStateOf(false) }
    val ids = courses.map { it.id }.toSet()
    val exams = env.exams.examsOf(filter).filter { it.courseId in ids }
    val canSchedule = courses.any { env.policy.can(Perm.EXAMS_MANAGE, it.id) }

    Column(Modifier.fillMaxSize()) {
        SwHeader("سنجش", "آزمون‌ها") { if (canSchedule) SwButton("آزمون جدید", { creating = true }) }
        Box(Modifier.weight(1f)) {
            SwList {
                if (courses.size > 1) item {
                    SwTagRow {
                        SwTag("همه", selected = filter == null, onClick = { filter = null })
                        courses.forEach { c -> SwTag(c.title, selected = filter == c.id, onClick = { filter = c.id }) }
                    }
                }
                if (exams.isEmpty()) item { SwEmpty("آزمونی نیست", "آزمون‌های برنامه‌ریزی‌شده‌ی دوره‌های شما اینجا نمایش داده می‌شود.") }
                exams.forEach { e ->
                    item(key = e.id) {
                        val c = env.school.course(e.courseId)
                        SwCard(onClick = { openId = e.id }) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    SwText(e.title, SwType.Title, modifier = Modifier.weight(1f))
                                    SwStatus(e.state().label, e.state().tone)
                                }
                                SwText("${c?.title ?: ""} · ${dayRelative(e.date)} ${fmtHm(e.startMin)} · ${fmtDuration(e.durationMin)} · ${e.room}", SwType.Small, Sw.InkMuted)
                                env.exams.average(e)?.let { SwText("میانگین: ${String.format(java.util.Locale.US, "%.1f", it).toFa()} از ${e.maxScore.toInt().fa()}", SwType.Label, Sw.Accent) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating) ScheduleSheet(env, courses.filter { env.policy.can(Perm.EXAMS_MANAGE, it.id) }) { creating = false }
    env.exams.exam(openId)?.let { ExamSheet(env, it) { openId = null } }
}

@Composable
private fun ScheduleSheet(env: StaffEnv, courses: List<Course>, onClose: () -> Unit) {
    val toast = LocalToast.current
    var cid by remember { mutableStateOf(courses.first().id) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var dur by remember { mutableStateOf(90) }
    var max by remember { mutableStateOf(20) }
    var room by remember { mutableStateOf(courses.first().room) }
    var pickC by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf<String?>(null) }
    val d = Jalali.parse(date)
    val st = parseHm(time)
    val live = if (d != null && st != null) env.exams.conflicts(cid, d, st, dur, room) else emptyList()
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("زمان‌بندی آزمون", SwType.Heading)
            SwSelectField("دوره", courses.first { it.id == cid }.title, { pickC = true })
            SwField("عنوان", title, { title = it })
            SwJalaliField("تاریخ", date, { date = it })
            SwTimeField("ساعت شروع", time, { time = it })
            SwStepperNumber("مدت", dur, { dur = it }, min = 10, max = 360, step = 15, unit = "دقیقه")
            SwStepperNumber("بیشینه‌ی نمره", max, { max = it }, min = 1, max = 100, step = 5)
            SwField("سالن", room, { room = it })
            live.forEach { SwText("⚠ $it", SwType.Small, Sw.Caution) }
            SwButton(if (live.isEmpty()) "ثبت آزمون" else "ثبت با وجود هشدار", {
                val err = env.exams.schedule(cid, title, d, st, dur, room, max.toFloat(), env.me.name, force = live.isNotEmpty())
                if (err != null) toast(err) else { toast("آزمون زمان‌بندی شد"); onClose() }
            }, Modifier.fillMaxWidth())
        }
    }
    if (pickC) SwPicker("دوره", courses.map { PickItem(it.id, it.title, it.room) }, cid, { cid = it; room = courses.first { c -> c.id == it }.room; pickC = false }, { pickC = false })
}

@Composable
private fun ExamSheet(env: StaffEnv, e: Exam, onClose: () -> Unit) {
    val toast = LocalToast.current
    val c = env.school.course(e.courseId) ?: return
    val canManage = env.policy.can(Perm.EXAMS_MANAGE, c.id)
    val canGrade = canManage || env.policy.can(Perm.GRADES_RECORD, c.id)
    val students = c.studentIds.mapNotNull { env.school.user(it) }
    val draft = remember(e.id) { mutableStateMapOf<String, String>() }
    var editing by remember { mutableStateOf<String?>(null) }
    var cancelling by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var eScore by remember { mutableStateOf("") }
    var eAbsent by remember { mutableStateOf(false) }
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText(e.title, SwType.Heading, modifier = Modifier.weight(1f)); SwStatus(e.state().label, e.state().tone)
            }
            SwText("${c.title} · ${fmtJalaliLong(e.date)} · ${fmtHm(e.startMin)}–${fmtHm(e.endMin)} · ${e.room}", SwType.Small, Sw.InkMuted)
            if (e.cancelled) SwText("دلیل لغو: ${e.cancelReason}", SwType.Small, Sw.Negative)
            when {
                e.cancelled -> {}
                e.results.isEmpty() -> {
                    if (canGrade && !e.date.isAfter(java.time.LocalDate.now())) {
                        SwText("ثبت نتایج (نمره از ${e.maxScore.toInt().fa()}؛ «غ» = غایب)", SwType.Label, Sw.InkMuted)
                        students.forEach { s -> SwField(s.name, draft[s.id] ?: "", { draft[s.id] = normalizeFa(it) }, mono = true) }
                        SwButton("ثبت نتایج", {
                            val map = students.associate { s ->
                                val t = (draft[s.id] ?: "").trim()
                                s.id to if (t == "غ") (null to true) else (t.toFloatOrNull() to false)
                            }
                            val err = env.exams.saveResults(e.id, map)
                            if (err != null) toast(err) else toast("نتایج ثبت شد")
                        }, Modifier.fillMaxWidth())
                    } else SwText(if (canGrade) "ثبت نتیجه پس از برگزاری آزمون ممکن است." else "نتیجه‌ای ثبت نشده است.", SwType.Small, Sw.InkMuted)
                    if (canManage) {
                        if (!cancelling) SwButton("لغو آزمون", { cancelling = true }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
                        else {
                            SwField("دلیل لغو", reason, { reason = it })
                            SwButton("تأیید لغو", {
                                val err = env.exams.cancel(e.id, reason)
                                if (err != null) toast(err) else { toast("آزمون لغو شد"); onClose() }
                            }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
                        }
                    }
                }
                else -> students.forEach { s ->
                    val r = e.results.firstOrNull { it.studentId == s.id }
                    SwCard(onClick = if (canGrade && r != null) ({ editing = s.id; eScore = r.score?.toString() ?: ""; eAbsent = r.absent; reason = "" }) else null) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SwStaffAvatar(s.name, size = 32.dp)
                            Column(Modifier.weight(1f)) {
                                SwText(s.name, SwType.Title, maxLines = 1)
                                if ((r?.version ?: 1) > 1) SwText("ویرایش‌شده: ${r?.reason}", SwType.Label, Sw.Caution)
                            }
                            SwText(if (r == null) "—" else if (r.absent) "غایب" else r.score.toString().toFa(), SwType.Mono)
                        }
                    }
                }
            }
        }
    }
    editing?.let { sid ->
        SwSheet({ editing = null }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwText("ویرایش نتیجه — ${env.school.user(sid)?.name ?: ""}", SwType.Heading)
                SwField("نمره", eScore, { eScore = normalizeFa(it) }, mono = true)
                SwSwitchRow("غایب", eAbsent) { eAbsent = it }
                SwField("دلیل ویرایش (الزامی)", reason, { reason = it })
                SwButton("ثبت ویرایش", {
                    val err = env.exams.editResult(e.id, sid, eScore.toFloatOrNull(), eAbsent, reason)
                    if (err != null) toast(err) else { toast("ویرایش ثبت شد"); editing = null }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}

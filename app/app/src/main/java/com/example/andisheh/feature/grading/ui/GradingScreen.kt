package com.example.andisheh.feature.grading.ui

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
import com.example.andisheh.feature.grading.model.Assignment

/* ═════════════════════════ تکلیف و نمره ═════════════════════════
 * تعریف تکلیف (assignments.manage)، ثبت نمره/تحویل (grades.record)، ویرایش با دلیل و نسخه (grades.edit)،
 * آمار دوره (میانگین و توزیع) با grades.view. هر مجوز روی «همان دوره» سنجیده می‌شود.
 */

@Composable
internal fun GradingScreen(env: StaffEnv, route: StaffRoute) {
    val courses = env.courses(Perm.ASSIGNMENTS_VIEW, Perm.ASSIGNMENTS_MANAGE, Perm.GRADES_RECORD, Perm.GRADES_VIEW)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.ASSIGNMENTS_VIEW)) }; return }
    var courseId by remember { mutableStateOf(route.courseId?.takeIf { id -> courses.any { it.id == id } } ?: courses.first().id) }
    val course = courses.first { it.id == courseId }
    var tab by remember { mutableStateOf("list") }
    var pick by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(route.itemId) }
    var form by remember { mutableStateOf<Assignment?>(null) }
    var creating by remember { mutableStateOf(false) }
    val p = env.policy
    val g = env.grading
    val canManage = p.can(Perm.ASSIGNMENTS_MANAGE, course.id)
    val list = g.assignmentsOf(course.id, includeArchived = tab == "archive").filter { (tab == "archive") == it.archived }

    Column(Modifier.fillMaxSize()) {
        SwHeader("سنجش", "تکلیف و نمره") { if (canManage) SwButton("تکلیف جدید", { creating = true }) }
        SwTabs(listOf("list" to "تکلیف‌ها", "stats" to "آمار", "archive" to "بایگانی"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                if (courses.size > 1) item { SwSelectField("دوره", course.title, { pick = true }) }
                if (tab == "stats") {
                    if (!p.can(Perm.GRADES_VIEW, course.id)) item { SwNoAccess(PermCatalog.label(Perm.GRADES_VIEW)) }
                    else {
                        val avg = g.averageOf(course.id)
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                SwRing((avg ?: 0f) / g.maxScore, avg?.let { String.format(java.util.Locale.US, "%.1f", it).toFa() } ?: "—")
                                Column { SwText("میانگین نمره‌ها", SwType.Title); SwText("از ${g.maxScore.toInt().fa()}", SwType.Small, Sw.InkMuted) }
                            }
                        }
                        swBlock("توزیع نمره‌ها") { SwBars(g.distribution(course.id), listOf("۰–۴", "۴–۸", "۸–۱۲", "۱۲–۱۶", "۱۶–۲۰")) }
                        swBlock("میانگین دانشجویان") {
                            course.studentIds.mapNotNull { env.school.user(it) }.forEach { s ->
                                SwProgressRow(s.name, g.averageOf(course.id, s.id)?.let { String.format(java.util.Locale.US, "%.1f", it).toFa() } ?: "—", (g.averageOf(course.id, s.id) ?: 0f) / g.maxScore)
                            }
                        }
                    }
                } else {
                    if (list.isEmpty()) item { SwEmpty(if (tab == "archive") "بایگانی خالی است" else "تکلیفی تعریف نشده", "تکلیف‌های این دوره اینجا نمایش داده می‌شود.") }
                    list.forEach { a ->
                        item(key = a.id) {
                            SwCard(onClick = { open = a.id }) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        SwText(a.title, SwType.Title, modifier = Modifier.weight(1f))
                                        SwText(a.due?.let { "مهلت: " + fmtJalaliShort(it) } ?: "بدون مهلت", SwType.Label, Sw.InkMuted)
                                    }
                                    if (a.details.isNotBlank()) SwText(a.details, SwType.Small, Sw.InkMuted, maxLines = 2)
                                    SwProgressRow("نمره‌گذاری", "${g.gradedCount(a.id).fa()} از ${course.studentIds.size.fa()}", g.gradedCount(a.id).toFloat() / course.studentIds.size.coerceAtLeast(1))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (pick) SwPicker("دوره", courses.map { PickItem(it.id, it.title, it.room) }, courseId, { courseId = it; pick = false }, { pick = false })
    if (creating) AssignmentForm(env, course, null) { creating = false }
    form?.let { AssignmentForm(env, course, it) { form = null } }
    val a = g.assignments.firstOrNull { it.id == open && it.courseId == course.id }
    if (a != null) GradeSheet(env, course, a, canManage, { form = a; open = null }) { open = null }
}

@Composable
private fun AssignmentForm(env: StaffEnv, course: Course, a: Assignment?, onClose: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf(a?.title ?: "") }
    var details by remember { mutableStateOf(a?.details ?: "") }
    var due by remember { mutableStateOf(a?.due?.let { Jalali.format(it) } ?: "") }
    val dueDate = if (due.isBlank()) null else Jalali.parse(due)
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(if (a == null) "تکلیف جدید — ${course.title}" else "ویرایش تکلیف", SwType.Heading)
            SwField("عنوان", title, { title = it })
            SwField("توضیحات", details, { details = it }, singleLine = false)
            SwJalaliField("مهلت تحویل", due, { due = it }, optional = true)
            SwButton("ذخیره", {
                if (due.isNotBlank() && dueDate == null) toast("تاریخ مهلت معتبر نیست")
                else {
                    val err = if (a == null) env.grading.addAssignment(course.id, title, details, dueDate, null, env.me.name)
                    else env.grading.updateAssignment(a.id, title, details, dueDate)
                    if (err != null) toast(err) else { toast("ذخیره شد"); onClose() }
                }
            }, Modifier.fillMaxWidth())
            if (a != null) SwButton("بایگانی تکلیف", {
                val err = env.grading.archive(a.id, env.me.name)
                if (err != null) toast(err) else { toast("بایگانی شد"); onClose() }
            }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
        }
    }
}

@Composable
private fun GradeSheet(env: StaffEnv, course: Course, a: Assignment, canManage: Boolean, onEdit: () -> Unit, onClose: () -> Unit) {
    val p = env.policy
    var student by remember { mutableStateOf<String?>(null) }
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SwText(a.title, SwType.Heading, modifier = Modifier.weight(1f))
                if (canManage && !a.archived) SwButton("ویرایش", onEdit, kind = BtnKind.Text)
            }
            if (!p.can(Perm.GRADES_RECORD, course.id) && !p.can(Perm.GRADES_VIEW, course.id)) SwNoAccess(PermCatalog.label(Perm.GRADES_RECORD))
            else course.studentIds.mapNotNull { env.school.user(it) }.forEach { s ->
                val e = env.grading.gradeOf(a.id, s.id)
                SwCard(onClick = { student = s.id }) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SwStaffAvatar(s.name, size = 32.dp)
                        Column(Modifier.weight(1f)) {
                            SwText(s.name, SwType.Title, maxLines = 1)
                            if (e?.edited == true) SwText("ویرایش‌شده · نسخه ${e.version.fa()}", SwType.Label, Sw.Caution)
                        }
                        when {
                            e == null -> SwStatus("ثبت‌نشده", Tone.Neutral)
                            e.score != null -> SwStatus((if (e.score % 1f == 0f) e.score.toInt().toString() else String.format(java.util.Locale.US, "%.2f", e.score)).toFa(), Tone.Accent)
                            e.done -> SwStatus("تحویل شد", Tone.Positive)
                            else -> SwStatus("تحویل نشد", Tone.Negative)
                        }
                    }
                }
            }
        }
    }
    val sid = student
    if (sid != null) EntrySheet(env, course, a, sid) { student = null }
}

@Composable
private fun EntrySheet(env: StaffEnv, course: Course, a: Assignment, sid: String, onClose: () -> Unit) {
    val toast = LocalToast.current
    val e = env.grading.gradeOf(a.id, sid)
    val canRecord = env.policy.can(Perm.GRADES_RECORD, course.id)
    val canEdit = env.policy.can(Perm.GRADES_EDIT, course.id)
    var score by remember { mutableStateOf(e?.score?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "") }
    var done by remember { mutableStateOf(e?.done ?: true) }
    var note by remember { mutableStateOf(e?.note ?: "") }
    var reason by remember { mutableStateOf("") }
    val allowed = if (e == null) canRecord else canEdit
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(env.school.user(sid)?.name ?: sid, SwType.Heading)
            SwField("نمره (از ${env.grading.maxScore.toInt().fa()})", score, { score = normalizeFa(it) }, mono = true, placeholder = "خالی = بدون نمره")
            SwSwitchRow("تکلیف تحویل شد", done) { done = it }
            SwField("یادداشت", note, { note = it })
            if (e != null) SwField("دلیل ویرایش (الزامی)", reason, { reason = it })
            if (e?.history?.isNotEmpty() == true) SwText("نسخه‌های قبلی: ${e.history.size.fa()}", SwType.Label, Sw.InkMuted)
            if (!allowed) SwNoAccess(PermCatalog.label(if (e == null) Perm.GRADES_RECORD else Perm.GRADES_EDIT))
            else SwButton(if (e == null) "ثبت نمره" else "ثبت ویرایش", {
                val sc = if (score.isBlank()) null else score.toFloatOrNull()
                if (score.isNotBlank() && sc == null) toast("نمره عدد معتبر نیست")
                else {
                    val err = if (e == null) env.grading.record(a.id, sid, sc, done, note, env.me.name)
                    else env.grading.edit(a.id, sid, sc, done, note, reason, env.me.name)
                    if (err != null) toast(err) else { toast("ثبت شد"); onClose() }
                }
            }, Modifier.fillMaxWidth())
        }
    }
}

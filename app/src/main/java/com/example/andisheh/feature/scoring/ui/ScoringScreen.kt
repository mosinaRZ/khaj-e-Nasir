package com.example.andisheh.feature.scoring.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.fmtJalaliShort
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.Course
import com.example.andisheh.feature.scoring.model.BoardRange
import com.example.andisheh.feature.scoring.model.ScoreRow
import com.example.andisheh.feature.scoring.model.ScoreSource

/* ═════════════════════════ امتیاز و رتبه‌بندی ═════════════════════════
 * ثبت دستی (scores.give) برای چند دانشجو با قالب‌های سریع؛ منفی دلیل می‌خواهد و ضریب رویداد روی مثبت اعمال می‌شود.
 * خنثی‌سازی ردیف (scores.reverse) رکورد جبرانی می‌سازد، ردیف را حذف نمی‌کند. جدول رتبه با leaderboard.view.
 */

@Composable
internal fun ScoringScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    val courses = env.courses(Perm.SCORES_GIVE, Perm.SCORES_VIEW, Perm.SCORES_REVERSE, Perm.LEADERBOARD_VIEW)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.SCORES_VIEW)) }; return }
    var courseId by remember { mutableStateOf(route.courseId?.takeIf { id -> courses.any { it.id == id } } ?: courses.first().id) }
    val course = courses.first { it.id == courseId }
    var tab by remember { mutableStateOf(if (p.can(Perm.LEADERBOARD_VIEW, course.id) || p.has(Perm.LEADERBOARD_VIEW)) "board" else "ledger") }
    var range by remember { mutableStateOf(BoardRange.TERM) }
    var pick by remember { mutableStateOf(false) }
    var giving by remember { mutableStateOf(false) }
    var reversing by remember { mutableStateOf<ScoreRow?>(null) }
    val canGive = p.can(Perm.SCORES_GIVE, course.id)
    val sc = env.scoring

    Column(Modifier.fillMaxSize()) {
        SwHeader("سنجش", "امتیاز و رتبه‌بندی") { if (canGive) SwButton("ثبت امتیاز", { giving = true }) }
        SwTabs(listOf("board" to "جدول رتبه", "ledger" to "دفتر امتیاز"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                if (courses.size > 1) item { SwSelectField("دوره", course.title, { pick = true }) }
                val ev = sc.activeEvents(course.id)
                if (ev.isNotEmpty()) item {
                    SwCard(tint = true) { Column(Modifier.padding(12.dp)) {
                        ev.forEach { SwText("رویداد فعال: ${it.title} (ضریب ×${sc.multiplier(course.id).toString().toFa()})", SwType.Small) }
                    } }
                }
                if (tab == "board") {
                    if (!(p.can(Perm.LEADERBOARD_VIEW, course.id) || p.has(Perm.LEADERBOARD_VIEW))) item { SwNoAccess(PermCatalog.label(Perm.LEADERBOARD_VIEW)) }
                    else {
                        item { SwTagRow { BoardRange.values().forEach { r -> SwTag(r.label, selected = range == r, onClick = { range = r }) } } }
                        val rows = sc.leaderboard(range, course.id)
                        item { SwText("میانگین: ${sc.average(rows).toInt().fa()} امتیاز", SwType.Small, Sw.InkMuted) }
                        if (rows.isEmpty()) item { SwEmpty("هنوز امتیازی نیست", "با ثبت حضور و تکلیف یا امتیاز دستی جدول ساخته می‌شود.") }
                        rows.forEach { r ->
                            item(key = r.studentId) {
                                SwCard(selected = r.rank <= 3) {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SwText(r.rank.fa(), SwType.Heading, if (r.rank <= 3) Sw.Accent else Sw.InkMuted, Modifier.width(32.dp))
                                        SwText(r.name, SwType.Title, modifier = Modifier.weight(1f), maxLines = 1)
                                        SwText(r.total.fa(), SwType.Mono)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (!p.can(Perm.SCORES_VIEW, course.id)) item { SwNoAccess(PermCatalog.label(Perm.SCORES_VIEW)) }
                    else {
                        val rows = sc.ledger(course.id)
                        if (rows.isEmpty()) item { SwEmpty("دفتر خالی است", "ردیف‌های امتیاز اینجا نمایش داده می‌شود.") }
                        rows.forEach { r ->
                            item(key = r.id) {
                                SwCard {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            SwText(env.school.user(r.studentId)?.name ?: r.studentId, SwType.Title, maxLines = 1)
                                            SwText("${r.reason.ifBlank { "—" }} · ${r.source.label} · ${fmtJalaliShort(r.date)}", SwType.Label, Sw.InkMuted, maxLines = 2)
                                            if (r.reversed) SwText("خنثی‌شده", SwType.Label, Sw.Negative)
                                        }
                                        SwText((if (r.delta > 0) "+" else "") + r.delta.fa(), SwType.Heading, if (r.delta >= 0) Sw.Positive else Sw.Negative)
                                        if (!r.reversed && r.source != ScoreSource.REVERSAL && p.can(Perm.SCORES_REVERSE, course.id)) SwButton("خنثی", { reversing = r }, kind = BtnKind.Text)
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
    if (giving) GiveSheet(env, course) { giving = false }
    reversing?.let { r -> ReverseSheet(env, r) { reversing = null } }
}

@Composable
private fun GiveSheet(env: StaffEnv, course: Course, onClose: () -> Unit) {
    val toast = LocalToast.current
    val picked = remember { mutableStateListOf<String>() }
    var delta by remember { mutableStateOf(5) }
    var reason by remember { mutableStateOf("") }
    val eff = env.scoring.effective(course.id, delta)
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("ثبت امتیاز — ${course.title}", SwType.Heading)
            SwTagRow { env.scoring.templates.forEach { t -> SwTag("${t.title} ${t.delta.fa()}", onClick = { delta = t.delta; if (reason.isBlank()) reason = t.title }) } }
            SwStepperNumber("مقدار (منفی = کسر)", delta, { delta = it }, min = -50, max = 50, step = 1)
            if (eff != delta) SwText("با ضریب رویداد: ${eff.fa()} امتیاز", SwType.Small, Sw.Accent)
            SwField(if (delta < 0) "دلیل (الزامی)" else "دلیل (اختیاری)", reason, { reason = it })
            SwText("دانشجویان (${picked.size.fa()} انتخاب)", SwType.Label, Sw.InkMuted)
            SwTagRow {
                SwTag("همه", selected = picked.size == course.studentIds.size, onClick = { if (picked.size == course.studentIds.size) picked.clear() else { picked.clear(); picked.addAll(course.studentIds) } })
                course.studentIds.mapNotNull { env.school.user(it) }.forEach { s ->
                    SwTag(s.name, selected = s.id in picked, onClick = { if (s.id in picked) picked.remove(s.id) else picked.add(s.id) })
                }
            }
            SwButton("ثبت", {
                val err = env.scoring.give(course.id, picked.toList(), delta, reason, env.me.name)
                if (err != null) toast(err) else { toast("امتیاز ثبت شد"); onClose() }
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReverseSheet(env: StaffEnv, r: ScoreRow, onClose: () -> Unit) {
    val toast = LocalToast.current
    var reason by remember { mutableStateOf("") }
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("خنثی‌سازی ${r.delta.fa()} امتیاز", SwType.Heading)
            SwText("یک ردیف جبرانی ساخته می‌شود؛ ردیف اصلی حذف نمی‌شود.", SwType.Small, Sw.InkMuted)
            SwField("دلیل (الزامی)", reason, { reason = it })
            SwButton("خنثی‌سازی", {
                val err = env.scoring.reverse(r.id, reason, env.me.name)
                if (err != null) toast(err) else { toast("خنثی شد"); onClose() }
            }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
        }
    }
}

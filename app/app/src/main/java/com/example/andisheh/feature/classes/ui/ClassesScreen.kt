package com.example.andisheh.feature.classes.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.LocalStaffNav
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.dayRelative
import com.example.andisheh.core.common.fmtJalaliShort
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.CourseStatus
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.feature.sessions.model.SessionState

/* ═════════════════════════ دوره‌های من (فهرست) ═════════════════════════
 * فقط دوره‌هایی که مجوز courses.view کاربر پوشش می‌دهد (دامنه‌ی O همه؛ C همان دوره‌ها؛ S دوره‌های خودش).
 * جست‌وجو، فیلتر وضعیت، کارت با پیشرفت جلسه‌ها، پر بودن ظرفیت و جلسه‌ی بعدی.
 */

@Composable
internal fun ClassesScreen(env: StaffEnv, route: StaffRoute) {
    val nav = LocalStaffNav.current
    var q by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<CourseStatus?>(null) }
    val all = env.courses(Perm.COURSES_VIEW)
    val list = all.filter { c ->
        (status == null || c.status == status) &&
            (q.isBlank() || c.title.contains(normalizeFa(q).trim()) || (env.school.user(c.teacherId)?.name ?: "").contains(normalizeFa(q).trim()))
    }
    Column(Modifier.fillMaxSize()) {
        SwHeader("آموزش", "دوره‌ها")
        Box(Modifier.weight(1f)) {
            SwList {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwField("جست‌وجو", q, { q = it }, placeholder = "عنوان دوره یا نام استاد")
                        SwTagRow {
                            SwTag("همه ${all.size.fa()}", selected = status == null, onClick = { status = null })
                            CourseStatus.values().filter { s -> all.any { it.status == s } }.forEach { s ->
                                SwTag("${s.label} ${all.count { it.status == s }.fa()}", selected = status == s, onClick = { status = if (status == s) null else s })
                            }
                        }
                    }
                }
                if (list.isEmpty()) item { SwEmpty("دوره‌ای پیدا نشد", "دوره‌های مجاز برای شما یا فیلتر فعلی نتیجه‌ای ندارد.") }
                list.forEach { c ->
                    item(key = c.id) { CourseCard(env, c) { nav.open(StaffRoute(Routes.CLASS_DETAIL, courseId = c.id)) } }
                }
            }
        }
    }
}

@Composable
private fun CourseCard(env: StaffEnv, c: Course, onClick: () -> Unit) {
    val next = env.sessions.nextOf(listOf(c))
    SwCard(onClick = onClick) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText(c.title, SwType.Heading, maxLines = 2)
                    SwText("${c.category} · ${env.school.user(c.teacherId)?.name ?: "—"}", SwType.Small, Sw.InkMuted, maxLines = 1)
                }
                SwStatus(c.status.label, c.status.tone)
            }
            SwText("${c.days.joinToString("، ") { WEEK[it] }} · ${c.slot.format()} · ${c.room}", SwType.Small)
            SwProgressRow("جلسه‌ها", "${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio)
            SwProgressRow("ظرفیت", "${c.studentIds.size.fa()} از ${c.capacity.fa()}", c.fillRatio, if (c.fillRatio >= 1f) Sw.Caution else Sw.Accent)
            if (next != null) SwText("بعدی: ${dayRelative(next.date)} ${next.slot.format()}", SwType.Label, Sw.Accent)
        }
    }
}

/* ═════════════════════════ جزئیات دوره ═════════════════════════ */

@Composable
internal fun ClassDetailScreen(env: StaffEnv, route: StaffRoute) {
    val nav = LocalStaffNav.current
    val c = env.school.course(route.courseId)
    if (c == null) { Column(Modifier.padding(16.dp)) { SwEmpty("دوره پیدا نشد", "ممکن است حذف یا بایگانی شده باشد.") }; return }
    if (!env.policy.can(Perm.COURSES_VIEW, c.id) && !(env.policy.canSelf(Perm.COURSES_VIEW) && (env.me.userId in c.studentIds || c.teacherId == env.me.userId))) {
        Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalogLabel) }; return
    }
    var tab by remember(c.id) { mutableStateOf(route.tab ?: "overview") }
    val p = env.policy
    val occs = env.sessions.occurrencesOf(c)
    val teacher = env.school.user(c.teacherId)
    val monitor = env.school.user(c.monitorId)

    Column(Modifier.fillMaxSize()) {
        SwHeader(c.category, c.title)
        SwTabs(listOf("overview" to "نمای کلی", "students" to "دانشجویان", "sessions" to "جلسه‌ها"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                when (tab) {
                    "students" -> {
                        val canAtt = p.can(Perm.ATTENDANCE_VIEW, c.id) || p.can(Perm.ATTENDANCE_RECORD, c.id)
                        val canScore = p.can(Perm.SCORES_VIEW, c.id)
                        item { SwText("${c.studentIds.size.fa()} دانشجو${if (!canAtt) " · درصد حضور نیازمند مجوز حضور و غیاب است" else ""}", SwType.Small, Sw.InkMuted) }
                        c.studentIds.mapNotNull { env.school.user(it) }.forEach { s ->
                            item(key = s.id) {
                                SwCard {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SwStaffAvatar(s.name)
                                        Column(Modifier.weight(1f)) {
                                            SwText(s.name + if (s.id == c.monitorId) " · مبصر" else "", SwType.Title, maxLines = 1)
                                            val rate = if (canAtt) env.attendance.rateOf(c.id, s.id) else null
                                            SwText(
                                                listOfNotNull(
                                                    rate?.let { "حضور ${(it * 100).toInt().fa()}٪" },
                                                    if (canScore) "امتیاز ${c.scoreOf(s.id).fa()}" else null,
                                                ).joinToString(" · ").ifBlank { "—" },
                                                SwType.Label, Sw.InkMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "sessions" -> {
                        if (occs.isEmpty()) item { SwEmpty("جلسه‌ای ثبت نشده", "برنامه‌ی جلسه‌ها پس از ساخت دوره اینجا می‌آید.") }
                        occs.forEach { o ->
                            item(key = o.id) {
                                SwAgendaRow(
                                    time = fmtJalaliShort(o.date), title = o.title + if (o.topic.isNotBlank()) " — ${o.topic}" else "",
                                    subtitle = "${o.slot.format()} · ${o.room} · ${o.mode.label}", tone = o.state.tone, trailing = o.state.label,
                                    highlight = o.state == SessionState.IN_PROGRESS,
                                    onClick = { nav.open(StaffRoute(Routes.SESSIONS, courseId = c.id, sessionId = o.id)) },
                                )
                            }
                        }
                    }
                    else -> {
                        item { SwProgressRow("پیشرفت جلسه‌ها", "${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio) }
                        item { SwProgressRow("ظرفیت", "${c.studentIds.size.fa()} از ${c.capacity.fa()}", c.fillRatio) }
                        item {
                            SwCard {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SwKv("وضعیت", c.status.label)
                                    SwKv("استاد", teacher?.name ?: "—")
                                    SwKv("مبصر", monitor?.name ?: "تعیین نشده")
                                    SwKv("برنامه", c.days.joinToString("، ") { WEEK[it] } + " · " + c.slot.format())
                                    SwKv("سالن", c.room)
                                    SwKv("شروع", fmtJalaliShort(c.startDate))
                                }
                            }
                        }
                        swBlock("دسترسی سریع") {
                            data class Q(val label: String, val show: Boolean, val route: String)
                            listOf(
                                Q("حضور و غیاب", p.can(Perm.ATTENDANCE_RECORD, c.id) || p.can(Perm.ATTENDANCE_VIEW, c.id), Routes.ATTENDANCE),
                                Q("تکلیف و نمره", p.can(Perm.ASSIGNMENTS_VIEW, c.id) || p.can(Perm.ASSIGNMENTS_MANAGE, c.id), Routes.GRADING),
                                Q("آزمون‌ها", p.can(Perm.EXAMS_VIEW, c.id) || p.can(Perm.EXAMS_MANAGE, c.id), Routes.EXAMS),
                                Q("امتیاز", p.can(Perm.SCORES_VIEW, c.id) || p.can(Perm.SCORES_GIVE, c.id), Routes.SCORING),
                                Q("کلاس آنلاین", p.can(Perm.LIVE_HOST, c.id), Routes.LIVE),
                                Q("اطلاعیه", p.can(Perm.ANNOUNCEMENTS_MANAGE, c.id), Routes.ANNOUNCE),
                            ).filter { it.show }.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { q -> SwButton(q.label, { nav.open(StaffRoute(q.route, courseId = c.id)) }, Modifier.weight(1f), kind = BtnKind.Secondary) }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val PermCatalogLabel = "مشاهده‌ی دوره‌ها"

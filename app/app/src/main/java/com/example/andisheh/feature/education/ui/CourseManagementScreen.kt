package com.example.andisheh.feature.education.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwFab
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwProgress
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.AttendanceMark
import com.example.andisheh.core.model.CATEGORIES
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.CourseStatus
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.ScoreEvent
import com.example.andisheh.core.model.ScoreTrigger
import com.example.andisheh.core.model.Session
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.TEACHING_DAYS
import com.example.andisheh.core.model.TimeSlot
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.core.model.fmtMult
import com.example.andisheh.core.model.generateSessions
import com.example.andisheh.core.model.log
import com.example.andisheh.core.model.rescheduled
import java.time.LocalDate
import com.example.andisheh.core.designsystem.SwMenu
import com.example.andisheh.core.designsystem.SwMenuItem
import com.example.andisheh.core.designsystem.SwTabBottomPad
import com.example.andisheh.core.designsystem.swBg

private enum class SortMode(val label: String) {
    DEFAULT("پیش‌فرض"), NAME("بر اساس نام"), FILL("بر اساس پر بودن ظرفیت"), PROGRESS("بر اساس پیشرفت دوره")
}

private val courseTabs = listOf(
    "info" to "اطلاعات", "members" to "اعضا", "staff" to "استاد و مبصر",
    "sessions" to "جلسات", "score" to "امتیاز", "activity" to "فعالیت",
)

private fun signed(n: Int) = (if (n > 0) "+" else "") + n.fa()

/* ═════════════════════════ Screen ═════════════════════════ */

@Composable
internal fun CourseManagementScreen(store: SchoolStore, modifier: Modifier = Modifier) {
    var statusFilter by remember { mutableStateOf<CourseStatus?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.DEFAULT) }
    var menuOpen by remember { mutableStateOf(false) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }

    val filtered by remember {
        derivedStateOf {
            val q = normalizeFa(query.trim())
            val list = store.courses.filter { c ->
                if (statusFilter != null && c.status != statusFilter) return@filter false
                if (q.isEmpty()) return@filter true
                val teacher = store.user(c.teacherId)?.name ?: ""
                if (q.startsWith("مدرس:")) return@filter normalizeFa(teacher).contains(q.removePrefix("مدرس:").trim())
                normalizeFa(c.title).contains(q) || normalizeFa(teacher).contains(q) ||
                    normalizeFa(c.category).contains(q) || normalizeFa(c.room).contains(q)
            }
            when (sort) {
                SortMode.DEFAULT -> list
                SortMode.NAME -> list.sortedBy { it.title }
                SortMode.FILL -> list.sortedByDescending { it.fillRatio }
                SortMode.PROGRESS -> list.sortedByDescending { it.sessionRatio }
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SwHeader("آموزشگاه هوشمند اندیشه — پنل رییس", "مدیریت دوره‌ها") {
                Box {
                    SwIconButton(Icons.Default.MoreVert, "مرتب‌سازی") { menuOpen = true }
                    SwMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                        SortMode.entries.forEach { m ->
                            SwMenuItem(label = m.label, selected = m == sort, onClick = { sort = m; menuOpen = false })
                        }
                        SwMenuItem(
                            label = "نمایش همه دوره‌ها",
                            onClick = { statusFilter = null; query = ""; sort = SortMode.DEFAULT; menuOpen = false },
                        )
                    }
                }
            }

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SwTabBottomPad)) {
                item {
                    val running = store.courses.filter { !it.paused && it.status != CourseStatus.ENDED }
                    val studentCount = running.flatMap { it.studentIds }.toSet().size
                    val avg = if (running.isEmpty()) 0 else (running.map { it.fillRatio }.average() * 100).toInt()
                    val liveEvents = store.events.count { e -> e.enabled && !today.isBefore(e.start) && !today.isAfter(e.end) }
                    SwStatRow(
                        listOf(
                            running.size.fa() to "دوره فعال",
                            studentCount.fa() to "دانشجوی فعال",
                            "٪${avg.fa()}" to "میانگین پر بودن",
                            liveEvents.fa() to "رویداد امتیاز",
                        )
                    )
                }

                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwField("جستجو", query, { query = it }, placeholder = "نام دوره، مدرس یا مدرس:نادری")
                        SwTagRow {
                            SwText("توکن‌ها", SwType.Label, Sw.InkMuted)
                            listOf("مدرس:نادری", "مدرس:راد", "ریاضی").forEach { t -> SwTag(t, onClick = { query = t }) }
                        }
                        SwTagRow {
                            SwText("وضعیت", SwType.Label, Sw.InkMuted)
                            SwTag("همه (${store.courses.size.fa()})", selected = statusFilter == null, onClick = { statusFilter = null })
                            CourseStatus.entries.forEach { st ->
                                val n = store.courses.count { it.status == st }
                                SwTag("${st.label} (${n.fa()})", selected = statusFilter == st, onClick = { statusFilter = st })
                            }
                        }
                    }
                }

                item { SwSectionTitle("دوره‌های آموزشگاه", "${filtered.size.fa()} دوره", Modifier.padding(horizontal = 16.dp)) }

                if (filtered.isEmpty()) {
                    item {
                        Box(Modifier.padding(16.dp)) {
                            SwEmpty("دوره‌ای با این فیلتر یافت نشد", "عبارت جستجو یا فیلتر فعال را تغییر دهید.", "پاک کردن فیلترها") {
                                statusFilter = null; query = ""
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { c ->
                        val st = c.status
                        Column {
                            Column(
                                Modifier.fillMaxWidth().clickable { detailId = c.id }.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        Modifier.size(40.dp).swBg(Sw.AccentTint).border(1.dp, Sw.Hairline, SwShape),
                                        contentAlignment = Alignment.Center,
                                    ) { SwText(c.title.take(1), SwType.Title, Sw.AccentDeep) }
                                    Column(Modifier.weight(1f)) {
                                        SwText(c.title, SwType.Title, maxLines = 1)
                                        SwText("${store.user(c.teacherId)?.name ?: "—"} • ${c.room}", SwType.Small, Sw.InkMuted, maxLines = 1)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        SwStatus(st.label, st.tone)
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.InkMuted)
                                    }
                                }
                                SwTagRow {
                                    SwTag(c.category)
                                    SwTag(c.days.joinToString("، ") { WEEK[it] })
                                    SwTag(c.slot.format())
                                    if (!c.registrationOpen) SwTag("ثبت‌نام بسته")
                                }
                                SwProgressRow("ظرفیت", "${c.studentIds.size.fa()}/${c.capacity.fa()} نفر", c.fillRatio, st.tone.color)
                                SwProgressRow("پیشرفت", "جلسه ${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio)
                            }
                            SwDivider()
                        }
                    }
                }
            }
        }

        SwFab("افزودن دوره", Icons.Default.Add, { showCreate = true }, Modifier.align(Alignment.BottomStart).padding(16.dp))
    }

    val detail = detailId?.let { store.course(it) }
    if (detail != null) {
        CourseDetailSheet(store, detail.id, onClose = { detailId = null }, onEdit = { editId = detail.id })
    }
    if (showCreate) CourseFormDialog(store, null) { showCreate = false }
    editId?.let { id -> store.course(id)?.let { c -> CourseFormDialog(store, c) { editId = null } } }
}

/* ═════════════════════════ Detail sheet ═════════════════════════ */

@Composable
private fun CourseDetailSheet(store: SchoolStore, courseId: String, onClose: () -> Unit, onEdit: () -> Unit) {
    val c = store.course(courseId) ?: return
    var heightIdx by remember { mutableStateOf(2) }
    var tab by remember { mutableStateOf("info") }
    val screenH = LocalConfiguration.current.screenHeightDp

    SwSheet(onDismiss = onClose) {
        Row(
            Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwSegmented(listOf("خلاصه", "نیمه", "کامل"), heightIdx) { heightIdx = it }
            Icon(Icons.Default.Close, "بستن", tint = Sw.Ink, modifier = Modifier.size(22.dp).clickable(onClick = onClose))
        }
        SwDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText(c.title, SwType.Heading)
            SwTagRow {
                SwStatus(c.status.label, c.status.tone)
                SwTag(c.category)
            }
        }
        SwDivider()

        if (heightIdx > 0) {
            SwTabs(courseTabs, tab) { tab = it }
            val maxH = (screenH * if (heightIdx == 1) 0.32f else 0.60f).dp
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxH).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (tab) {
                    "info" -> InfoTab(store, c, onEdit)
                    "members" -> MembersTab(store, c)
                    "staff" -> StaffTab(store, c)
                    "sessions" -> SessionsTab(store, c)
                    "score" -> ScoreTab(store, c)
                    "activity" -> {
                        if (c.audit.isEmpty()) SwText("فعالیتی ثبت نشده است.", SwType.Small, Sw.InkMuted)
                        c.audit.forEach { SwCard { Box(Modifier.padding(12.dp)) { SwText(it, SwType.Small) } } }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun KeyValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SwText(label, SwType.Label, Sw.InkMuted)
        SwText(value, SwType.Small)
    }
}

/* ───────── Info ───────── */

@Composable
private fun InfoTab(store: SchoolStore, c: Course, onEdit: () -> Unit) {
    val toast = LocalToast.current
    SwCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyValue("مدرس", store.user(c.teacherId)?.name ?: "—")
            KeyValue("مبصر", store.user(c.monitorId)?.name ?: "تعیین نشده")
            KeyValue("زمان برگزاری", c.slot.format())
            KeyValue("مکان", c.room)
            KeyValue("بازه برگزاری", "${Jalali.format(c.firstDate)} تا ${Jalali.format(c.lastDate)}")
            SwTagRow { c.days.forEach { SwTag(WEEK[it], selected = true) } }
        }
    }
    SwCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwProgressRow("ظرفیت", "${c.studentIds.size.fa()} از ${c.capacity.fa()} نفر", c.fillRatio, c.status.tone.color)
            SwProgressRow("پیشرفت دوره", "جلسه ${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SwButton("ویرایش دوره", onEdit, Modifier.weight(1f), BtnKind.Primary)
        SwButton(if (c.paused) "ازسرگیری" else "توقف دوره", {
            if (c.paused) {
                val problems = store.conflictMessages(c.copy(paused = false), checkStudents = true)
                if (problems.isNotEmpty()) { toast("ازسرگیری ممکن نیست: ${problems.first()}"); return@SwButton }
            }
            store.updateCourse(c.id) { it.copy(paused = !it.paused).log(if (it.paused) "دوره از سر گرفته شد • هم‌اکنون" else "دوره توسط رییس متوقف شد • هم‌اکنون") }
        }, Modifier.weight(1f), BtnKind.Secondary)
    }
    SwButton(
        if (c.registrationOpen) "بستن ثبت‌نام" else "بازکردن ثبت‌نام",
        { store.updateCourse(c.id) { it.copy(registrationOpen = !it.registrationOpen).log(if (it.registrationOpen) "ثبت‌نام بسته شد • هم‌اکنون" else "ثبت‌نام باز شد • هم‌اکنون") } },
        Modifier.fillMaxWidth(), BtnKind.Secondary,
    )
}

/* ───────── Members + conflict check ───────── */

@Composable
private fun MembersTab(store: SchoolStore, c: Course) {
    val toast = LocalToast.current
    SwText("ظرفیت: ${c.studentIds.size.fa()} از ${c.capacity.fa()} نفر", SwType.Small, Sw.InkMuted)
    if (c.studentIds.isEmpty()) SwText("هنوز دانشجویی ثبت‌نام نکرده است.", SwType.Small, Sw.InkMuted)
    c.studentIds.mapNotNull { store.user(it) }.forEach { s ->
        SwCard {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText(s.name, SwType.Title)
                    SwTagRow {
                        if (c.monitorId == s.id) SwTag("مبصر", selected = true)
                        SwTag("امتیاز ${signed(c.scoreOf(s.id))}")
                    }
                }
                SwButton("حذف", { store.unenroll(s.id, c.id) }, kind = BtnKind.Danger)
            }
        }
    }

    SwDivider()
    SwText("افزودن دانشجو (با بررسی تداخل)", SwType.Title)
    val blocked = when {
        c.paused -> "دوره متوقف است"
        !c.registrationOpen -> "ثبت‌نام دوره بسته است"
        c.studentIds.size >= c.capacity -> "ظرفیت دوره تکمیل است"
        else -> null
    }
    if (blocked != null) SwText("افزودن غیرفعال است: $blocked.", SwType.Label, Sw.Caution)

    val candidates = store.students().filter { it.id !in c.studentIds }
    if (candidates.isEmpty()) SwText("دانشجوی دیگری برای افزودن نیست.", SwType.Small, Sw.InkMuted)
    candidates.forEach { s ->
        val clashes = store.studentClashes(s.id, c)
        val reason = blocked ?: clashes.firstOrNull()?.let { "تداخل با «${it.title}» (${it.days.joinToString("،") { d -> WEEK[d] }} ${it.slot.format()})" }
        Row(
            Modifier.fillMaxWidth().border(1.dp, Sw.Hairline, SwShape).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(s.name, SwType.Body)
                if (reason != null) SwText(reason, SwType.Label, Sw.Negative) else SwStatus("بدون تداخل", Tone.Positive)
            }
            SwButton("افزودن", { toast(store.enroll(s.id, c.id) ?: "${s.name} افزوده شد") }, enabled = reason == null)
        }
    }
}

/* ───────── Staff (teacher + monitor) ───────── */

@Composable
private fun StaffTab(store: SchoolStore, c: Course) {
    val toast = LocalToast.current
    val teacher = store.user(c.teacherId)

    SwText("مدرس فعلی", SwType.Title)
    SwCard(tint = true) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SwText(teacher?.name ?: "—", SwType.Title)
            SwText(teacher?.phone?.toFa() ?: "", SwType.Small, Sw.InkMuted)
        }
    }
    SwText("تغییر مدرس", SwType.Title)
    store.teachers().filter { it.id != c.teacherId }.forEach { t ->
        val clashes = store.teacherClashes(c.copy(teacherId = t.id))
        val reason = clashes.firstOrNull()?.let { "تداخل با «${it.title}»" }
        Row(
            Modifier.fillMaxWidth().border(1.dp, Sw.Hairline, SwShape).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(t.name, SwType.Body)
                if (reason != null) SwText(reason, SwType.Label, Sw.Negative) else SwStatus("آزاد در این زمان", Tone.Positive)
            }
            SwButton("تعیین", {
                store.updateCourse(c.id) { it.copy(teacherId = t.id).log("تغییر مدرس به ${t.name} • هم‌اکنون") }
                toast("مدرس دوره به ${t.name} تغییر کرد")
            }, enabled = reason == null)
        }
    }

    SwDivider()
    SwText("مبصر کلاس", SwType.Title)
    SwText("مبصر باید از دانشجویان همین دوره باشد.", SwType.Small, Sw.InkMuted)
    if (c.studentIds.isEmpty()) SwText("ابتدا دانشجو به دوره اضافه کنید.", SwType.Label, Sw.Caution)
    SwTagRow {
        SwTag("بدون مبصر", selected = c.monitorId == null, onClick = {
            store.updateCourse(c.id) { it.copy(monitorId = null).log("مبصر حذف شد • هم‌اکنون") }
        })
        c.studentIds.mapNotNull { store.user(it) }.forEach { s ->
            SwTag(s.name, selected = c.monitorId == s.id, onClick = {
                store.updateCourse(c.id) { it.copy(monitorId = s.id).log("مبصر: ${s.name} • هم‌اکنون") }
            })
        }
    }
}

/* ───────── Sessions ───────── */

private fun sessionClashes(store: SchoolStore, c: Course, date: LocalDate, exceptSessionId: String?): List<String> {
    val out = mutableListOf<String>()
    store.courses.forEach { o ->
        if (o.paused) return@forEach
        val hit = o.sessions.any {
            it.status != SessionStatus.CANCELLED && it.date == date && !(o.id == c.id && it.id == exceptSessionId)
        }
        if (!hit) return@forEach
        if (o.id == c.id) { out.add("جلسه دیگری از همین دوره در این روز هست"); return@forEach }
        if (!o.slot.overlaps(c.slot)) return@forEach
        if (o.teacherId == c.teacherId) out.add("مدرس در این روز کلاس «${o.title}» دارد")
        if (o.room == c.room) out.add("مکان در این روز برای «${o.title}» رزرو است")
        val shared = o.studentIds.count { it in c.studentIds }
        if (shared > 0) out.add("${shared.fa()} دانشجو در این روز کلاس «${o.title}» دارند")
    }
    return out
}

@Composable
private fun SessionsTab(store: SchoolStore, c: Course) {
    val toast = LocalToast.current
    var attendance by remember { mutableStateOf<Session?>(null) }
    var editing by remember { mutableStateOf<Session?>(null) }
    var makeupDate by remember { mutableStateOf<LocalDate?>(null) }

    val sorted = c.sessions.sortedBy { it.date }
    SwText("${c.days.joinToString("، ") { WEEK[it] }} • ${c.slot.format()}", SwType.Small, Sw.InkMuted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        SwText("${sorted.size.fa()} جلسه برنامه‌ریزی‌شده", SwType.Label, Sw.InkMuted)
        SwButton("افزودن جبرانی", {
            makeupDate = generateSessions(c.lastDate.plusDays(1), c.days, 1, "tmp").firstOrNull()?.date ?: LocalDate.now()
        }, kind = BtnKind.Secondary, enabled = !c.paused)
    }

    sorted.forEachIndexed { i, s ->
        SwCard(tint = s.status == SessionStatus.PLANNED && sorted.firstOrNull { it.status == SessionStatus.PLANNED }?.id == s.id) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwText("جلسه ${(i + 1).fa()}${if (s.makeup) " • جبرانی" else ""}", SwType.Title)
                        SwText(Jalali.label(s.date), SwType.Small, Sw.InkMuted)
                        if (s.note.isNotBlank()) SwText(s.note, SwType.Label, Sw.InkMuted)
                    }
                    SwStatus(s.status.label, s.status.tone)
                }
                SwTagRow {
                    when (s.status) {
                        SessionStatus.PLANNED -> {
                            SwTag("ثبت برگزاری", enabled = !c.paused, onClick = {
                                if (c.studentIds.isEmpty()) toast("دوره دانشجو ندارد") else attendance = s
                            })
                            SwTag("ویرایش", enabled = !c.paused, onClick = { editing = s })
                            SwTag("لغو", enabled = !c.paused, onClick = {
                                store.updateCourse(c.id) { cur ->
                                    cur.copy(sessions = cur.sessions.map { x -> if (x.id == s.id) x.copy(status = SessionStatus.CANCELLED) else x })
                                        .log("لغو جلسه ${Jalali.format(s.date)} • هم‌اکنون")
                                }
                            })
                        }
                        SessionStatus.CANCELLED -> {
                            SwTag("ایجاد جبرانی", enabled = !c.paused, onClick = {
                                makeupDate = generateSessions(c.lastDate.plusDays(1), c.days, 1, "tmp").firstOrNull()?.date ?: LocalDate.now()
                            })
                            SwTag("بازگردانی", enabled = !c.paused, onClick = {
                                store.updateCourse(c.id) { cur ->
                                    cur.copy(sessions = cur.sessions.map { x -> if (x.id == s.id) x.copy(status = SessionStatus.PLANNED) else x })
                                        .log("بازگردانی جلسه ${Jalali.format(s.date)} • هم‌اکنون")
                                }
                            })
                        }
                        SessionStatus.DONE -> SwTag("امتیاز ثبت شد")
                    }
                }
            }
        }
    }

    attendance?.let { s -> AttendanceDialog(store, c, s) { attendance = null } }
    editing?.let { s -> SessionEditDialog(store, c, s) { editing = null } }
    makeupDate?.let { suggested -> MakeupDialog(store, c, suggested) { makeupDate = null } }
}

@Composable
private fun AttendanceDialog(store: SchoolStore, c: Course, s: Session, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val marks = remember { mutableStateMapOf<String, AttendanceMark>().apply { c.studentIds.forEach { put(it, AttendanceMark()) } } }
    val mult = store.multiplierFor(c.id, s.date)
    val statuses = listOf(ScoreTrigger.PRESENT, ScoreTrigger.LATE, ScoreTrigger.ABSENT)

    SwDialog("ثبت برگزاری جلسه", onDismiss, subtitle = Jalali.label(s.date)) {
        SwText("حضور و غیاب را ثبت کنید؛ امتیاز طبق قوانین خودکار محاسبه می‌شود.", SwType.Small, Sw.InkMuted)
        if (mult > 1f) SwStatus("رویداد امتیاز فعال: ضریب ${fmtMult(mult)} روی امتیازهای مثبت", Tone.Accent)
        c.studentIds.mapNotNull { store.user(it) }.forEach { u ->
            val mk = marks[u.id] ?: AttendanceMark()
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SwText(u.name, SwType.Title, modifier = Modifier.weight(1f))
                        val d = store.deltaFor(c.id, s.date, mk)
                        SwText(signed(d), SwType.Heading, if (d >= 0) Sw.Positive else Sw.Negative)
                    }
                    SwTagRow {
                        statuses.forEach { st ->
                            SwTag(st.label, selected = mk.status == st, onClick = { marks[u.id] = mk.copy(status = st) })
                        }
                        SwTag("تمرین تحویل شد", selected = mk.homework, onClick = { marks[u.id] = mk.copy(homework = !mk.homework) })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ثبت و محاسبه امتیاز", {
                store.applyAttendance(c.id, s.id, marks.toMap())
                toast("جلسه ثبت شد و امتیازها محاسبه شد")
                onDismiss()
            }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SessionEditDialog(store: SchoolStore, c: Course, s: Session, onDismiss: () -> Unit) {
    var dateText by remember { mutableStateOf(Jalali.format(s.date)) }
    var note by remember { mutableStateOf(s.note) }
    val date = Jalali.parse(dateText)
    val clashes = if (date != null) sessionClashes(store, c, date, s.id) else emptyList()
    val dayWarn = if (date != null && Jalali.weekdayIndex(date) == 6) "روز جمعه تعطیل است" else null

    SwDialog("ویرایش جلسه", onDismiss, subtitle = Jalali.label(s.date)) {
        SwField("تاریخ جدید (شمسی)", dateText, { dateText = it }, mono = true, placeholder = "1405/09/20",
            error = if (date == null) "قالب تاریخ: 1405/09/20" else dayWarn)
        SwField("یادداشت (اختیاری)", note, { note = it })
        clashes.forEach { SwText("⚠ $it", SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ذخیره", {
                val d = date ?: return@SwButton
                store.updateCourse(c.id) { cur ->
                    cur.copy(sessions = cur.sessions.map { x -> if (x.id == s.id) x.copy(date = d, note = note.trim()) else x })
                        .log("جابه‌جایی جلسه به ${Jalali.format(d)} • هم‌اکنون")
                }
                onDismiss()
            }, Modifier.weight(1f), enabled = date != null && dayWarn == null && clashes.isEmpty())
        }
    }
}

@Composable
private fun MakeupDialog(store: SchoolStore, c: Course, suggested: LocalDate, onDismiss: () -> Unit) {
    var dateText by remember { mutableStateOf(Jalali.format(suggested)) }
    var note by remember { mutableStateOf("جلسه جبرانی") }
    val date = Jalali.parse(dateText)
    val clashes = if (date != null) sessionClashes(store, c, date, null) else emptyList()
    val dayWarn = if (date != null && Jalali.weekdayIndex(date) == 6) "روز جمعه تعطیل است" else null

    SwDialog("افزودن جلسه جبرانی", onDismiss, subtitle = c.title) {
        SwField("تاریخ (شمسی)", dateText, { dateText = it }, mono = true, placeholder = "1405/09/25",
            helper = "پیشنهاد: نزدیک‌ترین روز برنامه بعد از آخرین جلسه",
            error = if (date == null) "قالب تاریخ: 1405/09/25" else dayWarn)
        SwField("یادداشت", note, { note = it })
        clashes.forEach { SwText("⚠ $it", SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("افزودن", {
                val d = date ?: return@SwButton
                store.updateCourse(c.id) { cur ->
                    val ns = Session("m" + System.currentTimeMillis().toString().takeLast(5), d, makeup = true, note = note.trim())
                    cur.copy(sessions = (cur.sessions + ns).sortedBy { it.date }).log("افزودن جلسه جبرانی ${Jalali.format(d)} • هم‌اکنون")
                }
                onDismiss()
            }, Modifier.weight(1f), enabled = date != null && dayWarn == null && clashes.isEmpty())
        }
    }
}

/* ───────── Score: rules, events, leaderboard ───────── */

private fun eventState(e: ScoreEvent, today: LocalDate): Pair<String, Tone> = when {
    !e.enabled -> "غیرفعال" to Tone.Neutral
    today.isBefore(e.start) -> "زمان‌بندی‌شده" to Tone.Accent
    today.isAfter(e.end) -> "پایان‌یافته" to Tone.Neutral
    else -> "فعال" to Tone.Positive
}

@Composable
private fun ScoreTab(store: SchoolStore, c: Course) {
    val today = remember { LocalDate.now() }
    var showEvent by remember { mutableStateOf(false) }

    SwText("قوانین امتیاز خودکار", SwType.Title)
    SwText("این قوانین برای همه دوره‌ها اعمال می‌شود و هنگام «ثبت برگزاری جلسه» محاسبه می‌شوند.", SwType.Small, Sw.InkMuted)
    store.rules.forEachIndexed { i, r ->
        SwCard(tint = r.enabled) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText(r.trigger.label, SwType.Title, if (r.enabled) Sw.Ink else Sw.InkMuted)
                    SwTag(if (r.enabled) "فعال" else "غیرفعال", selected = r.enabled, onClick = { store.rules[i] = r.copy(enabled = !r.enabled) })
                }
                SwTag("−", onClick = { store.rules[i] = r.copy(points = (r.points - 1).coerceAtLeast(-20)) })
                SwText(signed(r.points), SwType.Heading, if (r.points >= 0) Sw.Positive else Sw.Negative)
                SwTag("+", onClick = { store.rules[i] = r.copy(points = (r.points + 1).coerceAtMost(20)) })
            }
        }
    }

    SwDivider()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        SwText("رویدادهای امتیاز با ضریب", SwType.Title)
        SwButton("رویداد جدید", { showEvent = true }, kind = BtnKind.Secondary)
    }
    SwText("ضریب فقط روی امتیازهای مثبت اعمال می‌شود؛ اگر چند رویداد هم‌زمان فعال باشند، بزرگ‌ترین ضریب ملاک است.", SwType.Small, Sw.InkMuted)
    val relevant = store.events.filter { it.courseId == null || it.courseId == c.id }
    if (relevant.isEmpty()) SwText("رویدادی ثبت نشده است.", SwType.Small, Sw.InkMuted)
    relevant.forEach { e ->
        val (label, tone) = eventState(e, today)
        SwCard {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SwText("${e.title} ${fmtMult(e.multiplier)}", SwType.Title)
                        SwText("${Jalali.format(e.start)} تا ${Jalali.format(e.end)} • ${if (e.courseId == null) "همه دوره‌ها" else "این دوره"}", SwType.Label, Sw.InkMuted)
                    }
                    SwStatus(label, tone)
                }
                SwTagRow {
                    SwTag(if (e.enabled) "غیرفعال‌کردن" else "فعال‌کردن", onClick = {
                        val idx = store.events.indexOfFirst { it.id == e.id }
                        if (idx >= 0) store.events[idx] = e.copy(enabled = !e.enabled)
                    })
                    SwTag("حذف", onClick = { store.events.removeAll { it.id == e.id } })
                }
            }
        }
    }

    SwDivider()
    SwText("جدول امتیاز دانشجویان", SwType.Title)
    val board = c.studentIds.mapNotNull { store.user(it) }.map { it to c.scoreOf(it.id) }.sortedByDescending { it.second }
    if (board.isEmpty()) SwText("دانشجویی در دوره نیست.", SwType.Small, Sw.InkMuted)
    val maxScore = (board.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    board.forEachIndexed { i, (u, score) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText("${(i + 1).fa()}. ${u.name}${if (c.monitorId == u.id) " (مبصر)" else ""}", SwType.Body)
                SwText(signed(score), SwType.Label, if (score >= 0) Sw.Positive else Sw.Negative)
            }
            SwProgress((score.coerceAtLeast(0).toFloat() / maxScore))
        }
    }

    if (c.scoreLog.isNotEmpty()) {
        SwDivider()
        SwText("آخرین رویدادهای امتیاز", SwType.Title)
        c.scoreLog.take(8).forEach { en ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText("${store.user(en.studentId)?.name ?: en.studentId} — ${en.reason}", SwType.Small, modifier = Modifier.weight(1f))
                SwText(signed(en.delta), SwType.Label, if (en.delta >= 0) Sw.Positive else Sw.Negative)
            }
        }
    }

    if (showEvent) EventDialog(store, c) { showEvent = false }
}

@Composable
private fun EventDialog(store: SchoolStore, c: Course, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var mult by remember { mutableStateOf(2f) }
    var startText by remember { mutableStateOf(Jalali.format(LocalDate.now())) }
    var days by remember { mutableStateOf(7) }
    var allCourses by remember { mutableStateOf(false) }
    val start = Jalali.parse(startText)

    SwDialog("رویداد امتیاز جدید", onDismiss, subtitle = c.title) {
        SwField("عنوان رویداد", title, { title = it }, placeholder = "مثلاً: هفته المپیاد")
        SwText("ضریب", SwType.Label, Sw.InkMuted)
        SwTagRow { listOf(1.5f, 2f, 3f).forEach { m -> SwTag(fmtMult(m), selected = mult == m, onClick = { mult = m }) } }
        SwField("تاریخ شروع (شمسی)", startText, { startText = it }, mono = true,
            error = if (start == null) "قالب تاریخ: 1405/09/20" else null)
        SwText("مدت", SwType.Label, Sw.InkMuted)
        SwTagRow { listOf(7, 14, 30).forEach { d -> SwTag("${d.fa()} روز", selected = days == d, onClick = { days = d }) } }
        SwText("دامنه", SwType.Label, Sw.InkMuted)
        SwTagRow {
            SwTag("فقط این دوره", selected = !allCourses, onClick = { allCourses = false })
            SwTag("همه دوره‌ها", selected = allCourses, onClick = { allCourses = true })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ثبت رویداد", {
                val s = start ?: return@SwButton
                store.events.add(
                    ScoreEvent(
                        "e" + System.currentTimeMillis().toString().takeLast(5), title.trim(), mult,
                        s, s.plusDays((days - 1).toLong()), if (allCourses) null else c.id,
                    )
                )
                onDismiss()
            }, Modifier.weight(1f), enabled = title.isNotBlank() && start != null)
        }
    }
}

/* ═════════════════════════ Create / Edit form ═════════════════════════ */

@Composable
private fun CourseFormDialog(store: SchoolStore, existing: Course?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val today = remember { LocalDate.now() }
    val editing = existing != null

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: CATEGORIES.first()) }
    var teacherId by remember { mutableStateOf(existing?.teacherId ?: store.teachers().firstOrNull()?.id ?: "") }
    var room by remember { mutableStateOf(existing?.room ?: "") }
    val days = remember { mutableStateListOf<Int>().apply { addAll(existing?.days ?: emptyList()) } }
    var timeText by remember { mutableStateOf(existing?.slot?.format() ?: "") }
    var capText by remember { mutableStateOf(existing?.capacity?.fa() ?: "") }
    var totalText by remember { mutableStateOf(existing?.totalSessions?.fa() ?: "") }
    var startText by remember { mutableStateOf(Jalali.format(existing?.startDate ?: today.plusDays(7))) }

    val slot = TimeSlot.parse(timeText)
    val cap = normalizeFa(capText).toIntOrNull()
    val total = normalizeFa(totalText).toIntOrNull()
    val start = Jalali.parse(startText)

    val errors = buildList {
        if (title.isBlank()) add("عنوان دوره را وارد کنید")
        if (teacherId.isBlank()) add("مدرس را انتخاب کنید")
        if (room.isBlank()) add("مکان برگزاری را وارد کنید")
        if (days.isEmpty()) add("حداقل یک روز انتخاب کنید")
        if (slot == null) add("ساعت را به شکل ۱۶:۰۰ – ۱۷:۳۰ وارد کنید")
        if (cap == null || cap <= 0) add("ظرفیت نامعتبر است")
        if (total == null || total <= 0) add("تعداد جلسات نامعتبر است")
        if (start == null) add("تاریخ شروع نامعتبر است")
        if (existing != null && cap != null && cap < existing.studentIds.size) add("ظرفیت از تعداد اعضا (${existing.studentIds.size.fa()}) کمتر است")
    }

    val prepared: Course? = if (errors.isEmpty() && slot != null && cap != null && total != null && start != null) {
        val id = existing?.id ?: "c" + System.currentTimeMillis().toString().takeLast(5)
        val base = (existing ?: Course(
            id = id, title = "", category = category, teacherId = teacherId, monitorId = null, days = emptyList(),
            slot = slot, room = "", capacity = cap, studentIds = emptyList(), startDate = start, totalSessions = total,
            sessions = emptyList(),
        )).copy(
            title = title.trim(), category = category, teacherId = teacherId, room = room.trim(),
            days = days.sorted(), slot = slot, capacity = cap, startDate = start, totalSessions = total,
        )
        val scheduleChanged = existing == null || base.days != existing.days || base.startDate != existing.startDate ||
            base.totalSessions != existing.totalSessions
        if (existing == null) base.copy(sessions = generateSessions(start, base.days, total, id))
        else if (scheduleChanged) rescheduled(base, today) else base
    } else null

    val conflicts = prepared?.let { store.conflictMessages(it, checkStudents = editing) } ?: emptyList()

    SwDialog(if (editing) "ویرایش دوره" else "ساخت دوره", onDismiss, subtitle = existing?.title) {
        SwField("عنوان دوره", title, { title = it }, placeholder = "مثلاً: ریاضی نهم")
        SwText("دسته‌بندی", SwType.Label, Sw.InkMuted)
        SwTagRow { CATEGORIES.forEach { cat -> SwTag(cat, selected = category == cat, onClick = { category = cat }) } }
        SwText("مدرس", SwType.Label, Sw.InkMuted)
        SwTagRow { store.teachers().forEach { t -> SwTag(t.name, selected = teacherId == t.id, onClick = { teacherId = t.id }) } }
        SwField("مکان", room, { room = it }, placeholder = "مثلاً: کلاس ۱۰۱")
        SwText("روزهای برگزاری", SwType.Label, Sw.InkMuted)
        SwTagRow {
            TEACHING_DAYS.forEach { d ->
                SwTag(WEEK[d], selected = d in days, onClick = { if (d in days) days.remove(d) else days.add(d) })
            }
        }
        SwField("ساعت برگزاری", timeText, { timeText = it }, mono = true, placeholder = "16:00 – 17:30")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwField("ظرفیت", capText, { capText = normalizeFa(it).filter { ch -> ch.isDigit() }.take(3).toFa() },
                Modifier.weight(1f), keyboard = KeyboardType.Number, mono = true)
            SwField("تعداد جلسات", totalText, { totalText = normalizeFa(it).filter { ch -> ch.isDigit() }.take(3).toFa() },
                Modifier.weight(1f), keyboard = KeyboardType.Number, mono = true)
        }
        SwField("تاریخ شروع (شمسی)", startText, { startText = it }, mono = true, placeholder = "1405/09/20",
            helper = if (editing) "با تغییر روزها، تاریخ شروع یا تعداد جلسات، فقط جلسات برنامه‌ریزی‌شده بازتولید می‌شوند." else "جلسات به‌صورت خودکار از این تاریخ و روزهای انتخابی تولید می‌شوند (جمعه‌ها تعطیل).")

        errors.forEach { SwText("• $it", SwType.Label, Sw.Negative) }
        conflicts.forEach { SwText("⚠ $it", SwType.Label, Sw.Negative) }
        if (prepared != null && conflicts.isEmpty()) {
            SwStatus(
                "بدون تداخل • ${prepared.liveCount.fa()} جلسه از ${Jalali.format(prepared.firstDate)} تا ${Jalali.format(prepared.lastDate)}",
                Tone.Positive,
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(if (editing) "ذخیره تغییرات" else "ساخت دوره", {
                val p = prepared ?: return@SwButton
                if (editing) {
                    store.updateCourse(p.id) { p.log("ویرایش مشخصات دوره توسط رییس • هم‌اکنون") }
                    toast("تغییرات دوره ذخیره شد")
                } else {
                    store.courses.add(0, p.log("دوره از طریق فرم ساخته شد • هم‌اکنون"))
                    toast("دوره «${p.title}» ساخته شد")
                }
                onDismiss()
            }, Modifier.weight(1f), enabled = prepared != null && conflicts.isEmpty())
        }
    }
}

package com.example.andisheh.feature.reports.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.CATEGORIES
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.CourseStatus
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.ScoreEntry
import com.example.andisheh.core.model.ScoreTrigger
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.TEACHING_DAYS
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.core.model.fmtMult
import com.example.andisheh.feature.dashboard.ui.Legend
import com.example.andisheh.feature.settings.model.SettingsStore
import com.example.andisheh.feature.settings.model.fmtHours
import java.time.LocalDate
import kotlin.math.roundToInt
import com.example.andisheh.core.designsystem.SwTabBottomPad
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Reports ═════════════════════════
 * r.center  → گزارش آموزشگاه  (نمای کلان: دوره‌ها، حضور، مدرسان، اتاق‌ها، دانشجویان)
 * r.course  → گزارش دوره      (جزئیات یک دوره: حضور، امتیاز، جلسه‌ها، تداخل)
 *
 * همه‌ی اعداد از SchoolStore/SettingsStore محاسبه می‌شود.
 * گزارش مالی و امنیتی عمداً اینجا نیست: آن دو «فقط رییس» هستند و این صفحه با مدیر مشترک است.
 */

private val reportTabs = listOf("center" to "گزارش آموزشگاه", "course" to "گزارش دوره")

private const val TEACHER_SOFT_LIMIT_H = 12f   // سقف پیشنهادی ساعت تدریس هفتگی

internal fun reportTabFor(featureId: String) = if (featureId == "r.course") "course" else "center"

@Composable
internal fun ReportsScreen(
    store: SchoolStore,
    settings: SettingsStore,
    startTab: String = "center",
    modifier: Modifier = Modifier,
) {
    var tab by remember(startTab) { mutableStateOf(startTab) }
    Column(modifier.fillMaxSize()) {
        SwHeader("آموزشگاه هوشمند خواجه نصیر", "گزارش‌ها")
        SwTabs(reportTabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                "course" -> CourseReportTab(store, settings)
                else -> AcademyReportTab(store, settings)
            }
        }
    }
}

/* ═════════════════════════ Analytics ═════════════════════════ */

private data class Att(val present: Int, val late: Int, val absent: Int, val homework: Int) {
    val total: Int get() = present + late + absent
    /** همان تعریف داشبورد: (حاضر + تأخیر) / کل */
    val rate: Float? get() = if (total == 0) null else (present + late).toFloat() / total
}

private fun isAttendanceEntry(e: ScoreEntry) =
    e.reason.startsWith(ScoreTrigger.PRESENT.label) ||
        e.reason.startsWith(ScoreTrigger.LATE.label) ||
        e.reason.startsWith(ScoreTrigger.ABSENT.label)

private fun attOf(entries: List<ScoreEntry>) = Att(
    present = entries.count { it.reason.startsWith(ScoreTrigger.PRESENT.label) },
    late = entries.count { it.reason.startsWith(ScoreTrigger.LATE.label) },
    absent = entries.count { it.reason.startsWith(ScoreTrigger.ABSENT.label) },
    homework = entries.count { it.reason.contains(ScoreTrigger.HOMEWORK.label) },
)

private data class StudentRow(val name: String, val score: Int, val att: Att, val enrolled: Boolean)

private data class Insight(val title: String, val detail: String, val tone: Tone)

private fun toneRank(t: Tone) = when (t) {
    Tone.Negative -> 0
    Tone.Caution -> 1
    Tone.Accent -> 2
    Tone.Neutral -> 3
    Tone.Positive -> 4
}

private fun rpPct(f: Float?) = if (f == null) "—" else "${(f * 100).roundToInt().fa()}٪"

private fun rpSigned(n: Int) = (if (n > 0) "+" else "") + n.fa()

private fun attColor(f: Float?) = when {
    f == null -> Sw.Hairline
    f >= 0.85f -> Sw.Positive
    f >= 0.7f -> Sw.Caution
    else -> Sw.Negative
}

private fun weeklyMin(c: Course) = c.days.size * (c.slot.endMin - c.slot.startMin)

/** روند حضور: آخرین ۸ تاریخی که حضور و غیاب ثبت شده؛ قدیمی‌ترین اول */
private fun trendOf(entries: List<ScoreEntry>): Pair<List<String>, List<Float>> {
    val byDate = entries.filter { isAttendanceEntry(it) }.groupBy { it.date }.toSortedMap()
    val last = byDate.entries.toList().takeLast(8)
    return last.map { Jalali.format(it.key).takeLast(5) } to last.map { attOf(it.value).rate ?: 0f }
}

private fun studentRows(store: SchoolStore, cs: List<Course>, entries: List<ScoreEntry>): List<StudentRow> =
    store.students().mapNotNull { u ->
        val es = entries.filter { it.studentId == u.id }
        val enrolled = cs.any { u.id in it.studentIds }
        if (!enrolled && es.isEmpty()) null else StudentRow(u.name, es.sumOf { it.delta }, attOf(es), enrolled)
    }

private fun buildInsights(store: SchoolStore, cs: List<Course>, today: LocalDate): List<Insight> {
    val out = mutableListOf<Insight>()
    val live = cs.filter { !it.paused }

    cs.filter { it.paused }.forEach {
        out += Insight("«${it.title}» متوقف است", "جلسه‌های این دوره تا فعال‌شدن دوباره از مدیریت دوره‌ها برگزار نمی‌شود.", Tone.Negative)
    }

    live.forEach { c ->
        val missed = c.sessions.count { it.status == SessionStatus.PLANNED && it.date.isBefore(today) }
        if (missed > 0) out += Insight(
            "${missed.fa()} جلسه‌ی «${c.title}» ثبت نشده",
            "تاریخ این جلسه‌ها گذشته اما برگزاری و حضور و غیابشان ثبت نشده است.", Tone.Caution,
        )
        val a = attOf(c.scoreLog)
        val r = a.rate
        if (r != null && a.total >= 3 && r < 0.8f) out += Insight(
            "حضور پایین در «${c.title}»", "نرخ حضور ${rpPct(r)} است.", if (r < 0.7f) Tone.Negative else Tone.Caution,
        )
        if (c.status == CourseStatus.FULL) out += Insight(
            "ظرفیت «${c.title}» تکمیل است", "تقاضا بالاست؛ بازکردن گروه موازی را بررسی کنید.", Tone.Accent,
        )
        if (c.fillRatio < 0.4f && c.status != CourseStatus.ENDED && c.registrationOpen) out += Insight(
            "پرشدن کم ظرفیت «${c.title}»",
            "فقط ${rpPct(c.fillRatio)} از ظرفیت پر شده (${c.studentIds.size.fa()} از ${c.capacity.fa()}).", Tone.Caution,
        )
    }

    val noMonitor = live.count { it.monitorId == null }
    if (noMonitor > 0) out += Insight("${noMonitor.fa()} دوره بدون مبصر", "برای هماهنگی کلاس، مبصر تعیین کنید.", Tone.Neutral)

    val orphan = store.students().count { it.familyIds.isEmpty() }
    if (orphan > 0) out += Insight(
        "${orphan.fa()} دانشجو بدون والد متصل", "امکان اطلاع‌رسانی غیبت و کارنامه به والد وجود ندارد.", Tone.Neutral,
    )

    store.teachers().forEach { t ->
        val m = live.filter { it.teacherId == t.id }.sumOf { weeklyMin(it) }
        if (m / 60f > TEACHER_SOFT_LIMIT_H) out += Insight(
            "بار آموزشی ${t.name} بالاست",
            "${fmtHours(m)} ساعت در هفته؛ بیش از سقف پیشنهادی ${TEACHER_SOFT_LIMIT_H.toInt().fa()} ساعت.", Tone.Caution,
        )
    }

    val clashes = live.flatMap { store.conflictMessages(it, true) }.distinct()
    if (clashes.isNotEmpty()) out += Insight("${clashes.size.fa()} تداخل برنامه", clashes.take(2).joinToString("؛ "), Tone.Negative)

    if (out.isEmpty()) out += Insight("همه‌چیز در وضعیت مطلوب است", "برای این بازه هشدار فعالی ثبت نشده.", Tone.Positive)
    return out.sortedBy { toneRank(it.tone) }
}

/* ═════════════════════════ Share ═════════════════════════ */

private fun shareText(ctx: Context, title: String, body: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun academyText(
    store: SchoolStore, cs: List<Course>, att: Att, students: List<StudentRow>,
    insights: List<Insight>, scopeLabel: String, today: LocalDate,
): String = buildString {
    appendLine("گزارش آموزشگاه — ${Jalali.label(today)}")
    appendLine(scopeLabel)
    appendLine()
    appendLine("دانشجو: ${store.students().size.fa()} | مدرس: ${store.teachers().size.fa()} | دوره: ${cs.size.fa()}")
    appendLine("نرخ حضور: ${rpPct(att.rate)} | جلسه‌ی برگزارشده: ${cs.sumOf { it.doneCount }.fa()} از ${cs.sumOf { it.liveCount }.fa()}")
    appendLine()
    appendLine("دوره‌ها:")
    cs.forEach {
        appendLine("• ${it.title} — ${it.status.label} — ظرفیت ${it.studentIds.size.fa()}/${it.capacity.fa()} — حضور ${rpPct(attOf(it.scoreLog).rate)}")
    }
    appendLine()
    appendLine("برترین دانشجویان:")
    students.sortedByDescending { it.score }.take(5).forEachIndexed { i, s -> appendLine("${(i + 1).fa()}. ${s.name} (${rpSigned(s.score)})") }
    appendLine()
    appendLine("یافته‌ها:")
    insights.forEach { appendLine("• ${it.title} — ${it.detail}") }
}

/* ═════════════════════════ Layout helpers ═════════════════════════ */

private fun LazyListScope.rpSection(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp)) {
            SwSectionTitle(title, trailing)
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
private fun InsightCard(i: Insight) {
    SwCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SwStatus(i.title, i.tone)
            SwText(i.detail, SwType.Small, Sw.InkMuted)
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    SwCard(tint = true) { Box(Modifier.fillMaxWidth().padding(16.dp)) { SwText(text, SwType.Small, Sw.InkMuted) } }
}

/* ═════════════════════════ ۱. گزارش آموزشگاه ═════════════════════════ */

@Composable
private fun AcademyReportTab(store: SchoolStore, settings: SettingsStore) {
    val toast = LocalToast.current
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    val term = settings.currentTerm(today)
    var scope by remember { mutableStateOf(0) }

    val all = store.courses.toList()
    val cs = if (scope == 1 && term != null) all.filter { c -> c.sessions.any { term.contains(it.date) } } else all
    val live = cs.filter { !it.paused }
    val entries = cs.flatMap { it.scoreLog }
    val att = attOf(entries)
    val students = studentRows(store, cs, entries)
    val insights = buildInsights(store, cs, today)
    val avgFill = if (live.isEmpty()) 0f else live.map { it.fillRatio }.average().toFloat()
    val freeSeats = live.sumOf { (it.capacity - it.studentIds.size).coerceAtLeast(0) }
    val doneSessions = cs.sumOf { it.doneCount }
    val plannedSessions = cs.sumOf { it.liveCount }
    val avgScore = if (students.isEmpty()) 0 else students.sumOf { it.score } / students.size
    val scopeLabel = if (scope == 1 && term != null) "بازه: ${term.title} (${Jalali.format(term.start)} تا ${Jalali.format(term.end)})" else "بازه: همه‌ی دوره‌ها"
    val statusCounts = CourseStatus.entries.map { s -> s to cs.count { it.status == s } }.filter { it.second > 0 }
    val (trendLabels, trendValues) = trendOf(entries)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SwTabBottomPad)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SwSegmented(listOf("همه‌ی دوره‌ها", "ترم جاری"), scope) {
                        if (it == 1 && term == null) toast("ترم جاری تعریف نشده؛ از تنظیمات › ترم‌ها اضافه کنید") else scope = it
                    }
                    SwButton(
                        "اشتراک‌گذاری",
                        { shareText(ctx, "گزارش آموزشگاه", academyText(store, cs, att, students, insights, scopeLabel, today)) },
                        kind = BtnKind.Secondary,
                    )
                }
                SwText("${scopeLabel} · تاریخ گزارش ${Jalali.format(today)}", SwType.Label, Sw.InkMuted)
            }
        }

        item {
            Column {
                SwStatRow(
                    listOf(
                        store.students().size.fa() to "دانشجو",
                        store.teachers().size.fa() to "مدرس",
                        "${cs.count { it.status == CourseStatus.RUNNING }.fa()}/${cs.size.fa()}" to "دوره در جریان",
                    )
                )
                SwStatRow(
                    listOf(
                        rpPct(att.rate) to "نرخ حضور",
                        rpPct(avgFill) to "پرشدن ظرفیت",
                        "${doneSessions.fa()}/${plannedSessions.fa()}" to "جلسه‌ی برگزارشده",
                    )
                )
            }
        }

        rpSection("یافته‌ها و هشدارها", "${insights.count { it.tone == Tone.Negative || it.tone == Tone.Caution }.fa()} مورد نیازمند توجه") {
            insights.forEach { InsightCard(it) }
        }

        rpSection("وضعیت دوره‌ها", "${cs.size.fa()} دوره") {
            if (cs.isEmpty()) EmptyNote("دوره‌ای در این بازه نیست.") else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RpDonut(statusCounts.map { it.second.toFloat() to it.first.tone.color }, cs.size.fa(), "دوره")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        statusCounts.forEach { (s, n) -> Legend("${s.label} · ${n.fa()}", s.tone.color) }
                    }
                }
                SwStatRow(
                    listOf(
                        freeSeats.fa() to "صندلی خالی",
                        students.count { it.enrolled }.fa() to "دانشجوی دارای دوره",
                        (if (avgScore > 0) "+" else "") + avgScore.fa() to "میانگین امتیاز",
                    )
                )
            }
        }

        rpSection("روند حضور و غیاب", "آخرین جلسه‌های ثبت‌شده") {
            if (trendValues.size < 2) EmptyNote("برای رسم روند، حضور و غیاب حداقل دو جلسه‌ی متفاوت باید ثبت شده باشد.")
            else RpTrend(trendValues, trendLabels, 0f, 1f, "محور عمودی: ${"۰".toFa()} تا ${"۱۰۰".toFa()} درصد حضور")
        }

        rpSection("عملکرد به تفکیک دوره") {
            if (cs.isEmpty()) EmptyNote("دوره‌ای در این بازه نیست.")
            cs.forEach { c ->
                val a = attOf(c.scoreLog)
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(c.title, SwType.Title)
                                SwText("${store.user(c.teacherId)?.name ?: "—"} · ${c.room}", SwType.Small, Sw.InkMuted)
                            }
                            SwStatus(c.status.label, c.status.tone)
                        }
                        SwProgressRow("پرشدن ظرفیت", "${c.studentIds.size.fa()} از ${c.capacity.fa()}", c.fillRatio)
                        SwProgressRow("پیشرفت جلسه‌ها", "${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio)
                        SwProgressRow("نرخ حضور", rpPct(a.rate), a.rate ?: 0f, attColor(a.rate))
                    }
                }
            }
        }

        rpSection("دسته‌بندی آموزشی") {
            val maxN = (CATEGORIES.maxOfOrNull { cat -> cs.count { it.category == cat } } ?: 1).coerceAtLeast(1)
            CATEGORIES.forEach { cat ->
                val inCat = cs.filter { it.category == cat }
                SwProgressRow(
                    cat, "${inCat.size.fa()} دوره · ${inCat.sumOf { it.studentIds.size }.fa()} ثبت‌نام",
                    inCat.size.toFloat() / maxN,
                )
            }
        }

        rpSection("بار آموزشی مدرسان", "ساعت در هفته · سقف پیشنهادی ${TEACHER_SOFT_LIMIT_H.toInt().fa()}") {
            val rows = store.teachers().map { t -> t to live.filter { it.teacherId == t.id } }.filter { it.second.isNotEmpty() }
            if (rows.isEmpty()) EmptyNote("مدرسی با دوره‌ی فعال نیست.")
            rows.sortedByDescending { r -> r.second.sumOf { weeklyMin(it) } }.forEach { (t, list) ->
                val m = list.sumOf { weeklyMin(it) }
                SwProgressRow(
                    t.name, "${fmtHours(m)} ساعت · ${list.size.fa()} دوره · ${list.sumOf { it.studentIds.size }.fa()} دانشجو",
                    (m / 60f / TEACHER_SOFT_LIMIT_H).coerceAtMost(1f),
                    if (m / 60f > TEACHER_SOFT_LIMIT_H) Sw.Caution else Sw.Accent,
                )
            }
        }

        rpSection("بهره‌وری اتاق‌ها", "بر پایه‌ی ساعات آموزشی تنظیمات") {
            val rooms = settings.rooms.filter { it.active }.sortedByDescending { settings.utilization(it) }
            if (rooms.isEmpty()) EmptyNote("اتاق فعالی تعریف نشده است.")
            rooms.forEach { r ->
                val u = settings.utilization(r)
                SwProgressRow(
                    "${r.name} · ${r.kind.label}", "${rpPct(u)} · ${fmtHours(settings.weeklyMinutes(r))} ساعت",
                    u, if (u > 0.8f) Sw.Caution else Sw.Accent,
                )
            }
        }

        rpSection("نقشه‌ی اشغال هفتگی", "تعداد دوره‌های هم‌زمان") {
            LoadHeatmap(live, settings.prefs.dayStartHour, settings.prefs.dayEndHour)
        }

        rpSection("دانشجویان") {
            val ranked = students.sortedByDescending { it.score }
            if (ranked.isEmpty()) EmptyNote("هنوز امتیازی ثبت نشده است.") else {
                SwText("برترین‌ها", SwType.Title)
                StudentTable(ranked.take(5), showRank = true)
                val atRisk = students.filter { s -> s.att.total >= 2 && (s.att.rate ?: 1f) < 0.7f || s.score < 0 }
                SwText("نیازمند توجه", SwType.Title)
                if (atRisk.isEmpty()) EmptyNote("دانشجوی کم‌حضور یا با امتیاز منفی نداریم.")
                else StudentTable(atRisk.sortedBy { it.score }, showRank = false)
            }
        }

        item {
            SwText(
                "داده‌های مالی و امنیتی عمداً در این گزارش نیامده‌اند (فقط رییس).",
                SwType.Label, Sw.InkMuted, Modifier.padding(16.dp).padding(top = 12.dp),
            )
        }
    }
}

/* ═════════════════════════ ۲. گزارش دوره ═════════════════════════ */

private data class CourseStudentRow(val name: String, val score: Int, val att: Att)

@Composable
private fun CourseReportTab(store: SchoolStore, settings: SettingsStore) {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    var sel by remember { mutableStateOf(store.courses.firstOrNull()?.id) }
    val c = store.course(sel) ?: store.courses.firstOrNull()
    if (c == null) {
        Box(Modifier.padding(16.dp)) { SwEmpty("دوره‌ای ثبت نشده", "پس از ساخت دوره، گزارش آن اینجا نمایش داده می‌شود.") }
        return
    }

    val a = attOf(c.scoreLog)
    val rows = c.studentIds.mapNotNull { sid ->
        store.user(sid)?.let { u ->
            CourseStudentRow(u.name, c.scoreOf(sid), attOf(c.scoreLog.filter { it.studentId == sid }))
        }
    }.sortedByDescending { it.score }
    val clashes = store.conflictMessages(c, true)
    val missed = c.sessions.count { it.status == SessionStatus.PLANNED && it.date.isBefore(today) }
    val cancelled = c.sessions.count { it.status == SessionStatus.CANCELLED }
    val makeup = c.sessions.count { it.makeup }
    val upcoming = c.sessions.sortedBy { it.date }.filter { it.status == SessionStatus.PLANNED && !it.date.isBefore(today) }.take(3)
    val events = store.events.filter { it.enabled && (it.courseId == null || it.courseId == c.id) }
    val pos = c.scoreLog.filter { it.delta > 0 }.sumOf { it.delta }
    val neg = c.scoreLog.filter { it.delta < 0 }.sumOf { it.delta }
    val (trendLabels, trendValues) = trendOf(c.scoreLog)
    val schedule = "${c.days.joinToString("، ") { WEEK[it] }} · ${c.slot.format()}"

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SwTabBottomPad)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwTagRow { store.courses.forEach { SwTag(it.title, selected = it.id == c.id, onClick = { sel = it.id }) } }
                SwButton(
                    "اشتراک‌گذاری گزارش دوره",
                    {
                        shareText(
                            ctx, "گزارش دوره ${c.title}",
                            buildString {
                                appendLine("گزارش دوره «${c.title}» — ${Jalali.label(today)}")
                                appendLine("مدرس: ${store.user(c.teacherId)?.name ?: "—"} | مکان: ${c.room} | $schedule")
                                appendLine("وضعیت: ${c.status.label} | ظرفیت ${c.studentIds.size.fa()}/${c.capacity.fa()} | جلسه ${c.doneCount.fa()}/${c.liveCount.fa()} | حضور ${rpPct(a.rate)}")
                                appendLine()
                                rows.forEachIndexed { i, r ->
                                    appendLine("${(i + 1).fa()}. ${r.name} — امتیاز ${rpSigned(r.score)} — حضور ${r.att.present.fa()} / تأخیر ${r.att.late.fa()} / غیبت ${r.att.absent.fa()}")
                                }
                                if (clashes.isNotEmpty()) { appendLine(); appendLine("تداخل‌ها:"); clashes.forEach { appendLine("• $it") } }
                            },
                        )
                    },
                    Modifier.fillMaxWidth(), BtnKind.Secondary,
                )
            }
        }

        item {
            SwCard(tint = true, modifier = Modifier.padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        SwText(c.title, SwType.Heading, modifier = Modifier.weight(1f))
                        SwStatus(c.status.label, c.status.tone)
                    }
                    SwText("${c.category} · ${store.user(c.teacherId)?.name ?: "—"} · ${c.room}", SwType.Small, Sw.InkMuted)
                    SwText(schedule, SwType.Small, Sw.InkMuted)
                    SwText("${Jalali.format(c.firstDate)}  تا  ${Jalali.format(c.lastDate)}", SwType.Mono, Sw.InkMuted)
                    SwText("مبصر: ${store.user(c.monitorId)?.name ?: "تعیین نشده"}", SwType.Small, Sw.InkMuted)
                }
            }
        }

        item {
            Column(Modifier.padding(top = 16.dp)) {
                SwStatRow(
                    listOf(
                        "${c.studentIds.size.fa()}/${c.capacity.fa()}" to "دانشجو",
                        "${c.doneCount.fa()}/${c.liveCount.fa()}" to "جلسه‌ی برگزارشده",
                        rpPct(a.rate) to "نرخ حضور",
                    )
                )
                SwStatRow(
                    listOf(
                        rpSigned(pos) to "امتیاز مثبت",
                        rpSigned(neg) to "امتیاز منفی",
                        a.homework.fa() to "تمرین تحویل‌شده",
                    )
                )
            }
        }

        if (missed > 0 || clashes.isNotEmpty() || c.paused) rpSection("هشدارها") {
            if (c.paused) InsightCard(Insight("دوره متوقف است", "جلسه‌ها تا فعال‌شدن دوباره برگزار نمی‌شود.", Tone.Negative))
            if (missed > 0) InsightCard(Insight("${missed.fa()} جلسه ثبت نشده", "تاریخ گذشته ولی حضور و غیاب ثبت نشده است.", Tone.Caution))
            clashes.forEach { InsightCard(Insight("تداخل برنامه", it, Tone.Negative)) }
        }

        rpSection("پیشرفت") {
            SwProgressRow("پرشدن ظرفیت", rpPct(c.fillRatio), c.fillRatio)
            SwProgressRow("پیشرفت جلسه‌ها", rpPct(c.sessionRatio), c.sessionRatio)
            SwProgressRow("نرخ حضور", rpPct(a.rate), a.rate ?: 0f, attColor(a.rate))
        }

        rpSection("ترکیب حضور و غیاب", "${a.total.fa()} ثبت") {
            if (a.total == 0) EmptyNote("هنوز حضور و غیابی برای این دوره ثبت نشده است.") else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RpDonut(
                        listOf(a.present.toFloat() to Sw.Positive, a.late.toFloat() to Sw.Caution, a.absent.toFloat() to Sw.Negative),
                        rpPct(a.rate), "حضور",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Legend("حاضر · ${a.present.fa()}", Sw.Positive)
                        Legend("تأخیر · ${a.late.fa()}", Sw.Caution)
                        Legend("غایب · ${a.absent.fa()}", Sw.Negative)
                    }
                }
            }
        }

        rpSection("روند حضور در جلسه‌ها") {
            if (trendValues.size < 2) EmptyNote("برای رسم روند، حضور و غیاب حداقل دو جلسه باید ثبت شده باشد.")
            else RpTrend(trendValues, trendLabels, 0f, 1f, "محور عمودی: ${"۰".toFa()} تا ${"۱۰۰".toFa()} درصد حضور")
        }

        rpSection("دانشجویان", "${rows.size.fa()} نفر") {
            if (rows.isEmpty()) EmptyNote("دانشجویی در این دوره عضو نیست.")
            else CourseStudentTable(rows)
        }

        rpSection("جلسه‌ها") {
            SwStatRow(
                listOf(
                    c.doneCount.fa() to "برگزارشده",
                    c.sessions.count { it.status == SessionStatus.PLANNED }.fa() to "برنامه‌ریزی‌شده",
                    cancelled.fa() to "لغوشده",
                    makeup.fa() to "جبرانی",
                )
            )
            if (upcoming.isEmpty()) EmptyNote("جلسه‌ی پیش‌رویی باقی نمانده است.") else {
                SwText("جلسه‌های بعدی", SwType.Title)
                val ordered = c.sessions.sortedBy { it.date }
                upcoming.forEach { s ->
                    SwCard {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SwText("جلسه ${(ordered.indexOf(s) + 1).fa()} · ${Jalali.label(s.date)}", SwType.Body)
                            if (s.makeup) SwTag("جبرانی")
                        }
                    }
                }
            }
        }

        rpSection("امتیازدهی") {
            SwTagRow {
                store.rules.forEach { r ->
                    SwTag("${r.trigger.label} ${rpSigned(r.points)}", enabled = r.enabled)
                }
            }
            if (events.isEmpty()) EmptyNote("رویداد امتیازی برای این دوره تعریف نشده است.")
            events.forEach { e ->
                val on = e.activeOn(today, c.id)
                SwCard {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText("${e.title} · ${fmtMult(e.multiplier)}", SwType.Title)
                            SwText("${Jalali.format(e.start)} تا ${Jalali.format(e.end)}", SwType.Mono, Sw.InkMuted)
                        }
                        SwStatus(
                            when {
                                on -> "فعال"
                                e.start.isAfter(today) -> "در پیش"
                                else -> "پایان‌یافته"
                            },
                            when {
                                on -> Tone.Positive
                                e.start.isAfter(today) -> Tone.Accent
                                else -> Tone.Neutral
                            },
                        )
                    }
                }
            }
        }
    }
}

/* ═════════════════════════ Tables ═════════════════════════ */

@Composable
private fun StudentTable(rows: List<StudentRow>, showRank: Boolean) {
    SwCard {
        Column {
            rows.forEachIndexed { i, r ->
                if (i > 0) SwDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (showRank) SwText((i + 1).fa(), SwType.Mono, Sw.Accent, Modifier.width(18.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwText(r.name, SwType.Body, maxLines = 1)
                        SwText("حضور ${rpPct(r.att.rate)} · غیبت ${r.att.absent.fa()}", SwType.Label, Sw.InkMuted)
                    }
                    SwText(rpSigned(r.score), SwType.Title, if (r.score < 0) Sw.Negative else Sw.Ink)
                }
            }
        }
    }
}

@Composable
private fun CourseStudentTable(rows: List<CourseStudentRow>) {
    @Composable
    fun Cell(text: String, color: Color = Sw.Ink, w: Int = 38) =
        SwText(text, SwType.Mono, color, Modifier.width(w.dp), maxLines = 1, align = TextAlign.Center)

    SwCard {
        Column {
            Row(Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SwText("دانشجو", SwType.Label, Sw.InkMuted, Modifier.weight(1f))
                SwText("حضور", SwType.Label, Sw.InkMuted, Modifier.width(38.dp), align = TextAlign.Center)
                SwText("تأخیر", SwType.Label, Sw.InkMuted, Modifier.width(38.dp), align = TextAlign.Center)
                SwText("غیبت", SwType.Label, Sw.InkMuted, Modifier.width(38.dp), align = TextAlign.Center)
                SwText("تمرین", SwType.Label, Sw.InkMuted, Modifier.width(38.dp), align = TextAlign.Center)
                SwText("امتیاز", SwType.Label, Sw.InkMuted, Modifier.width(48.dp), align = TextAlign.Center)
            }
            rows.forEachIndexed { i, r ->
                SwDivider()
                val risk = r.att.total >= 2 && (r.att.rate ?: 1f) < 0.7f
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (risk) Box(Modifier.size(8.dp).swBg(Sw.Negative))
                        SwText("${(i + 1).fa()}. ${r.name}", SwType.Body, maxLines = 1)
                    }
                    Cell(r.att.present.fa())
                    Cell(r.att.late.fa(), if (r.att.late > 0) Sw.Caution else Sw.Ink)
                    Cell(r.att.absent.fa(), if (r.att.absent > 0) Sw.Negative else Sw.Ink)
                    Cell(r.att.homework.fa())
                    Cell(rpSigned(r.score), if (r.score < 0) Sw.Negative else Sw.Accent, 48)
                }
            }
        }
    }
    SwText("مربع قرمز: نرخ حضور کمتر از ${"۷۰".toFa()}٪", SwType.Label, Sw.InkMuted)
}

/* ═════════════════════════ Charts (Canvas) ═════════════════════════
 * ایندکس ۰ در سمت شروع (راست در RTL) است؛ همان قرارداد نمودارهای داشبورد.
 */

@Composable
private fun RpTrend(values: List<Float>, labels: List<String>, min: Float, max: Float, caption: String) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * i / 3f
                drawLine(Sw.Hairline, Offset(0f, y), Offset(w, y), 1.dp.toPx())
            }
            val slot = w / values.size
            val pts = values.mapIndexed { i, v ->
                val x = if (rtl) w - slot * (i + 0.5f) else slot * (i + 0.5f)
                Offset(x, h * (1f - ((v - min) / (max - min)).coerceIn(0f, 1f)))
            }
            val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            val fill = Path().apply {
                moveTo(pts.first().x, h)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, h)
                close()
            }
            drawPath(fill, Sw.AccentTint)
            drawPath(line, Sw.Accent, style = Stroke(2.dp.toPx()))
            val r = 3.dp.toPx()
            pts.forEach { drawRect(Sw.Accent, Offset(it.x - r, it.y - r), Size(r * 2, r * 2)) }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { SwText(it, SwType.Label, Sw.InkMuted, Modifier.weight(1f), maxLines = 1, align = TextAlign.Center) }
        }
        Spacer(Modifier.height(4.dp))
        SwText(caption, SwType.Label, Sw.InkMuted)
    }
}

@Composable
private fun RpDonut(parts: List<Pair<Float, Color>>, centerTop: String, centerBottom: String) {
    Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val total = parts.sumOf { it.first.toDouble() }.toFloat()
            val box = Size(size.width - stroke, size.height - stroke)
            val tl = Offset(stroke / 2, stroke / 2)
            if (total <= 0f) {
                drawArc(Sw.Hairline, 0f, 360f, false, tl, box, style = Stroke(stroke))
            } else {
                var start = -90f
                parts.forEach { (v, c) ->
                    val sweep = 360f * v / total
                    if (v > 0f) drawArc(c, start, (sweep - 2f).coerceAtLeast(1f), false, tl, box, style = Stroke(stroke))
                    start += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SwText(centerTop, SwType.Heading)
            SwText(centerBottom, SwType.Label, Sw.InkMuted)
        }
    }
}

/** ردیف = روز آموزشی، ستون = ساعت؛ شدت رنگ = تعداد دوره‌ی هم‌زمان */
@Composable
private fun LoadHeatmap(courses: List<Course>, startHour: Int, endHour: Int) {
    val hours = (startHour until endHour).toList()
    val days = TEACHING_DAYS.toList()
    fun count(day: Int, h: Int) =
        courses.count { day in it.days && it.slot.startMin < (h + 1) * 60 && it.slot.endMin > h * 60 }
    val maxC = (days.maxOfOrNull { d -> hours.maxOfOrNull { h -> count(d, h) } ?: 0 } ?: 0).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(64.dp))
            hours.forEach { h ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if ((h - startHour) % 2 == 0) SwText(h.fa(), SwType.Label.copy(fontSize = 9.sp), Sw.InkMuted, maxLines = 1)
                }
            }
        }
        days.forEach { d ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                SwText(WEEK[d], SwType.Small, Sw.InkMuted, Modifier.width(62.dp), maxLines = 1)
                hours.forEach { h ->
                    val n = count(d, h)
                    Box(
                        Modifier.weight(1f).height(22.dp)
                            .swBg(if (n == 0) Sw.AccentTint else Sw.Accent.copy(alpha = 0.3f + 0.7f * n / maxC)),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        SwText("هر خانه یک ساعت است؛ هرچه پررنگ‌تر، دوره‌های هم‌زمان بیشتر.", SwType.Label, Sw.InkMuted)
    }
}

package com.example.andisheh.feature.dashboard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.CourseStatus
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.ScoreTrigger
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.log
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.navigation.Feature
import com.example.andisheh.navigation.FeatureCatalog
import com.example.andisheh.navigation.ShellTab
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import com.example.andisheh.core.designsystem.SwTabBottomPad
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Demo data ═════════════════════════
 * هر بخشی که «داده نمایشی» دارد باید بعداً به بک‌اند وصل شود.
 * همه‌ی آمار کاربران/دوره‌ها/ظرفیت/حضور مستقیماً از SchoolStore محاسبه می‌شود.
 */
private object Demo {
    val revenue = listOf(118f, 126f, 131f, 124f, 142f, 156f)   // میلیون تومان
    val expense = listOf(74f, 79f, 83f, 81f, 88f, 94f)
    val attendanceWeekly = listOf(86f, 88f, 85f, 90f, 91f, 89f, 93f, 92f)
    const val receivable = 214f
    const val collected = 168f
    const val overdue = 46f
    const val overdueCount = 7
    const val payrollDue = 94f
    const val smsWeek = 482
    const val smsDelivery = 0.974f
    const val postersActive = 3
    const val noticesActive = 2
    const val smsPending = 2
}

private val FA_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

private fun pct(f: Float) = "${(f * 100).roundToInt().fa()}٪"
private fun hm(m: Int) = String.format(Locale.US, "%02d:%02d", m / 60, m % 60).toFa()
private fun mil(v: Float) = v.roundToInt().fa()

/* ═════════════════════════ Stats from the store ═════════════════════════ */

private data class Stats(
    val students: Int, val teachers: Int, val online: Int,
    val courses: Int, val running: Int, val paused: Int, val full: Int,
    val avgFill: Float, val freeSeats: Int, val attendance: Float?,
    val locked: Int, val unactivated: Int, val orphanStudents: Int,
    val statusCounts: List<Pair<CourseStatus, Int>>,
)

private fun computeStats(s: SchoolStore): Stats {
    val live = s.courses.filter { !it.paused }
    val entries = s.courses.flatMap { it.scoreLog }
    val present = entries.count { it.reason.startsWith(ScoreTrigger.PRESENT.label) }
    val late = entries.count { it.reason.startsWith(ScoreTrigger.LATE.label) }
    val absent = entries.count { it.reason.startsWith(ScoreTrigger.ABSENT.label) }
    val total = present + late + absent
    return Stats(
        students = s.students().size,
        teachers = s.teachers().size,
        online = s.users.count { it.online },
        courses = s.courses.size,
        running = s.courses.count { it.status == CourseStatus.RUNNING },
        paused = s.courses.count { it.status == CourseStatus.PAUSED },
        full = s.courses.count { it.status == CourseStatus.FULL },
        avgFill = if (live.isEmpty()) 0f else live.map { it.fillRatio }.average().toFloat(),
        freeSeats = live.sumOf { (it.capacity - it.studentIds.size).coerceAtLeast(0) },
        attendance = if (total == 0) null else (present + late).toFloat() / total,
        locked = s.users.count { it.status == AccountStatus.LOCKED },
        unactivated = s.users.count { it.status == AccountStatus.UNACTIVATED },
        orphanStudents = s.students().count { it.familyIds.isEmpty() },
        statusCounts = CourseStatus.entries.map { st -> st to s.courses.count { it.status == st } }.filter { it.second > 0 },
    )
}

/* ═════════════════════════ Screen ═════════════════════════ */

private data class Kpi(val value: String, val label: String, val delta: String?, val tone: Tone)
private data class ActionItem(val title: String, val count: Int, val tone: Tone, val onClick: () -> Unit)

private fun LazyListScope.section(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp)) {
            SwSectionTitle(title, trailing)
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
internal fun DashboardScreen(
    store: SchoolStore,
    sec: SecurityStore,
    onOpenFeature: (Feature) -> Unit,
    onOpenTab: (ShellTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val toast = LocalToast.current
    val today = remember { LocalDate.now() }
    val st = computeStats(store)
    var range by remember { mutableStateOf(0) }
    val expanded = remember { mutableStateListOf<String>() }
    fun open(id: String) { FeatureCatalog.find(id)?.let(onOpenFeature) }

    val kpis = listOf(
        Kpi(st.students.fa(), "دانشجوی ثبت‌شده", "${st.online.fa()} کاربر آنلاین", Tone.Positive),
        Kpi("${st.running.fa()}/${st.courses.fa()}", "دوره در حال برگزاری", if (st.paused > 0) "${st.paused.fa()} دوره متوقف" else null, Tone.Caution),
        Kpi(pct(st.avgFill), "میانگین پرشدن ظرفیت", "${st.freeSeats.fa()} صندلی خالی", Tone.Accent),
        Kpi(st.attendance?.let { pct(it) } ?: "—", "نرخ حضور", "بر اساس جلسات ثبت‌شده", Tone.Neutral),
        Kpi(mil(Demo.revenue.last()), "درآمد این ماه (میلیون تومان)", "▲ ${"9.8".replace('.', '٫').toFa()}٪ نسبت به ماه قبل", Tone.Positive),
        Kpi(mil(Demo.overdue), "مطالبات معوق (میلیون تومان)", "${Demo.overdueCount.fa()} قسط سررسیدشده", Tone.Negative),
    )

    val actions = listOf(
        ActionItem("حساب قفل‌شده", st.locked, Tone.Negative) { onOpenTab(ShellTab.Users) },
        ActionItem("حساب فعال‌نشده", st.unactivated, Tone.Caution) { onOpenTab(ShellTab.Users) },
        ActionItem("دانشجوی بدون والد متصل", st.orphanStudents, Tone.Caution) { open("u.link") },
        ActionItem("دوره متوقف‌شده", st.paused, Tone.Negative) { open("e.list") },
        ActionItem("دوره با ظرفیت تکمیل", st.full, Tone.Accent) { open("e.members") },
        ActionItem("قسط سررسیدشده", Demo.overdueCount, Tone.Negative) { open("f.dues") },
        ActionItem("حقوق ماه در انتظار تصمیم رییس", 1, Tone.Caution) { open("f.monthDetail") },
        ActionItem("ورود ناموفق در ۲۴ ساعت اخیر", sec.failedSince(24), Tone.Negative) { open("a.logins") },
        ActionItem("پیامک در انتظار تأیید ارسال", Demo.smsPending, Tone.Accent) { open("m.categories") },
    ).filter { it.count > 0 }

    val todays = store.courses.filter { !it.paused }
        .flatMap { c -> c.sessions.filter { it.date == today && it.status != SessionStatus.CANCELLED }.map { c to it } }
        .sortedBy { it.first.slot.startMin }
    val upcoming = if (todays.isNotEmpty()) emptyList() else
        store.courses.filter { !it.paused }
            .flatMap { c -> c.sessions.filter { !it.date.isBefore(today) && it.status == SessionStatus.PLANNED }.map { c to it } }
            .sortedWith(compareBy({ it.second.date }, { it.first.slot.startMin }))
            .take(4)

    val (_, jm, _) = Jalali.fromDate(today)
    val n = if (range == 0) 6 else 3
    val monthLabels = (n - 1 downTo 0).map { FA_MONTHS[((jm - 1 - it) % 12 + 12) % 12] }
    val rev = Demo.revenue.takeLast(n)
    val exp = Demo.expense.takeLast(n)

    Column(modifier.fillMaxSize()) {
        SwHeader("آموزشگاه هوشمند خواجه نصیر — پنل رییس", "داشبورد") {
            SwIconButton(Icons.Default.Notifications, "اعلان‌ها") { toast("اعلان جدیدی وجود ندارد") }
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SwTabBottomPad)) {

            // ── خوش‌آمد و میانبرها
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwText("سلام رییس، امروز ${Jalali.label(today)}", SwType.Title)
                    SwTagRow {
                        SwTag("ثبت پرداخت", selected = true, onClick = { open("f.payments") })
                        SwTag("ساخت دوره", onClick = { open("e.edit") })
                        SwTag("افزودن کاربر", onClick = { open("u.edit") })
                        SwTag("ساخت اطلاعیه", onClick = { open("m.notice") })
                        SwTag("تصمیم حقوق", onClick = { open("f.monthDetail") })
                    }
                }
            }

            // ── شاخص‌های کلیدی
            item {
                SwCard(Modifier.padding(horizontal = 16.dp)) {
                    kpis.chunked(2).forEachIndexed { r, row ->
                        if (r > 0) SwDivider()
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            row.forEachIndexed { i, k ->
                                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().swBg(Sw.Hairline))
                                KpiTile(k, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // ── نیازمند اقدام
            section("نیازمند اقدام", "${actions.size.fa()} مورد") {
                if (actions.isEmpty()) SwEmpty("همه‌چیز مرتب است", "موردی برای رسیدگی وجود ندارد.")
                else SwCard {
                    actions.forEachIndexed { i, a ->
                        if (i > 0) SwDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable(onClick = a.onClick).padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SwStatus(a.title, a.tone)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwText(a.count.fa(), SwType.Heading)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.InkMuted, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            // ── برنامه امروز
            section(if (todays.isNotEmpty()) "برنامه امروز" else "جلسات پیش‌رو",
                if (todays.isNotEmpty()) "${todays.size.fa()} جلسه" else null) {
                val rows = if (todays.isNotEmpty()) todays else upcoming
                if (rows.isEmpty()) SwEmpty("جلسه‌ای برنامه‌ریزی نشده", "برای ساخت جلسه، الگوی برنامه‌ی یک دوره را تنظیم کنید.", "ساخت دوره") { open("e.edit") }
                else SwCard {
                    rows.forEachIndexed { i, (c, s) ->
                        if (i > 0) SwDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable { open("e.session") }.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.width(52.dp)) {
                                SwText(hm(c.slot.startMin), SwType.Heading)
                                SwText(hm(c.slot.endMin), SwType.Label, Sw.InkMuted)
                            }
                            Box(Modifier.width(2.dp).fillMaxHeight().swBg(Sw.Accent))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(c.title, SwType.Title, maxLines = 1)
                                val teacher = store.user(c.teacherId)?.name ?: "—"
                                val whenLabel = if (todays.isNotEmpty()) "" else " · ${Jalali.label(s.date)}"
                                SwText("${c.room} · $teacher$whenLabel", SwType.Small, Sw.InkMuted, maxLines = 1)
                            }
                            SwStatus(s.status.label, s.status.tone)
                        }
                    }
                }
            }

            // ── مالی (فقط رییس)
            section("مالی و حقوق", "فقط رییس · داده نمایشی") {
                SwSegmented(listOf("۶ ماه", "۳ ماه"), range) { range = it }
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Legend("درآمد", Sw.Accent); Legend("هزینه", Sw.Ink)
                            SwText("میلیون تومان", SwType.Label, Sw.InkMuted)
                        }
                        PairBarChart(monthLabels, rev, exp)
                    }
                    SwDivider()
                    SwStatRow(listOf(
                        mil(Demo.revenue.last() - Demo.expense.last()) to "سود خالص ماه",
                        mil(Demo.collected) to "وصول‌شده",
                        mil(Demo.payrollDue) to "حقوق ماه",
                    ))
                }
                SwCard(Modifier.padding(0.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwProgressRow("وصول شهریه", "${mil(Demo.collected)} از ${mil(Demo.receivable)} میلیون", Demo.collected / Demo.receivable)
                        SwProgressRow("مطالبات معوق", "${mil(Demo.overdue)} میلیون", Demo.overdue / Demo.receivable, Sw.Negative)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwButton("داشبورد مالی", { open("f.dash") }, Modifier.weight(1f))
                    SwButton("تصمیم حقوق ماه", { open("f.monthDetail") }, Modifier.weight(1f), BtnKind.Secondary)
                }
            }

            // ── گزارش آموزشی
            section("گزارش آموزشگاه", "${st.courses.fa()} دوره") {
                SwCard {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Donut(st.statusCounts.map { it.second.toFloat() to it.first.tone.color }, st.courses.fa(), "دوره")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            st.statusCounts.forEach { (s, c) -> SwStatus("${s.label} (${c.fa()})", s.tone) }
                        }
                    }
                }
                SwText("پرشدن ظرفیت دوره‌ها", SwType.Label, Sw.InkMuted)
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        store.courses.forEach { c ->
                            val color = when (c.status) {
                                CourseStatus.FULL -> Sw.Caution
                                CourseStatus.PAUSED -> Sw.Negative
                                else -> Sw.Accent
                            }
                            SwProgressRow("${c.title} · ${c.category}", "${c.studentIds.size.fa()}/${c.capacity.fa()}", c.fillRatio, color)
                        }
                    }
                }
                SwText("پیشرفت جلسات", SwType.Label, Sw.InkMuted)
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        store.courses.forEach { c ->
                            SwProgressRow(c.title, "${c.doneCount.fa()} از ${c.liveCount.fa()} جلسه", c.sessionRatio, Sw.Ink)
                        }
                    }
                }
                SwText("ترکیب نقش‌ها", SwType.Label, Sw.InkMuted)
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        RBAC_ROLES.forEach { r ->
                            val c = store.users.count { r.id in it.roles }
                            SwProgressRow(r.label, c.fa(), if (store.users.isEmpty()) 0f else c.toFloat() / store.users.size)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwButton("گزارش آموزشگاه", { open("r.center") }, Modifier.weight(1f))
                    SwButton("گزارش دوره", { open("r.course") }, Modifier.weight(1f), BtnKind.Secondary)
                }
            }

            // ── حضور
            section("روند حضور", "۸ هفته اخیر · داده نمایشی") {
                SwCard {
                    Column(Modifier.padding(16.dp)) {
                        LineChart(Demo.attendanceWeekly, (1..8).map { it.fa() }, 70f, 100f)
                    }
                }
            }

            // ── ارتباطات
            section("ارتباطات", "این هفته · داده نمایشی") {
                SwCard {
                    SwStatRow(listOf(
                        Demo.smsWeek.fa() to "پیامک ارسالی",
                        pct(Demo.smsDelivery) to "نرخ تحویل",
                        Demo.postersActive.fa() to "پوستر فعال",
                        Demo.noticesActive.fa() to "اطلاعیه فعال",
                    ))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwButton("گزارش ارسال پیامک", { open("m.report") }, Modifier.weight(1f), BtnKind.Secondary)
                    SwButton("پیامک انبوه", { onOpenTab(ShellTab.Messages) }, Modifier.weight(1f))
                }
            }

            // ── امنیت
            section("دسترسی و امنیت", "فقط رییس · زنده") {
                SwCard {
                    SwStatRow(listOf(
                        sec.score().fa() to "امتیاز امنیت",
                        sec.sessions.size.fa() to "نشست فعال",
                        st.locked.fa() to "حساب قفل‌شده",
                        sec.failedSince(24).fa() to "ناموفق ۲۴ساعته",
                    ))
                }
                val feed = sec.audit.take(5).map { it.actor to "${it.action} · ${it.target}" }
                SwCard {
                    feed.forEachIndexed { i, (who, what) ->
                        if (i > 0) SwDivider()
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(what, SwType.Small, maxLines = 2)
                            SwText(who, SwType.Label, Sw.InkMuted)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwButton("داشبورد امنیتی", { open("a.dash") }, Modifier.weight(1f))
                    SwButton("Audit log", { open("a.audit") }, Modifier.weight(1f), BtnKind.Secondary)
                }
            }

            // ── فهرست کامل امکانات
            section("همه‌ی امکانات", "${FeatureCatalog.groups.sumOf { it.onDashboard.size }.fa()} صفحه") {
                FeatureCatalog.groups.forEach { g ->
                    val isOpen = g.id in expanded
                    SwCard(selected = isOpen) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { if (isOpen) expanded.remove(g.id) else expanded.add(g.id) }
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SwText(g.title, SwType.Title)
                                    if (g.ownerOnly) SwTag("فقط رییس")
                                }
                                SwText(g.subtitle, SwType.Small, Sw.InkMuted)
                            }
                            SwText("${g.onDashboard.size.fa()} صفحه", SwType.Label, Sw.Accent)
                        }
                        if (isOpen) {
                            SwDivider()
                            g.onDashboard.chunked(2).forEachIndexed { r, pair ->
                                if (r > 0) SwDivider()
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                    pair.forEachIndexed { i, f ->
                                        if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().swBg(Sw.Hairline))
                                        Row(
                                            Modifier.weight(1f).fillMaxHeight().clickable { onOpenFeature(f) }.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(Modifier.size(6.dp).swBg(Sw.Accent))
                                            SwText(f.title, SwType.Small, maxLines = 2)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                SwText(
                    "فهرست کاربران، پیامک انبوه، نظارت بر گفتگوها و تنظیمات روی نوار پایین هستند.",
                    SwType.Label, Sw.InkMuted,
                )
            }
        }
    }
}

/* ═════════════════════════ Pieces ═════════════════════════ */

@Composable
private fun KpiTile(k: Kpi, modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SwText(k.label, SwType.Label, Sw.InkMuted, maxLines = 2)
        SwText(k.value, SwType.Display.copy(fontSize = 26.sp), maxLines = 1)
        if (k.delta != null) SwStatus(k.delta, k.tone)
    }
}

@Composable
internal fun Legend(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).swBg(color))
        SwText(text, SwType.Label)
    }
}

/* ═════════════════════════ Charts (Canvas) ═════════════════════════
 * ایندکس ۰ همیشه در سمت شروع (راست در RTL) است تا با ترتیب برچسب‌ها هم‌جهت بماند.
 */

@Composable
internal fun PairBarChart(labels: List<String>, a: List<Float>, b: List<Float>) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val maxV = (maxOf(a.max(), b.max()) * 1.15f).coerceAtLeast(1f)
    Column {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * i / 3f
                drawLine(Sw.Hairline, Offset(0f, y), Offset(w, y), 1.dp.toPx())
            }
            val slot = w / a.size
            val bw = slot * 0.26f
            val gap = 1.dp.toPx()
            for (i in a.indices) {
                val cx = if (rtl) w - slot * (i + 0.5f) else slot * (i + 0.5f)
                val ha = h * a[i] / maxV
                val hb = h * b[i] / maxV
                drawRect(Sw.Accent, Offset(cx - bw - gap, h - ha), Size(bw, ha))
                drawRect(Sw.Ink, Offset(cx + gap, h - hb), Size(bw, hb))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { SwText(it, SwType.Label, Sw.InkMuted, Modifier.weight(1f), maxLines = 1, align = TextAlign.Center) }
        }
    }
}

@Composable
private fun LineChart(values: List<Float>, labels: List<String>, min: Float, max: Float) {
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
            labels.forEach { SwText(it, SwType.Label, Sw.InkMuted, Modifier.weight(1f), align = TextAlign.Center) }
        }
        Spacer(Modifier.height(4.dp))
        SwText("هفته‌ها · محور عمودی: ${"70".toFa()} تا ${"100".toFa()} درصد", SwType.Label, Sw.InkMuted)
    }
}

@Composable
private fun Donut(parts: List<Pair<Float, Color>>, centerTop: String, centerBottom: String) {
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
                    drawArc(c, start, (sweep - 2f).coerceAtLeast(1f), false, tl, box, style = Stroke(stroke))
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

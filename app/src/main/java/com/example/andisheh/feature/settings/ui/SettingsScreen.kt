package com.example.andisheh.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwField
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
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.core.model.TEACHING_DAYS
import com.example.andisheh.feature.settings.model.Holiday
import com.example.andisheh.feature.settings.model.HolidayKind
import com.example.andisheh.feature.settings.model.Room
import com.example.andisheh.feature.settings.model.RoomKind
import com.example.andisheh.feature.settings.model.SettingsStore
import com.example.andisheh.feature.settings.model.Term
import com.example.andisheh.feature.settings.model.TermPhase
import com.example.andisheh.feature.settings.model.fmtHours
import com.example.andisheh.feature.settings.model.termTitleFor
import com.example.andisheh.navigation.FeatureCatalog
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import com.example.andisheh.core.designsystem.SwConfirm
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.SwAppearanceSection
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Settings ═════════════════════════
 * صفحه‌ی تنظیمات: عمومی · اتاق‌ها · ترم‌ها · تعطیلات رسمی
 * (نقشه‌ی «گزارش و تنظیمات» در FeatureCatalog: s.rooms / s.terms / s.holidays)
 */

private val settingsTabs = listOf(
    "general" to "عمومی", "rooms" to "اتاق‌ها", "terms" to "ترم‌ها", "holidays" to "تعطیلات رسمی",
)

private val SET_MONTHS = listOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
)

internal fun settingsTabFor(featureId: String) = when (featureId) {
    "s.rooms" -> "rooms"
    "s.terms" -> "terms"
    "s.holidays" -> "holidays"
    else -> "general"
}

@Composable
internal fun SettingsScreen(
    store: SchoolStore,
    settings: SettingsStore,
    startTab: String = "general",
    modifier: Modifier = Modifier,
) {
    var tab by remember(startTab) { mutableStateOf(startTab) }
    Column(modifier.fillMaxSize()) {
        SwHeader("آموزشگاه هوشمند خواجه نصیر", "تنظیمات")
        SwTabs(settingsTabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                "rooms" -> RoomsTab(settings)
                "terms" -> TermsTab(settings)
                "holidays" -> HolidaysTab(settings)
                else -> GeneralTab(settings) { tab = it }
            }
        }
    }
}

/* ═════════════════════════ Shared bits ═════════════════════════ */

@Composable
private fun SetList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = SwTabListPad,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

private fun LazyListScope.block(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.padding(top = 12.dp)) {
            SwSectionTitle(title, trailing)
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
private fun SetConfirm(
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    onConfirm: () -> Unit,
) {
    SwConfirm(title, message, confirm, onDismiss, danger, onConfirm)
}

@Composable
private fun MiniStats(items: List<Pair<String, String>>) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { (v, l) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(v, SwType.Title, maxLines = 1)
                SwText(l, SwType.Label, Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun JalaliField(label: String, value: String, onChange: (String) -> Unit) {
    val parsed = Jalali.parse(value)
    SwField(
        label, value, onChange,
        placeholder = "۱۴۰۵/۰۹/۱۵",
        mono = true,
        helper = parsed?.let { Jalali.label(it) } ?: "قالب: سال/ماه/روز — مثلاً ۱۴۰۵/۰۹/۱۵",
    )
}

@Composable
private fun HourStepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        SwText(label, SwType.Body)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("−", { onChange(value - 1) }, Modifier.width(48.dp), BtnKind.Secondary, enabled = value > min)
            SwText(
                String.format(Locale.US, "%02d:00", value).toFa(), SwType.Mono,
                modifier = Modifier.width(52.dp), align = TextAlign.Center,
            )
            SwButton("+", { onChange(value + 1) }, Modifier.width(48.dp), BtnKind.Secondary, enabled = value < max)
        }
    }
}

private fun pct(f: Float) = "${(f * 100).roundToInt().fa()}٪"

/* ═════════════════════════ ۱. عمومی ═════════════════════════ */

@Composable
private fun GeneralTab(st: SettingsStore, goto: (String) -> Unit) {
    val toast = LocalToast.current
    val p = st.prefs
    val today = remember { LocalDate.now() }

    var name by remember { mutableStateOf(p.schoolName) }
    var phone by remember { mutableStateOf(p.phone) }
    var sender by remember { mutableStateOf(p.smsSender) }
    val dirty = name != p.schoolName || phone != p.phone || sender != p.smsSender

    val term = st.currentTerm(today)
    val daysLeft = term?.let { ChronoUnit.DAYS.between(today, it.end).toInt() }
    val upcoming = st.holidays.count { !it.date.isBefore(today) }
    val findings = st.findings(today)

    SetList {
        item { SwAppearanceSection() }
        item {
            SwStatRow(
                listOf(
                    st.rooms.count { it.active }.fa() to "اتاق فعال",
                    (daysLeft?.fa() ?: "—") to "روز تا پایان ترم",
                    upcoming.fa() to "تعطیلی پیش‌رو",
                )
            )
        }

        block("سلامت پیکربندی", if (findings.isEmpty()) "بدون مشکل" else "${findings.size.fa()} مورد") {
            if (findings.isEmpty()) {
                SwCard(tint = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SwStatus("پیکربندی سالم است", Tone.Positive)
                        SwText("اتاق‌ها، ترم‌ها و تعطیلات با دوره‌ها هم‌خوانی دارند.", SwType.Small, Sw.InkMuted)
                    }
                }
            } else findings.forEach { f ->
                SwCard(onClick = { goto(f.tab) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SwStatus(f.title, f.tone)
                        SwText(f.detail, SwType.Small, Sw.InkMuted)
                    }
                }
            }
        }

        if (term != null) block("ترم جاری", term.title) {
            SwCard(tint = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwText("${Jalali.format(term.start)}  تا  ${Jalali.format(term.end)}", SwType.Mono)
                    val elapsed = ChronoUnit.DAYS.between(term.start, today).toFloat() / term.days
                    SwProgressRow("گذشته از ترم", pct(elapsed.coerceIn(0f, 1f)), elapsed)
                }
            }
        }

        block("پروفایل آموزشگاه") {
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwField("نام آموزشگاه", name, { name = it })
                    SwField("تلفن تماس", phone, { phone = normalizeFa(it) }, keyboard = KeyboardType.Phone, mono = true, placeholder = "02100000000")
                    SwField(
                        "سرشماره‌ی ارسال پیامک", sender, { sender = normalizeFa(it) },
                        keyboard = KeyboardType.Phone, mono = true, placeholder = "3000xxxx",
                        helper = "در پیامک‌های انبوه به‌عنوان فرستنده نمایش داده می‌شود",
                    )
                    SwButton(
                        "ذخیره‌ی تغییرات",
                        {
                            if (name.trim().isEmpty()) toast("نام آموزشگاه نباید خالی باشد")
                            else {
                                p.schoolName = name.trim(); p.phone = phone.trim(); p.smsSender = sender.trim()
                                toast("پروفایل آموزشگاه ذخیره شد")
                            }
                        },
                        Modifier.fillMaxWidth(), enabled = dirty,
                    )
                }
            }
        }

        block("ساعات آموزشی", "مبنای محاسبه‌ی بهره‌وری اتاق") {
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HourStepper("شروع روز آموزشی", p.dayStartHour, 6, p.dayEndHour - 1) { p.dayStartHour = it }
                    SwDivider()
                    HourStepper("پایان روز آموزشی", p.dayEndHour, p.dayStartHour + 1, 23) { p.dayEndHour = it }
                    SwText(
                        "${TEACHING_DAYS.count().fa()} روز آموزشی در هفته (شنبه تا پنجشنبه) · ظرفیت هفتگی هر اتاق ${fmtHours(st.weeklyCapacityMinutes())} ساعت",
                        SwType.Label, Sw.InkMuted,
                    )
                }
            }
        }

        block("رفتار سیستم") {
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwCheckRow("اطلاع‌رسانی غیبت به والد", p.notifyAbsence) { p.notifyAbsence = it }
                    SwCheckRow("هشدار کم‌بودن ظرفیت دوره‌ها", p.warnLowFill) { p.warnLowFill = it }
                    SwCheckRow("لغو خودکار جلسه‌ها هنگام ثبت تعطیلی", p.autoCancelOnHoliday) { p.autoCancelOnHoliday = it }
                    SwText(
                        "این گزینه‌ها در ترجیحات ذخیره می‌شوند؛ ماژول پیامک و اعلان باید مقدارشان را بخواند.",
                        SwType.Label, Sw.InkMuted,
                    )
                }
            }
        }
    }
}

/* ═════════════════════════ ۲. اتاق‌ها ═════════════════════════ */

@Composable
private fun RoomsTab(st: SettingsStore) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Room?>(null) }
    val active = st.rooms.filter { it.active }
    val avg = if (active.isEmpty()) 0f else active.map { st.utilization(it) }.average().toFloat()

    SetList {
        item {
            SwStatRow(
                listOf(
                    st.rooms.size.fa() to "کل اتاق‌ها",
                    active.sumOf { it.seats }.fa() to "مجموع صندلی",
                    pct(avg) to "میانگین بهره‌وری",
                )
            )
        }
        item { SwButton("افزودن اتاق", { creating = true }, Modifier.fillMaxWidth()) }
        if (st.rooms.isEmpty()) item { SwEmpty("اتاقی تعریف نشده", "برای تخصیص مکان به دوره‌ها ابتدا اتاق اضافه کنید.") }
        items(st.rooms, key = { it.id }) { r ->
            val used = st.coursesIn(r)
            val u = st.utilization(r)
            SwCard(onClick = { editing = r }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(r.name, SwType.Title)
                            SwText("${r.kind.label} · ${r.seats.fa()} صندلی", SwType.Small, Sw.InkMuted)
                        }
                        SwStatus(if (r.active) "فعال" else "غیرفعال", if (r.active) Tone.Positive else Tone.Neutral)
                    }
                    SwProgressRow(
                        "بهره‌وری هفتگی",
                        "${pct(u)} · ${fmtHours(st.weeklyMinutes(r))} ساعت",
                        u,
                        if (u > 0.8f) Sw.Caution else Sw.Accent,
                    )
                    if (used.isEmpty()) SwText("هیچ دوره‌ای به این اتاق اختصاص ندارد", SwType.Label, Sw.InkMuted)
                    else SwTagRow { used.forEach { SwTag(it.title) } }
                }
            }
        }
    }

    if (creating) RoomDialog(st, null) { creating = false }
    editing?.let { r -> RoomDialog(st, r) { editing = null } }
}

@Composable
private fun RoomDialog(st: SettingsStore, existing: Room?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: RoomKind.CLASS) }
    var seats by remember { mutableStateOf(existing?.seats?.toString() ?: "") }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    SwDialog(if (existing == null) "افزودن اتاق" else "ویرایش اتاق", onDismiss, subtitle = existing?.name) {
        SwField("نام اتاق", name, { name = it; error = null }, placeholder = "مثلاً کلاس ۳۰۱")
        SwText("نوع", SwType.Label, Sw.InkMuted)
        SwTagRow { RoomKind.entries.forEach { k -> SwTag(k.label, selected = kind == k, onClick = { kind = k }) } }
        SwField(
            "ظرفیت (تعداد صندلی)", seats,
            { seats = normalizeFa(it).filter(Char::isDigit).take(3); error = null },
            keyboard = KeyboardType.Number, mono = true, placeholder = "12",
        )
        if (existing != null) {
            SwCheckRow("اتاق فعال است", active) { active = it; error = null }
            val n = st.coursesIn(existing).size
            if (n > 0) SwText("${n.fa()} دوره از این اتاق استفاده می‌کند؛ تغییر نام در همه‌ی آن‌ها اعمال می‌شود.", SwType.Label, Sw.InkMuted)
        }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "ذخیره",
                {
                    val s = seats.toIntOrNull() ?: 0
                    val err = if (existing == null) st.addRoom(name, kind, s) else st.updateRoom(existing.id, name, kind, s, active)
                    if (err != null) error = err else { toast(if (existing == null) "اتاق اضافه شد" else "اتاق ذخیره شد"); onDismiss() }
                },
                Modifier.weight(1f),
            )
        }
        if (existing != null) SwButton("حذف اتاق", { confirmDelete = true }, Modifier.fillMaxWidth(), BtnKind.Danger)
    }

    if (confirmDelete && existing != null) {
        SetConfirm("حذف اتاق", "اتاق «${existing.name}» حذف شود؟", "حذف", { confirmDelete = false }) {
            val err = st.deleteRoom(existing.id)
            if (err != null) toast(err) else { toast("اتاق حذف شد"); onDismiss() }
        }
    }
}

/* ═════════════════════════ ۳. ترم‌ها ═════════════════════════ */

@Composable
private fun TermsTab(st: SettingsStore) {
    val today = remember { LocalDate.now() }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Term?>(null) }
    val current = st.currentTerm(today)

    SetList {
        item {
            SwStatRow(
                listOf(
                    st.terms.size.fa() to "ترم تعریف‌شده",
                    (current?.title?.removePrefix("ترم ") ?: "—") to "ترم جاری",
                    st.terms.count { it.phase(today) == TermPhase.UPCOMING }.fa() to "ترم آینده",
                )
            )
        }
        item { SwButton("افزودن ترم", { creating = true }, Modifier.fillMaxWidth()) }
        if (st.terms.isEmpty()) item { SwEmpty("ترمی تعریف نشده", "با تعریف ترم، گزارش‌ها را می‌توان بر پایه‌ی ترم جاری دید.") }
        items(st.terms, key = { it.id }) { t ->
            val phase = t.phase(today)
            val cs = st.coursesIn(t)
            val ss = st.sessionsIn(t)
            val done = ss.count { it.status == SessionStatus.DONE }
            SwCard(selected = phase == TermPhase.CURRENT, onClick = { editing = t }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(t.title, SwType.Title)
                            SwText("${Jalali.format(t.start)}  تا  ${Jalali.format(t.end)}", SwType.Mono, Sw.InkMuted)
                        }
                        SwStatus(phase.label, phase.tone)
                    }
                    if (phase == TermPhase.CURRENT) {
                        val r = (ChronoUnit.DAYS.between(t.start, today).toFloat() / t.days).coerceIn(0f, 1f)
                        SwProgressRow("گذشته از ترم", pct(r), r)
                    }
                    SwDivider()
                    MiniStats(
                        listOf(
                            t.days.fa() to "روز",
                            cs.size.fa() to "دوره",
                            "${done.fa()}/${ss.size.fa()}" to "جلسه‌ی برگزارشده",
                        )
                    )
                }
            }
        }
    }

    if (creating) TermDialog(st, null) { creating = false }
    editing?.let { t -> TermDialog(st, t) { editing = null } }
}

@Composable
private fun TermDialog(st: SettingsStore, existing: Term?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var start by remember { mutableStateOf(existing?.let { Jalali.format(it.start) } ?: "") }
    var end by remember { mutableStateOf(existing?.let { Jalali.format(it.end) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val suggestion = Jalali.parse(start)?.let { termTitleFor(it) }

    SwDialog(if (existing == null) "افزودن ترم" else "ویرایش ترم", onDismiss, subtitle = existing?.title) {
        SwField(
            "عنوان ترم", title, { title = it; error = null },
            placeholder = suggestion ?: "ترم پاییز ۱۴۰۵",
            helper = "اگر خالی بماند، از تاریخ شروع ساخته می‌شود",
        )
        JalaliField("تاریخ شروع", start) { start = it; error = null }
        JalaliField("تاریخ پایان", end) { end = it; error = null }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "ذخیره",
                {
                    val s = Jalali.parse(start)
                    val e = Jalali.parse(end)
                    val err = if (existing == null) st.addTerm(title, s, e) else st.updateTerm(existing.id, title, s, e)
                    if (err != null) error = err else { toast(if (existing == null) "ترم اضافه شد" else "ترم ذخیره شد"); onDismiss() }
                },
                Modifier.weight(1f),
            )
        }
        if (existing != null) SwButton("حذف ترم", { confirmDelete = true }, Modifier.fillMaxWidth(), BtnKind.Danger)
    }

    if (confirmDelete && existing != null) {
        SetConfirm("حذف ترم", "«${existing.title}» حذف شود؟ دوره‌ها و جلسه‌ها تغییری نمی‌کنند.", "حذف", { confirmDelete = false }) {
            st.deleteTerm(existing.id)
            toast("ترم حذف شد")
            onDismiss()
        }
    }
}

/* ═════════════════════════ ۴. تعطیلات رسمی ═════════════════════════ */

@Composable
private fun HolidaysTab(st: SettingsStore) {
    val toast = LocalToast.current
    val today = remember { LocalDate.now() }
    var filter by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var cancelFor by remember { mutableStateOf<Holiday?>(null) }
    var deleteFor by remember { mutableStateOf<Holiday?>(null) }

    val upcoming = st.holidays.filter { !it.date.isBefore(today) }
    val clashes = upcoming.count { st.affected(it).isNotEmpty() }
    val list = st.holidays.filter { h ->
        when (filter) {
            0 -> !h.date.isBefore(today)
            1 -> true
            2 -> h.kind == HolidayKind.OFFICIAL
            else -> h.kind == HolidayKind.CUSTOM
        }
    }.sortedBy { it.date }

    SetList {
        item {
            SwStatRow(
                listOf(
                    upcoming.size.fa() to "تعطیلی پیش‌رو",
                    clashes.fa() to "با جلسه تداخل دارد",
                    st.holidays.count { it.kind == HolidayKind.CUSTOM }.fa() to "تعطیلی داخلی",
                )
            )
        }
        item { SwButton("ثبت تعطیلی", { adding = true }, Modifier.fillMaxWidth()) }
        item { SwSegmented(listOf("پیش‌رو", "همه", "رسمی", "داخلی"), filter) { filter = it } }
        if (list.isEmpty()) item { SwEmpty("موردی نیست", "برای این فیلتر تعطیلی‌ای ثبت نشده است.") }
        items(list, key = { it.id }) { h ->
            val hit = st.affected(h)
            val past = h.date.isBefore(today)
            val (_, jm, jd) = Jalali.fromDate(h.date)
            SwCard(tint = hit.isNotEmpty()) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        Modifier.width(52.dp).swBg(if (past) Sw.Paper else Sw.AccentTint).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SwText(jd.fa(), SwType.Heading, if (past) Sw.InkMuted else Sw.Accent)
                        SwText(SET_MONTHS[jm - 1], SwType.Label, Sw.InkMuted, maxLines = 1)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(h.title, SwType.Title, if (past) Sw.InkMuted else Sw.Ink)
                                SwText(Jalali.label(h.date), SwType.Small, Sw.InkMuted)
                            }
                            SwStatus(h.kind.label, h.kind.tone)
                        }
                        if (hit.isNotEmpty()) {
                            SwStatus("${hit.size.fa()} جلسه‌ی برنامه‌ریزی‌شده در این روز", Tone.Caution)
                            SwText(hit.joinToString("، ") { it.first.title }, SwType.Label, Sw.InkMuted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (hit.isNotEmpty()) SwButton("لغو جلسه‌ها", { cancelFor = h }, kind = BtnKind.Secondary)
                            SwButton("حذف", { deleteFor = h }, kind = BtnKind.Text)
                        }
                    }
                }
            }
        }
    }

    if (adding) HolidayDialog(st) { adding = false }

    cancelFor?.let { h ->
        val n = st.affected(h).size
        SetConfirm(
            "لغو جلسه‌ها", "${n.fa()} جلسه در ${Jalali.label(h.date)} لغو می‌شود و در گزارش تغییرات هر دوره ثبت خواهد شد.",
            "لغو جلسه‌ها", { cancelFor = null },
        ) { toast("${st.cancelAffected(h).fa()} جلسه لغو شد") }
    }
    deleteFor?.let { h ->
        SetConfirm("حذف تعطیلی", "«${h.title}» از فهرست حذف شود؟", "حذف", { deleteFor = null }) {
            st.deleteHoliday(h.id)
            toast("تعطیلی حذف شد")
        }
    }
}

@Composable
private fun HolidayDialog(st: SettingsStore, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Jalali.format(LocalDate.now().plusDays(1))) }
    var kind by remember { mutableStateOf(HolidayKind.OFFICIAL) }
    var error by remember { mutableStateOf<String?>(null) }
    val planned = Jalali.parse(date)?.let { st.plannedOn(it) } ?: 0

    SwDialog("ثبت تعطیلی", onDismiss) {
        SwField("عنوان", title, { title = it; error = null }, placeholder = "مثلاً تاسوعا")
        JalaliField("تاریخ", date) { date = it; error = null }
        SwText("نوع", SwType.Label, Sw.InkMuted)
        SwTagRow { HolidayKind.entries.forEach { k -> SwTag(k.label, selected = kind == k, onClick = { kind = k }) } }
        if (planned > 0) {
            SwStatus(
                if (st.prefs.autoCancelOnHoliday) "${planned.fa()} جلسه‌ی آن روز خودکار لغو می‌شود"
                else "${planned.fa()} جلسه‌ی برنامه‌ریزی‌شده در این روز هست",
                Tone.Caution,
            )
        }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "ثبت",
                {
                    val err = st.addHoliday(title, Jalali.parse(date), kind)
                    if (err != null) error = err else {
                        toast(if (planned > 0 && st.prefs.autoCancelOnHoliday) "تعطیلی ثبت و ${planned.fa()} جلسه لغو شد" else "تعطیلی ثبت شد")
                        onDismiss()
                    }
                },
                Modifier.weight(1f),
            )
        }
    }
}

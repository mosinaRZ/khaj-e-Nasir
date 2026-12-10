package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwShape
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
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.comms.model.Audience
import com.example.andisheh.feature.comms.model.BatchStatus
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.DeliveryStatus
import com.example.andisheh.feature.comms.model.Recipient
import com.example.andisheh.feature.comms.model.SMS_CONFIRM_THRESHOLD
import com.example.andisheh.feature.comms.model.SMS_MAX_PARTS
import com.example.andisheh.feature.comms.model.SMS_PART_PRICE
import com.example.andisheh.feature.comms.model.SMS_TOKENS
import com.example.andisheh.feature.comms.model.SmsBatch
import com.example.andisheh.feature.comms.model.SmsCategory
import com.example.andisheh.feature.comms.model.SmsTemplate
import com.example.andisheh.feature.comms.model.cmMoney
import com.example.andisheh.feature.comms.model.cmPct
import com.example.andisheh.feature.comms.model.smsLength
import com.example.andisheh.feature.comms.model.unknownTokens
import com.example.andisheh.feature.security.model.agoLabel
import com.example.andisheh.feature.security.model.fmtWhen
import com.example.andisheh.feature.settings.model.SettingsStore
import com.example.andisheh.core.designsystem.SwSpace
import com.example.andisheh.core.designsystem.swGlass

/* ═════════════════════════ SMS ═════════════════════════
 * صفحه‌ی پیامک: ارسال انبوه با پیش‌نمایش · دسته‌ها و تأیید ارسال · گزارش · قالب‌ها
 * (FeatureCatalog: m.bulk / m.categories / m.report / m.templates)
 */

internal fun smsTabFor(featureId: String) = when (featureId) {
    "m.categories" -> "categories"
    "m.report" -> "report"
    "m.templates" -> "templates"
    else -> "send"
}

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

@Composable
internal fun SmsScreen(
    store: SchoolStore,
    comms: CommsStore,
    settings: SettingsStore,
    startTab: String = "send",
    modifier: Modifier = Modifier,
) {
    var tab by remember(startTab) { mutableStateOf(startTab) }
    val pending = comms.pendingCount
    val tabs = listOf(
        "send" to "ارسال",
        "categories" to if (pending > 0) "دسته‌ها و تأیید (${pending.fa()})" else "دسته‌ها و تأیید",
        "report" to "گزارش",
        "templates" to "قالب‌ها",
    )
    Column(modifier.fillMaxSize()) {
        SwHeader("ارتباطات", "پیامک انبوه")
        SwTabs(tabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                "categories" -> CategoriesTab(comms)
                "report" -> ReportTab(comms)
                "templates" -> TemplatesTab(comms) { tab = "send" }
                else -> SendTab(store, comms, settings) { tab = "report" }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SwText(label, SwType.Small, Sw.InkMuted, Modifier.width(84.dp))
        SwText(value, SwType.Small, modifier = Modifier.weight(1f))
    }
}

/** حباب پیام (شبیه صفحه‌ی گوشی) */
@Composable
private fun Bubble(text: String) {
    Box(Modifier.fillMaxWidth().swGlass(SwShape).padding(SwSpace.Gap)) {
        SwText(text, SwType.Body)
    }
}

/* ═════════════════════════ ۱. ارسال ═════════════════════════ */

@Composable
private fun SendTab(store: SchoolStore, comms: CommsStore, settings: SettingsStore, gotoReport: () -> Unit) {
    val d = comms.draft
    val a = d.audience
    val cat = comms.category(d.categoryId)
    val res = comms.resolve(a)
    val n = res.sendable.size

    var previewIdx by remember { mutableStateOf(0) }
    var previewMode by remember { mutableStateOf(0) }
    var confirming by remember { mutableStateOf(false) }

    val idx = if (n == 0) 0 else previewIdx.coerceIn(0, n - 1)
    val sampleRecipient = res.sendable.getOrNull(idx) ?: Recipient("", "مخاطب نمونه", "", null, null)
    val sample = comms.render(d.body, sampleRecipient, a, cat)
    val len = smsLength(sample)
    val totalParts = if (n == 0) len.parts else res.sendable.sumOf { smsLength(comms.render(d.body, it, a, cat)).parts }
    val cost = totalParts * SMS_PART_PRICE
    val unknown = unknownTokens(d.body)
    val sender = settings.prefs.smsSender
    val canSend = n > 0 && d.body.isNotBlank() && unknown.isEmpty() && cat != null

    CmList {
        item {
            SwStatRow(
                listOf(
                    n.fa() to "گیرنده‌ی معتبر",
                    totalParts.fa() to "مجموع بخش‌ها",
                    cmMoney(cost).removeSuffix(" تومان") to "هزینه (تومان)",
                )
            )
        }

        /* ── مخاطبان ── */
        cmBlock("۱. مخاطبان", if (a.isEmpty) "انتخاب نشده" else comms.audienceLabel(a)) {
            SwText("انتخاب سریع", SwType.Label, Sw.InkMuted)
            val students = Audience(roles = setOf("student"))
            val parents = Audience(roles = setOf("parent"))
            val teachers = Audience(roles = setOf("teacher"))
            val inactive = Audience(statuses = setOf(AccountStatus.UNACTIVATED))
            SwTagRow {
                SwTag("همه‌ی دانشجویان", selected = a == students) { d.audience = students }
                SwTag("همه‌ی والدین", selected = a == parents) { d.audience = parents }
                SwTag("مدرسان", selected = a == teachers) { d.audience = teachers }
                SwTag("حساب فعال‌نشده", selected = a == inactive) { d.audience = inactive }
                SwTag("پاک‌کردن") { d.audience = Audience() }
            }
            SwText("نقش", SwType.Label, Sw.InkMuted)
            SwTagRow {
                RBAC_ROLES.forEach { r ->
                    SwTag(r.label, selected = r.id in a.roles) { d.audience = a.copy(roles = a.roles.toggle(r.id)) }
                }
            }
            SwText("دوره", SwType.Label, Sw.InkMuted)
            SwTagRow {
                store.courses.forEach { c ->
                    SwTag(c.title, selected = c.id in a.courseIds) { d.audience = a.copy(courseIds = a.courseIds.toggle(c.id)) }
                }
            }
            SwText("وضعیت حساب", SwType.Label, Sw.InkMuted)
            SwTagRow {
                AccountStatus.entries.forEach { s ->
                    SwTag(s.label, selected = s in a.statuses) { d.audience = a.copy(statuses = a.statuses.toggle(s)) }
                }
            }
            SwText(
                "فیلترها با هم ترکیب می‌شوند (نقش ∩ دوره ∩ وضعیت). با انتخاب «والد» و یک دوره، والدین دانشجویان همان دوره انتخاب می‌شوند.",
                SwType.Label, Sw.InkMuted,
            )
            if (!a.isEmpty) SwCard(tint = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwStatus("${n.fa()} گیرنده با شماره‌ی معتبر", if (n > 0) Tone.Positive else Tone.Negative)
                    if (res.skipped.isNotEmpty()) {
                        SwStatus("${res.skipped.size.fa()} نفر بدون شماره‌ی معتبر کنار گذاشته می‌شوند", Tone.Caution)
                        SwText(res.skipped.joinToString("، ") { "${it.name} (${it.problem})" }, SwType.Label, Sw.InkMuted)
                    }
                    if (res.duplicates > 0) SwText("${res.duplicates.fa()} شماره‌ی تکراری فقط یک‌بار پیامک می‌گیرد.", SwType.Label, Sw.InkMuted)
                    val viaCount = res.sendable.count { it.via != null }
                    if (viaCount > 0) SwText("${viaCount.fa()} دانشجوی بدون شماره، از طریق شماره‌ی والد پیامک می‌گیرند.", SwType.Label, Sw.InkMuted)
                }
            }
        }

        /* ── متن ── */
        cmBlock("۲. متن پیام") {
            SwText("دسته", SwType.Label, Sw.InkMuted)
            SwTagRow {
                comms.categories.forEach { c -> SwTag(c.title, selected = c.id == d.categoryId) { d.categoryId = c.id } }
            }
            if (cat != null) {
                SwText(cat.hint, SwType.Small, Sw.InkMuted)
                if (cat.needsApproval) SwStatus("پس از تأیید رییس ارسال می‌شود", Tone.Caution)
                if (cat.optOutFooter) SwStatus("«لغو ۱۱» به پایان هر پیام افزوده می‌شود", Tone.Neutral)
            }
            if (comms.templates.isNotEmpty()) {
                SwText("قالب‌ها", SwType.Label, Sw.InkMuted)
                SwTagRow {
                    comms.templates.forEach { t ->
                        SwTag(t.title, selected = d.body == t.body) { d.body = t.body; d.categoryId = t.categoryId }
                    }
                }
            }
            SwField("عنوان در گزارش (اختیاری)", d.title, { d.title = it }, placeholder = "مثلاً یادآوری آزمون")
            SwField(
                "متن پیامک", d.body, { d.body = it },
                placeholder = "سلام {نام}، جلسه‌ی «{دوره}» فردا برگزار می‌شود.",
                singleLine = false,
            )
            SwText("درج متغیر", SwType.Label, Sw.InkMuted)
            SwTagRow { SMS_TOKENS.forEach { tk -> SwTag(tk) { d.body = d.body + tk } } }
            if (unknown.isNotEmpty()) SwStatus("متغیر ناشناخته: ${unknown.joinToString("، ")}", Tone.Negative)
            SwProgressRow(
                "طول پیام نمونه",
                "${len.chars.fa()} نویسه · ${len.parts.fa()} بخش",
                len.parts.toFloat() / SMS_MAX_PARTS,
                when {
                    len.parts > SMS_MAX_PARTS -> Sw.Negative
                    len.parts >= 3 -> Sw.Caution
                    else -> Sw.Accent
                },
            )
            SwText(
                "${if (len.unicode) "فارسی (یونیکد)" else "لاتین"} · هر بخش ${len.perPart.fa()} نویسه · حداکثر ${SMS_MAX_PARTS.fa()} بخش",
                SwType.Label, Sw.InkMuted,
            )
        }

        /* ── پیش‌نمایش ── */
        cmBlock("۳. پیش‌نمایش", if (n > 0) "${(idx + 1).fa()} از ${n.fa()}" else null) {
            SwSegmented(listOf("پیام", "فهرست گیرندگان"), previewMode) { previewMode = it }
            if (previewMode == 0) {
                SwCard(tint = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SwText("از: ${sender.ifBlank { "—" }}", SwType.Mono, Sw.InkMuted)
                            SwText(
                                "به: ${sampleRecipient.name}" + if (sampleRecipient.phone.isNotEmpty()) " · ${sampleRecipient.phone.toFa()}" else "",
                                SwType.Label, Sw.InkMuted, maxLines = 1,
                            )
                        }
                        Bubble(if (d.body.isBlank()) "متن پیام را بنویسید تا پیش‌نمایش ساخته شود." else sample)
                        if (sampleRecipient.via != null) SwText("ارسال به شماره‌ی والد (${sampleRecipient.via})", SwType.Label, Sw.InkMuted)
                        if (n > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwButton("قبلی", { previewIdx = (idx - 1).coerceAtLeast(0) }, Modifier.weight(1f), BtnKind.Secondary, enabled = idx > 0)
                            SwButton("بعدی", { previewIdx = (idx + 1).coerceAtMost(n - 1) }, Modifier.weight(1f), BtnKind.Secondary, enabled = idx < n - 1)
                        }
                    }
                }
            } else {
                if (n == 0) SwEmpty("گیرنده‌ای نیست", "مخاطبان را در مرحله‌ی ۱ انتخاب کنید.")
                else SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        res.sendable.take(25).forEachIndexed { i, r ->
                            if (i > 0) SwDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    SwText(r.name, SwType.Small, maxLines = 1)
                                    if (r.via != null) SwText("از طریق ${r.via}", SwType.Label, Sw.InkMuted, maxLines = 1)
                                }
                                SwText(r.phone.toFa(), SwType.Mono, Sw.InkMuted)
                            }
                        }
                        if (n > 25) SwText("و ${(n - 25).fa()} گیرنده‌ی دیگر", SwType.Label, Sw.InkMuted)
                    }
                }
            }
        }

        /* ── ارسال ── */
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sender.isBlank()) SwStatus("سرشماره‌ی ارسال در تنظیمات › عمومی تعریف نشده است", Tone.Caution)
                SwButton(
                    if (cat?.needsApproval == true) "بررسی و ثبت برای تأیید" else "بررسی و ارسال",
                    { confirming = true }, Modifier.fillMaxWidth(), enabled = canSend,
                )
                SwButton("گزارش ارسال‌ها", gotoReport, Modifier.fillMaxWidth(), BtnKind.Secondary)
            }
        }
    }

    if (confirming && cat != null) {
        SendConfirmDialog(comms, cat, n, totalParts, cost, sample, { confirming = false }, gotoReport)
    }
}

@Composable
private fun SendConfirmDialog(
    comms: CommsStore,
    cat: SmsCategory,
    n: Int,
    parts: Int,
    cost: Int,
    sample: String,
    onDismiss: () -> Unit,
    gotoReport: () -> Unit,
) {
    val toast = LocalToast.current
    val d = comms.draft
    var ok by remember { mutableStateOf(n < SMS_CONFIRM_THRESHOLD) }
    var error by remember { mutableStateOf<String?>(null) }
    val title = if (cat.needsApproval) "ثبت برای تأیید" else "تأیید ارسال"

    SwDialog(title, onDismiss, subtitle = cat.title) {
        InfoRow("مخاطبان", comms.audienceLabel(d.audience))
        InfoRow("گیرندگان", "${n.fa()} نفر")
        InfoRow("بخش‌ها", "${parts.fa()} بخش")
        InfoRow("هزینه‌ی تقریبی", cmMoney(cost))
        InfoRow("روش", if (cat.needsApproval) "ابتدا در صف تأیید رییس قرار می‌گیرد" else "ارسال فوری")
        SwText("نمونه‌ی پیام", SwType.Label, Sw.InkMuted)
        Bubble(sample)
        if (n >= SMS_CONFIRM_THRESHOLD) SwCheckRow("ارسال به ${n.fa()} نفر را تأیید می‌کنم", ok) { ok = it }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                if (cat.needsApproval) "ثبت" else "ارسال",
                {
                    val r = comms.submit(d.title, d.categoryId, d.body, d.audience)
                    if (r.error != null) error = r.error
                    else {
                        val b = r.batch
                        toast(
                            if (b == null || b.status == BatchStatus.PENDING) "پیامک برای تأیید رییس ثبت شد"
                            else "ارسال شد: ${b.delivered.fa()} تحویل · ${b.failed.fa()} ناموفق",
                        )
                        d.body = ""
                        d.title = ""
                        onDismiss()
                        if (b != null && b.status == BatchStatus.SENT && b.failed > 0) gotoReport()
                    }
                },
                Modifier.weight(1f), enabled = ok,
            )
        }
    }
}

/* ═════════════════════════ ۲. دسته‌ها و تأیید ═════════════════════════ */

@Composable
private fun CategoriesTab(comms: CommsStore) {
    val toast = LocalToast.current
    var approving by remember { mutableStateOf<SmsBatch?>(null) }
    var rejecting by remember { mutableStateOf<SmsBatch?>(null) }
    var editing by remember { mutableStateOf<SmsCategory?>(null) }
    var creating by remember { mutableStateOf(false) }
    val pending = comms.batches.filter { it.status == BatchStatus.PENDING }

    CmList {
        item {
            SwStatRow(
                listOf(
                    pending.size.fa() to "در انتظار تأیید",
                    comms.categories.count { it.needsApproval }.fa() to "دسته‌ی نیازمند تأیید",
                    comms.categories.size.fa() to "کل دسته‌ها",
                )
            )
        }

        cmBlock("صف تأیید ارسال", "${pending.size.fa()} مورد") {
            if (pending.isEmpty()) SwEmpty("صف خالی است", "پیامک‌های دسته‌های نیازمند تأیید پس از ثبت اینجا می‌آیند.")
            pending.forEach { b ->
                val c = comms.category(b.categoryId)
                SwCard(selected = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(b.title, SwType.Title)
                                SwText("${c?.title ?: "—"} · ${b.count.fa()} گیرنده", SwType.Small, Sw.InkMuted)
                            }
                            SwStatus(b.status.label, b.status.tone)
                        }
                        SwText("مخاطبان: ${b.audienceLabel} · ${agoLabel(b.createdAt)}", SwType.Label, Sw.InkMuted)
                        Box(Modifier.fillMaxWidth().swGlass(SwShape).padding(SwSpace.Gap)) {
                            SwText(b.body, SwType.Small, maxLines = 4)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwButton("تأیید و ارسال", { approving = b }, Modifier.weight(1f))
                            SwButton("رد", { rejecting = b }, Modifier.weight(1f), BtnKind.Danger)
                        }
                    }
                }
            }
        }

        cmBlock("دسته‌های پیام", "تعیین قانون تأیید و سقف روزانه") {
            SwButton("افزودن دسته", { creating = true }, Modifier.fillMaxWidth())
            comms.categories.forEach { c ->
                val used = comms.committedToday(c.id)
                SwCard(onClick = { editing = c }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(c.title, SwType.Title)
                                if (c.hint.isNotBlank()) SwText(c.hint, SwType.Small, Sw.InkMuted)
                            }
                            SwStatus(if (c.needsApproval) "نیازمند تأیید" else "ارسال مستقیم", if (c.needsApproval) Tone.Caution else Tone.Positive)
                        }
                        SwProgressRow(
                            "مصرف امروز", "${used.fa()} از ${c.dailyCap.fa()}",
                            used.toFloat() / c.dailyCap, if (used > c.dailyCap * 0.8f) Sw.Caution else Sw.Accent,
                        )
                        if (c.optOutFooter) SwText("«لغو ۱۱» به پایان پیام‌ها اضافه می‌شود", SwType.Label, Sw.InkMuted)
                    }
                }
            }
        }
    }

    approving?.let { b ->
        CmConfirm(
            "تأیید و ارسال", "«${b.title}» برای ${b.count.fa()} گیرنده ارسال می‌شود. این کار قابل بازگشت نیست.",
            "تأیید و ارسال", { approving = null }, danger = false,
        ) {
            val err = comms.approve(b.id)
            toast(err ?: "پیامک تأیید و ارسال شد")
        }
    }
    rejecting?.let { b -> RejectDialog(comms, b) { rejecting = null } }
    if (creating) CategoryDialog(comms, null) { creating = false }
    editing?.let { c -> CategoryDialog(comms, c) { editing = null } }
}

@Composable
private fun RejectDialog(comms: CommsStore, b: SmsBatch, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var reason by remember { mutableStateOf("") }
    SwDialog("رد پیامک", onDismiss, subtitle = b.title) {
        SwField("دلیل رد (اختیاری)", reason, { reason = it }, placeholder = "مثلاً متن نیاز به اصلاح دارد", singleLine = false)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "رد پیامک",
                { toast(comms.reject(b.id, reason) ?: "پیامک رد شد"); onDismiss() },
                Modifier.weight(1f), BtnKind.Danger,
            )
        }
    }
}

@Composable
private fun CategoryDialog(comms: CommsStore, existing: SmsCategory?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var hint by remember { mutableStateOf(existing?.hint ?: "") }
    var approval by remember { mutableStateOf(existing?.needsApproval ?: false) }
    var optOut by remember { mutableStateOf(existing?.optOutFooter ?: false) }
    var cap by remember { mutableStateOf(existing?.dailyCap?.toString() ?: "100") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    SwDialog(if (existing == null) "افزودن دسته" else "ویرایش دسته", onDismiss, subtitle = existing?.title) {
        SwField("نام دسته", title, { title = it; error = null }, placeholder = "مثلاً رویدادها")
        SwField("توضیح", hint, { hint = it }, placeholder = "کاربرد این دسته")
        SwCheckRow("پیش از ارسال، تأیید رییس لازم است", approval) { approval = it }
        SwCheckRow("افزودن «لغو ۱۱» به پایان پیام (مناسب پیامک تبلیغاتی)", optOut) { optOut = it }
        SwField(
            "سقف ارسال روزانه (پیام)", cap, { cap = normalizeFa(it).filter(Char::isDigit).take(5); error = null },
            keyboard = KeyboardType.Number, mono = true,
        )
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "ذخیره",
                {
                    val c = cap.toIntOrNull() ?: 0
                    val err = if (existing == null) comms.addCategory(title, hint, approval, optOut, c)
                    else comms.updateCategory(existing.id, title, hint, approval, optOut, c)
                    if (err != null) error = err else { toast(if (existing == null) "دسته اضافه شد" else "دسته ذخیره شد"); onDismiss() }
                },
                Modifier.weight(1f),
            )
        }
        if (existing != null && !existing.builtin) SwButton("حذف دسته", { confirmDelete = true }, Modifier.fillMaxWidth(), BtnKind.Danger)
    }

    if (confirmDelete && existing != null) {
        CmConfirm("حذف دسته", "دسته‌ی «${existing.title}» حذف شود؟", "حذف", { confirmDelete = false }) {
            val err = comms.deleteCategory(existing.id)
            if (err != null) toast(err) else { toast("دسته حذف شد"); onDismiss() }
        }
    }
}

/* ═════════════════════════ ۳. گزارش ═════════════════════════ */

@Composable
private fun ReportTab(comms: CommsStore) {
    var filter by remember { mutableStateOf(0) }
    var cat by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }

    val sent = comms.batches.filter { it.status == BatchStatus.SENT }
    val total = sent.sumOf { it.deliveries.size }
    val delivered = sent.sumOf { it.delivered }
    val failed = sent.sumOf { it.failed }
    val cost = sent.sumOf { it.parts } * SMS_PART_PRICE
    val counts = comms.dailyCounts()
    val list = comms.batches.filter { b ->
        (cat == null || b.categoryId == cat) && when (filter) {
            1 -> b.status == BatchStatus.SENT
            2 -> b.status == BatchStatus.PENDING
            3 -> b.status == BatchStatus.REJECTED
            else -> true
        }
    }

    CmList {
        item {
            SwStatRow(
                listOf(
                    total.fa() to "پیامک ارسالی",
                    (if (total == 0) "—" else cmPct(delivered.toFloat() / total)) to "نرخ تحویل",
                    failed.fa() to "ناموفق",
                )
            )
        }
        cmBlock("۷ روز اخیر", "هزینه‌ی کل: ${cmMoney(cost)}") {
            CmBars(counts.map { it.second }, counts.map { CM_DAY_SHORT[Jalali.weekdayIndex(it.first)] })
        }
        item { SwSegmented(listOf("همه", "ارسال‌شده", "در انتظار", "ردشده"), filter) { filter = it } }
        item {
            SwTagRow {
                SwTag("همه‌ی دسته‌ها", selected = cat == null) { cat = null }
                comms.categories.forEach { c -> SwTag(c.title, selected = cat == c.id) { cat = c.id } }
            }
        }
        if (list.isEmpty()) item { SwEmpty("موردی نیست", "برای این فیلتر پیامکی ثبت نشده است.") }
        items(list, key = { it.id }) { b ->
            SwCard(onClick = { openId = b.id }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(b.title, SwType.Title, maxLines = 2)
                            SwText("${comms.category(b.categoryId)?.title ?: "—"} · ${fmtWhen(b.createdAt)}", SwType.Small, Sw.InkMuted)
                        }
                        SwStatus(b.status.label, b.status.tone)
                    }
                    if (b.status == BatchStatus.SENT) SwProgressRow(
                        "تحویل", "${b.delivered.fa()} از ${b.deliveries.size.fa()}", b.rate,
                        if (b.failed > 0) Sw.Caution else Sw.Positive,
                    ) else SwText("${b.count.fa()} گیرنده · ${b.audienceLabel}", SwType.Label, Sw.InkMuted)
                }
            }
        }
    }

    openId?.let { id -> comms.batches.firstOrNull { it.id == id }?.let { BatchDialog(comms, it) { openId = null } } }
}

@Composable
private fun BatchDialog(comms: CommsStore, b: SmsBatch, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val ctx = LocalContext.current
    var seg by remember { mutableStateOf(0) }
    val rows = b.deliveries.filter {
        when (seg) {
            1 -> it.status == DeliveryStatus.DELIVERED
            2 -> it.status == DeliveryStatus.FAILED
            else -> true
        }
    }

    SwDialog(b.title, onDismiss, subtitle = b.status.label) {
        InfoRow("دسته", comms.category(b.categoryId)?.title ?: "—")
        InfoRow("مخاطبان", b.audienceLabel)
        InfoRow("زمان", fmtWhen(b.createdAt))
        if (b.status == BatchStatus.SENT) {
            InfoRow("بخش‌ها", "${b.parts.fa()} بخش · ${cmMoney(b.parts * SMS_PART_PRICE)}")
            InfoRow("نتیجه", "${b.delivered.fa()} تحویل · ${b.failed.fa()} ناموفق")
        } else InfoRow("گیرندگان", "${b.count.fa()} نفر")
        if (b.note.isNotBlank()) InfoRow("توضیح", b.note)
        SwText("متن پیام", SwType.Label, Sw.InkMuted)
        Bubble(b.body)

        if (b.status == BatchStatus.SENT) {
            SwSegmented(listOf("همه", "تحویل‌شده", "ناموفق"), seg) { seg = it }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.take(40).forEachIndexed { i, dl ->
                    if (i > 0) SwDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SwText(dl.name, SwType.Small, maxLines = 1)
                            SwText(dl.phone.toFa(), SwType.Mono, Sw.InkMuted)
                            if (dl.error != null) SwText(dl.error, SwType.Label, Sw.Negative)
                        }
                        SwStatus(dl.status.label, dl.status.tone)
                    }
                }
                if (rows.size > 40) SwText("و ${(rows.size - 40).fa()} مورد دیگر", SwType.Label, Sw.InkMuted)
                if (rows.isEmpty()) SwText("موردی نیست", SwType.Label, Sw.InkMuted)
            }
            if (b.failed > 0) SwButton(
                "ارسال مجدد ${b.failed.fa()} پیامک ناموفق",
                {
                    val ok = comms.retryFailed(b.id)
                    toast(if (ok > 0) "${ok.fa()} پیامک این‌بار تحویل شد" else "هنوز ارسال نشد؛ بعداً دوباره تلاش کنید")
                },
                Modifier.fillMaxWidth(),
            )
            SwButton(
                "اشتراک‌گذاری گزارش",
                {
                    cmShare(
                        ctx, b.title,
                        "گزارش پیامک «${b.title}»\n${fmtWhen(b.createdAt)}\nگیرندگان: ${b.deliveries.size.fa()}\n" +
                            "تحویل‌شده: ${b.delivered.fa()} · ناموفق: ${b.failed.fa()}\nهزینه: ${cmMoney(b.parts * SMS_PART_PRICE)}",
                    )
                },
                Modifier.fillMaxWidth(), BtnKind.Secondary,
            )
        }
    }
}

/* ═════════════════════════ ۴. قالب‌ها ═════════════════════════ */

@Composable
private fun TemplatesTab(comms: CommsStore, onUsed: () -> Unit) {
    val toast = LocalToast.current
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SmsTemplate?>(null) }

    CmList {
        item {
            SwStatRow(
                listOf(
                    comms.templates.size.fa() to "قالب",
                    comms.templates.count { !it.builtin }.fa() to "قالب سفارشی",
                    SMS_TOKENS.size.fa() to "متغیر مجاز",
                )
            )
        }
        item { SwButton("افزودن قالب", { creating = true }, Modifier.fillMaxWidth()) }
        item {
            SwText("متغیرهای مجاز: ${SMS_TOKENS.joinToString("  ")}", SwType.Label, Sw.InkMuted)
        }
        if (comms.templates.isEmpty()) item { SwEmpty("قالبی نیست", "برای ارسال سریع‌تر، قالب بسازید.") }
        items(comms.templates, key = { it.id }) { t ->
            val len = smsLength(t.body)
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(t.title, SwType.Title)
                            SwText(comms.category(t.categoryId)?.title ?: "—", SwType.Small, Sw.InkMuted)
                        }
                        SwText("${len.parts.fa()} بخش", SwType.Label, Sw.Accent)
                    }
                    SwText(t.body, SwType.Small, Sw.InkMuted, maxLines = 4)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwButton(
                            "استفاده",
                            {
                                comms.draft.body = t.body
                                comms.draft.categoryId = t.categoryId
                                toast("قالب در صفحه‌ی ارسال قرار گرفت")
                                onUsed()
                            },
                            kind = BtnKind.Primary,
                        )
                        SwButton("ویرایش", { editing = t }, kind = BtnKind.Secondary)
                    }
                }
            }
        }
    }

    if (creating) TemplateDialog(comms, null) { creating = false }
    editing?.let { t -> TemplateDialog(comms, t) { editing = null } }
}

@Composable
private fun TemplateDialog(comms: CommsStore, existing: SmsTemplate?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var body by remember { mutableStateOf(existing?.body ?: "") }
    var cat by remember { mutableStateOf(existing?.categoryId ?: comms.categories.firstOrNull()?.id ?: "info") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val len = smsLength(body)
    val unknown = unknownTokens(body)

    SwDialog(if (existing == null) "افزودن قالب" else "ویرایش قالب", onDismiss, subtitle = existing?.title) {
        SwField("عنوان قالب", title, { title = it; error = null }, placeholder = "مثلاً یادآوری آزمون")
        SwText("دسته", SwType.Label, Sw.InkMuted)
        SwTagRow { comms.categories.forEach { c -> SwTag(c.title, selected = cat == c.id) { cat = c.id } } }
        SwField("متن قالب", body, { body = it; error = null }, singleLine = false, placeholder = "سلام {نام}، ...")
        SwTagRow { SMS_TOKENS.forEach { tk -> SwTag(tk) { body += tk } } }
        SwText("${len.chars.fa()} نویسه · ${len.parts.fa()} بخش", SwType.Label, if (len.parts > SMS_MAX_PARTS) Sw.Negative else Sw.InkMuted)
        if (unknown.isNotEmpty()) SwText("متغیر ناشناخته: ${unknown.joinToString("، ")}", SwType.Label, Sw.Negative)
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton(
                "ذخیره",
                {
                    val err = if (existing == null) comms.addTemplate(title, body, cat) else comms.updateTemplate(existing.id, title, body, cat)
                    if (err != null) error = err else { toast(if (existing == null) "قالب اضافه شد" else "قالب ذخیره شد"); onDismiss() }
                },
                Modifier.weight(1f),
            )
        }
        if (existing != null && !existing.builtin) SwButton("حذف قالب", { confirmDelete = true }, Modifier.fillMaxWidth(), BtnKind.Danger)
    }

    if (confirmDelete && existing != null) {
        CmConfirm("حذف قالب", "قالب «${existing.title}» حذف شود؟", "حذف", { confirmDelete = false }) {
            val err = comms.deleteTemplate(existing.id)
            if (err != null) toast(err) else { toast("قالب حذف شد"); onDismiss() }
        }
    }
}

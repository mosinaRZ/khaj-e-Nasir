package com.example.andisheh.feature.finance.ui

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
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.feature.finance.model.*
import com.example.andisheh.feature.security.model.fmtWhen
import java.time.LocalDate

/* ═════════════════════════ مالی ═════════════════════════
 * داشبورد (دریافتی ۶ ماه، معوق، هزینه)، اقساط و پرداخت (ثبت با finance.payments.record، «معکوس» با دلیل برای اصلاح)،
 * هزینه‌ها (ثبت و ابطال با دلیل؛ حذف ندارد) و شهریه‌ی دوره‌ها. پرداخت ثبت‌شده هرگز ویرایش یا حذف نمی‌شود.
 */

@Composable
internal fun StaffFinanceScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    val tabs = buildList {
        if (p.hasWide(Perm.FINANCE_DASHBOARD)) add("dash" to "داشبورد")
        if (p.hasWide(Perm.FINANCE_PAYMENTS_VIEW)) add("inst" to "اقساط")
        if (p.hasWide(Perm.FINANCE_EXPENSES)) add("exp" to "هزینه‌ها")
        if (p.hasWide(Perm.FINANCE_FEES)) add("fees" to "شهریه")
    }
    if (tabs.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.FINANCE_DASHBOARD)) }; return }
    var tab by remember {
        mutableStateOf(
            when {
                route.tab == "overdue" && tabs.any { it.first == "inst" } -> "inst"
                route.tab != null && tabs.any { it.first == route.tab } -> route.tab
                else -> tabs.first().first
            },
        )
    }
    var onlyOverdue by remember { mutableStateOf(route.tab == "overdue") }
    Column(Modifier.fillMaxSize()) {
        SwHeader("مالی", "مالی")
        SwTabs(tabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                when (tab) {
                    "inst" -> installments(env, onlyOverdue) { onlyOverdue = it }
                    "exp" -> expenses(env)
                    "fees" -> fees(env)
                    else -> dashboard(env)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.dashboard(env: StaffEnv) {
    val f = env.finance
    val months = f.collectedByMonth()
    val now = LocalDate.now()
    val labels = (5 downTo 0).map { jalaliMonthName(Jalali.fromDate(now.minusMonths(it.toLong())).second) }
    item(key = "kpi") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwStatRow(listOf(f.totalCollected.rialShort() to "دریافتی", f.totalOverdue.rialShort() to "معوق", f.totalExpenses.rialShort() to "هزینه‌ها"))
            SwProgressRow("وصول از کل صورت‌حساب‌ها", "${f.totalCollected.rialShort()} از ${f.totalBilled.rialShort()}", f.totalCollected.toFloat() / f.totalBilled.coerceAtLeast(1))
        }
    }
    swBlock("دریافتی ۶ ماه اخیر (میلیون ریال)") { SwBars(months.map { (it / 1_000_000L).toInt() }, labels) }
    swBlock("خالص (دریافتی − هزینه)") {
        val net = f.totalCollected - f.totalExpenses
        SwText(net.rial(), SwType.Heading, if (net >= 0) Sw.Positive else Sw.Negative)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.installments(env: StaffEnv, onlyOverdue: Boolean, setOverdue: (Boolean) -> Unit) {
    val f = env.finance
    val p = env.policy
    val list = f.invoicesOf().filter { p.can(Perm.FINANCE_PAYMENTS_VIEW, it.courseId) && (!onlyOverdue || f.isOverdue(it)) }
    item(key = "flt") { SwTagRow { SwTag("همه", selected = !onlyOverdue, onClick = { setOverdue(false) }); SwTag("معوق ${f.invoices.count { f.isOverdue(it) }.fa()}", selected = onlyOverdue, onClick = { setOverdue(true) }) } }
    if (list.isEmpty()) item(key = "empty") { SwEmpty("صورت‌حسابی نیست", "برای این فیلتر موردی پیدا نشد.") }
    list.forEach { inv ->
        item(key = inv.id) {
            var open by remember { mutableStateOf(false) }
            val due = f.dueOf(inv)
            SwCard(onClick = { open = true }) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SwText(env.school.user(inv.studentId)?.name ?: inv.studentId, SwType.Title, maxLines = 1)
                        SwText("${env.school.course(inv.courseId)?.title ?: ""} · ${inv.note} · سررسید ${fmtJalaliShort(inv.due)}", SwType.Label, Sw.InkMuted, maxLines = 2)
                    }
                    when {
                        due == 0L -> SwStatus("تسویه", Tone.Positive)
                        f.isOverdue(inv) -> SwStatus("معوق ${due.rialShort()}", Tone.Negative)
                        else -> SwStatus("مانده ${due.rialShort()}", Tone.Caution)
                    }
                }
            }
            if (open) InvoiceSheet(env, inv) { open = false }
        }
    }
}

@Composable
private fun InvoiceSheet(env: StaffEnv, inv: Invoice, onClose: () -> Unit) {
    val toast = LocalToast.current
    val f = env.finance
    val canPay = env.policy.can(Perm.FINANCE_PAYMENTS_RECORD, inv.courseId)
    val canReverse = env.policy.can(Perm.FINANCE_REVERSAL, inv.courseId)
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PayMethod.CARD) }
    var reversing by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(env.school.user(inv.studentId)?.name ?: "", SwType.Heading)
            SwKv("مبلغ", inv.amount.rial()); SwKv("پرداخت‌شده", f.paidOf(inv).rial()); SwKv("مانده", f.dueOf(inv).rial())
            f.paymentsOf(inv.id).forEach { pay ->
                val rev = pay.reversalOf != null
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SwText((if (rev) "− " else "") + pay.amount.rial(), SwType.Small, if (rev) Sw.Negative else Sw.Ink)
                        SwText("${pay.method.label} · ${fmtWhen(pay.at)} · ${pay.by}" + if (rev) " · ${pay.reason}" else if (f.isReversed(pay)) " · معکوس‌شده" else "", SwType.Label, Sw.InkMuted)
                    }
                    if (!rev && !f.isReversed(pay) && canReverse) SwButton("معکوس", { reversing = pay.id }, kind = BtnKind.Text)
                }
            }
            reversing?.let { id ->
                SwField("دلیل معکوس (الزامی)", reason, { reason = it })
                SwButton("ثبت پرداخت معکوس", { f.reverse(id, reason, env.me.name)?.let(toast) ?: run { toast("معکوس شد"); reversing = null; reason = "" } }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
            }
            if (canPay && f.dueOf(inv) > 0) {
                SwField("مبلغ پرداخت (ریال)", amount, { amount = normalizeFa(it).filter { c -> c.isDigit() } }, mono = true, helper = "حداکثر ${f.dueOf(inv).rial()}")
                SwTagRow { PayMethod.values().forEach { m -> SwTag(m.label, selected = method == m, onClick = { method = m }) } }
                SwButton("ثبت پرداخت", {
                    val a = amount.toLongOrNull()
                    if (a == null) toast("مبلغ نامعتبر است")
                    else f.recordPayment(inv.id, a, method, env.me.name)?.let(toast) ?: run { toast("پرداخت ثبت شد"); amount = "" }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.expenses(env: StaffEnv) {
    val f = env.finance
    item(key = "add-exp") {
        val toast = LocalToast.current
        var title by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(Jalali.format(LocalDate.now())) }
        SwCard(tint = true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwText("ثبت هزینه", SwType.Title)
                SwField("عنوان", title, { title = it })
                SwField("دسته", cat, { cat = it }, placeholder = "ثابت، تجهیزات، …")
                SwField("مبلغ (ریال)", amount, { amount = normalizeFa(it).filter { c -> c.isDigit() } }, mono = true)
                SwJalaliField("تاریخ", date, { date = it })
                SwButton("ثبت", {
                    f.addExpense(title, cat, amount.toLongOrNull() ?: 0L, Jalali.parse(date), env.me.name)?.let(toast)
                        ?: run { toast("هزینه ثبت شد"); title = ""; amount = "" }
                }, Modifier.fillMaxWidth())
            }
        }
    }
    f.expenses.sortedByDescending { it.date }.forEach { e ->
        item(key = e.id) {
            val toast = LocalToast.current
            var voiding by remember { mutableStateOf(false) }
            var reason by remember { mutableStateOf("") }
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SwText(e.title, SwType.Title, if (e.voided) Sw.InkMuted else Sw.Ink, Modifier.weight(1f))
                        SwText(e.amount.rialShort(), SwType.Mono, if (e.voided) Sw.InkMuted else Sw.Ink)
                    }
                    SwText("${e.category} · ${fmtJalaliShort(e.date)} · ${e.by}" + if (e.voided) " · باطل: ${e.voidReason}" else "", SwType.Label, Sw.InkMuted)
                    if (!e.voided) {
                        if (!voiding) SwButton("ابطال", { voiding = true }, kind = BtnKind.Text)
                        else {
                            SwField("دلیل ابطال", reason, { reason = it })
                            SwButton("تأیید ابطال", { f.voidExpense(e.id, reason)?.let(toast) }, kind = BtnKind.Danger)
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.fees(env: StaffEnv) {
    env.courses(Perm.FINANCE_FEES).forEach { c ->
        item(key = c.id) {
            val toast = LocalToast.current
            var v by remember { mutableStateOf(((env.finance.fees[c.id] ?: 0L) / 1_000_000L).toInt()) }
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwText(c.title, SwType.Title)
                    SwStepperNumber("شهریه (میلیون ریال)", v, { v = it }, min = 0, max = 500, step = 1)
                    SwText("فعلی: ${(env.finance.fees[c.id] ?: 0L).rial()} — تغییر فقط روی صورت‌حساب‌های بعدی اثر دارد.", SwType.Label, Sw.InkMuted)
                    SwButton("ذخیره", { env.finance.setFee(c.id, v * 1_000_000L, env.me.name)?.let(toast) ?: toast("شهریه ذخیره شد") }, kind = BtnKind.Secondary)
                }
            }
        }
    }
}

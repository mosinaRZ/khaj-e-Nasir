package com.example.andisheh.feature.payroll.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.feature.finance.model.*

/* ═════════════════════════ حقوق و دستمزد ═════════════════════════
 * گردش‌کار: قرارداد (نرخ ساعتی) ← محاسبه (از ساعت جلسه‌های برگزارشده) ← تعدیل با دلیل ← ارسال برای بررسی ←
 * تأیید/رد ← پرداخت. «محاسبه‌کننده» و «تصمیم‌گیرنده» باید دو نفر متفاوت باشند (تفکیک وظایف).
 */

@Composable
internal fun PayrollScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    val tabs = buildList {
        add("runs" to "دوره‌های حقوق")
        if (p.hasWide(Perm.PAYROLL_CONTRACTS)) add("contracts" to "قراردادها")
    }
    var tab by remember { mutableStateOf(if (route.tab == "contracts" && tabs.any { it.first == "contracts" }) "contracts" else "runs") }
    Column(Modifier.fillMaxSize()) {
        SwHeader("مالی", "حقوق و دستمزد")
        SwTabs(tabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            SwList {
                if (tab == "contracts") contracts(env) else runs(env)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.contracts(env: StaffEnv) {
    val teachers = env.school.courses.map { it.teacherId }.distinct()
    teachers.forEach { t ->
        item(key = t) {
            val toast = LocalToast.current
            var v by remember { mutableStateOf(((env.finance.rateOf(t)) / 100_000L).toInt()) }
            SwCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwText(env.school.user(t)?.name ?: t, SwType.Title)
                    SwText("ساعت برگزارشده: ${String.format(java.util.Locale.US, "%.1f", env.finance.hoursOf(t)).toFa()}", SwType.Label, Sw.InkMuted)
                    SwStepperNumber("نرخ هر ساعت (صد هزار ریال)", v, { v = it }, min = 0, max = 100, step = 1)
                    SwButton("ذخیره‌ی قرارداد", { env.finance.setRate(t, v * 100_000L)?.let(toast) ?: toast("ذخیره شد") }, kind = BtnKind.Secondary)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.runs(env: StaffEnv) {
    val f = env.finance
    val p = env.policy
    if (p.hasOrg(Perm.PAYROLL_COMPUTE)) item(key = "new-run") {
        val toast = LocalToast.current
        var title by remember { mutableStateOf("") }
        SwCard(tint = true) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText("محاسبه‌ی دوره‌ی جدید", SwType.Title)
                SwField("عنوان دوره", title, { title = it }, placeholder = "مثلاً: آذر ۱۴۰۵")
                SwButton("محاسبه", { f.compute(title, env.me.name)?.let(toast) ?: run { toast("محاسبه شد"); title = "" } }, Modifier.fillMaxWidth())
            }
        }
    }
    if (f.runs.isEmpty()) item(key = "none") { SwEmpty("دوره‌ای نیست", "پس از محاسبه، دوره‌ها اینجا نمایش داده می‌شوند.") }
    f.runs.toList().asReversed().forEach { r ->
        item(key = r.id) {
            val toast = LocalToast.current
            var note by remember { mutableStateOf("") }
            var adjTarget by remember { mutableStateOf<String?>(null) }
            var adjV by remember { mutableStateOf("") }
            val sameUser = r.computedBy == env.me.name
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SwText(r.title, SwType.Heading, modifier = Modifier.weight(1f)); SwStatus(r.state.label, r.state.tone)
                    }
                    SwText("جمع: ${r.total.rial()} · محاسبه: ${r.computedBy}" + (r.decidedBy?.let { " · تصمیم: $it" } ?: ""), SwType.Small, Sw.InkMuted)
                    r.lines.forEach { l ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                SwText(env.school.user(l.teacherId)?.name ?: l.teacherId, SwType.Small)
                                SwText("${String.format(java.util.Locale.US, "%.1f", l.hours).toFa()} ساعت × ${l.rate.rialShort()}" + if (l.adjust != 0L) " · تعدیل ${l.adjust.rialShort()} (${l.adjustNote})" else "", SwType.Label, Sw.InkMuted)
                            }
                            SwText(l.net.rialShort(), SwType.Mono)
                            if ((r.state == RunState.COMPUTED || r.state == RunState.IN_REVIEW) && p.hasWide(Perm.PAYROLL_ADJUSTMENTS))
                                SwButton("تعدیل", { adjTarget = l.teacherId }, kind = BtnKind.Text)
                        }
                    }
                    adjTarget?.let { t ->
                        SwField("مبلغ تعدیل (ریال، منفی = کسر)", adjV, { adjV = normalizeFaSigned(it) }, mono = true)
                        SwField("دلیل (الزامی)", note, { note = it })
                        SwButton("ثبت تعدیل", { f.adjust(r.id, t, adjV.toLongOrNull() ?: 0L, note)?.let(toast) ?: run { adjTarget = null; adjV = ""; note = "" } }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    }
                    when (r.state) {
                        RunState.COMPUTED -> if (p.hasOrg(Perm.PAYROLL_COMPUTE)) SwButton("ارسال برای بررسی", { f.submit(r.id)?.let(toast) }, Modifier.fillMaxWidth())
                        RunState.IN_REVIEW -> if (p.hasOrg(Perm.PAYROLL_DECIDE)) {
                            if (sameUser) SwText("شما محاسبه‌کننده‌ی این دوره‌اید؛ تصمیم با نفر دیگر است (تفکیک وظایف).", SwType.Label, Sw.Caution)
                            else {
                                SwField("توضیح تصمیم (برای رد الزامی)", note, { note = it })
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SwButton("تأیید", { f.decide(r.id, true, note, env.me.name)?.let(toast) }, Modifier.weight(1f))
                                    SwButton("رد", { f.decide(r.id, false, note, env.me.name)?.let(toast) }, Modifier.weight(1f), kind = BtnKind.Danger)
                                }
                            }
                        } else SwText("در انتظار تصمیم دارنده‌ی مجوز تأیید.", SwType.Label, Sw.InkMuted)
                        RunState.APPROVED -> if (p.hasOrg(Perm.PAYROLL_DECIDE)) SwButton("ثبت پرداخت", { f.markPaid(r.id, env.me.name)?.let(toast) }, Modifier.fillMaxWidth())
                        else -> {}
                    }
                }
            }
        }
    }
}

private fun normalizeFaSigned(s: String): String {
    val n = normalizeFa(s)
    return (if (n.startsWith("-")) "-" else "") + n.filter { it.isDigit() }
}

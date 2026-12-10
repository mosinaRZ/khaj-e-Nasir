package com.example.andisheh.feature.finance.model

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import com.example.andisheh.core.access.AttentionItem
import com.example.andisheh.core.access.AttentionSource
import com.example.andisheh.core.access.CalEvent
import com.example.andisheh.core.access.CalKind
import com.example.andisheh.core.access.CalendarSource
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffAudit
import com.example.andisheh.core.access.StaffCtx
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.feature.security.model.AuditCategory
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/* ═════════════════════════ Finance + Payroll ═════════════════════════
 * spec: مالی. پول به ریال (Long)؛ پرداخت‌ها تغییرناپذیرند و اصلاح فقط با «پرداخت معکوس» (دلیل الزامی) انجام می‌شود؛
 * هزینه حذف نمی‌شود، «ابطال» می‌شود. حقوق: محاسبه (payroll.run.compute) و تصمیم (payroll.run.decide) باید دو نفر متفاوت باشند.
 */

internal fun Long.rial(): String = String.format(Locale.US, "%,d", this).replace(',', '٬').toFa() + " ریال"

internal fun Long.rialShort(): String = when {
    this >= 1_000_000_000L -> String.format(Locale.US, "%.1f", this / 1_000_000_000.0).toFa() + " میلیارد"
    this >= 1_000_000L -> String.format(Locale.US, "%.1f", this / 1_000_000.0).toFa() + " میلیون"
    else -> String.format(Locale.US, "%,d", this).replace(',', '٬').toFa()
}

internal enum class PayMethod(val label: String) { CASH("نقدی"), CARD("کارت‌خوان"), TRANSFER("انتقال بانکی"), ONLINE("درگاه آنلاین") }

internal data class Invoice(val id: String, val studentId: String, val courseId: String, val amount: Long, val due: LocalDate, val note: String = "")

internal data class Payment(
    val id: String,
    val invoiceId: String,
    val amount: Long,
    val method: PayMethod,
    val at: LocalDateTime,
    val by: String,
    val reversalOf: String? = null,
    val reason: String = "",
)

internal data class Expense(
    val id: String,
    val title: String,
    val category: String,
    val amount: Long,
    val date: LocalDate,
    val by: String,
    val voided: Boolean = false,
    val voidReason: String = "",
)

internal enum class RunState(val label: String, val tone: Tone) {
    COMPUTED("محاسبه‌شده", Tone.Neutral),
    IN_REVIEW("در بررسی", Tone.Caution),
    APPROVED("تأییدشده", Tone.Positive),
    REJECTED("ردشده", Tone.Negative),
    PAID("پرداخت‌شده", Tone.Positive),
}

internal data class PayLine(val teacherId: String, val hours: Float, val rate: Long, val adjust: Long = 0, val adjustNote: String = "") {
    val base: Long get() = (hours * rate).toLong()
    val net: Long get() = base + adjust
}

internal data class PayRun(
    val id: String,
    val title: String,
    val lines: List<PayLine>,
    val state: RunState,
    val computedBy: String,
    val decidedBy: String? = null,
    val decisionNote: String = "",
    val at: LocalDateTime = LocalDateTime.now(),
) {
    val total: Long get() = lines.sumOf { it.net }
}

internal class FinanceStore(private val school: SchoolStore, private val audit: StaffAudit) : CalendarSource, AttentionSource {
    val fees = mutableStateMapOf<String, Long>()
    val invoices = mutableStateListOf<Invoice>()
    val payments = mutableStateListOf<Payment>()
    val expenses = mutableStateListOf<Expense>()
    val rates = mutableStateMapOf<String, Long>()
    val runs = mutableStateListOf<PayRun>()
    private var seq = 1
    private fun nid(p: String) = "$p${seq++}"

    init { seed() }

    /* ── دانشجویان ── */
    fun paidOf(inv: Invoice): Long = payments.filter { it.invoiceId == inv.id }.sumOf { if (it.reversalOf != null) -it.amount else it.amount }
    fun dueOf(inv: Invoice): Long = (inv.amount - paidOf(inv)).coerceAtLeast(0)
    fun isOverdue(inv: Invoice): Boolean = dueOf(inv) > 0 && inv.due.isBefore(LocalDate.now())
    fun invoicesOf(courseId: String? = null): List<Invoice> = invoices.filter { courseId == null || it.courseId == courseId }.sortedBy { it.due }
    fun paymentsOf(invoiceId: String): List<Payment> = payments.filter { it.invoiceId == invoiceId }.sortedByDescending { it.at }
    fun isReversed(p: Payment): Boolean = p.reversalOf == null && payments.any { it.reversalOf == p.id }

    val totalBilled: Long get() = invoices.sumOf { it.amount }
    val totalCollected: Long get() = invoices.sumOf { paidOf(it) }
    val totalOverdue: Long get() = invoices.filter { isOverdue(it) }.sumOf { dueOf(it) }
    val totalExpenses: Long get() = expenses.filter { !it.voided }.sumOf { it.amount }

    fun setFee(courseId: String, amount: Long, by: String): String? {
        val c = school.course(courseId) ?: return "دوره پیدا نشد"
        if (amount < 0) return "مبلغ نامعتبر است"
        fees[courseId] = amount
        audit.log(AuditCategory.FINANCE, "تعیین شهریه", "${c.title}: ${amount.rial()}")
        return null
    }

    fun recordPayment(invoiceId: String, amount: Long, method: PayMethod, by: String): String? {
        val inv = invoices.firstOrNull { it.id == invoiceId } ?: return "صورت‌حساب پیدا نشد"
        if (amount <= 0) return "مبلغ باید مثبت باشد"
        if (amount > dueOf(inv)) return "مبلغ از مانده‌ی بدهی (${dueOf(inv).rial()}) بیشتر است"
        payments.add(Payment(nid("pay"), invoiceId, amount, method, LocalDateTime.now(), by))
        audit.log(AuditCategory.FINANCE, "ثبت پرداخت", "${school.user(inv.studentId)?.name ?: ""}: ${amount.rial()}", Tone.Positive)
        return null
    }

    fun reverse(paymentId: String, reason: String, by: String): String? {
        val p = payments.firstOrNull { it.id == paymentId } ?: return "پرداخت پیدا نشد"
        if (p.reversalOf != null) return "این ردیف خودش معکوس است"
        if (isReversed(p)) return "این پرداخت قبلاً معکوس شده"
        if (reason.trim().length < 4) return "دلیل معکوس‌کردن را بنویسید"
        payments.add(Payment(nid("pay"), p.invoiceId, p.amount, p.method, LocalDateTime.now(), by, reversalOf = p.id, reason = reason.trim()))
        audit.log(AuditCategory.FINANCE, "پرداخت معکوس", "${p.amount.rial()} — ${reason.trim()}", Tone.Negative)
        return null
    }

    fun addExpense(title: String, category: String, amount: Long, date: LocalDate?, by: String): String? {
        if (title.trim().length < 2) return "عنوان هزینه را بنویسید"
        if (amount <= 0) return "مبلغ باید مثبت باشد"
        if (date == null) return "تاریخ معتبر نیست"
        expenses.add(Expense(nid("exp"), title.trim(), category.ifBlank { "عمومی" }, amount, date, by))
        audit.log(AuditCategory.FINANCE, "ثبت هزینه", "${title.trim()}: ${amount.rial()}")
        return null
    }

    fun voidExpense(id: String, reason: String): String? {
        val i = expenses.indexOfFirst { it.id == id }
        if (i < 0) return "هزینه پیدا نشد"
        if (reason.trim().length < 4) return "دلیل ابطال را بنویسید"
        expenses[i] = expenses[i].copy(voided = true, voidReason = reason.trim())
        audit.log(AuditCategory.FINANCE, "ابطال هزینه", expenses[i].title, Tone.Caution)
        return null
    }

    /** درآمد دریافتی به تفکیک ۶ ماه اخیر (برای نمودار) */
    fun collectedByMonth(): List<Long> {
        val now = LocalDate.now()
        return (5 downTo 0).map { k ->
            val m = now.minusMonths(k.toLong())
            payments.filter { it.at.year == m.year && it.at.monthValue == m.monthValue }
                .sumOf { if (it.reversalOf != null) -it.amount else it.amount }
        }
    }

    /* ── حقوق ── */
    fun hoursOf(teacherId: String): Float {
        var min = 0
        school.courses.filter { it.teacherId == teacherId }.forEach { c -> min += c.sessions.count { it.status == SessionStatus.DONE } * (c.slot.endMin - c.slot.startMin) }
        return min / 60f
    }

    fun rateOf(teacherId: String): Long = rates[teacherId] ?: 0L

    fun setRate(teacherId: String, rate: Long): String? {
        if (school.user(teacherId) == null) return "کاربر پیدا نشد"
        if (rate < 0) return "نرخ نامعتبر است"
        rates[teacherId] = rate
        audit.log(AuditCategory.FINANCE, "قرارداد حقوق", "${school.user(teacherId)?.name}: ${rate.rial()} در ساعت")
        return null
    }

    fun compute(title: String, by: String): String? {
        if (title.trim().length < 2) return "عنوان دوره‌ی حقوق را بنویسید"
        if (runs.any { it.title == title.trim() && it.state != RunState.REJECTED }) return "برای این دوره قبلاً محاسبه انجام شده"
        val lines = rates.keys.sorted().mapNotNull { t -> hoursOf(t).takeIf { it > 0f }?.let { PayLine(t, it, rates[t] ?: 0L) } }
        if (lines.isEmpty()) return "هیچ استادی با قرارداد و ساعت برگزارشده وجود ندارد"
        runs.add(PayRun(nid("run"), title.trim(), lines, RunState.COMPUTED, by))
        audit.log(AuditCategory.FINANCE, "محاسبه‌ی حقوق", title.trim())
        return null
    }

    private fun updateRun(id: String, f: (PayRun) -> PayRun) { val i = runs.indexOfFirst { it.id == id }; if (i >= 0) runs[i] = f(runs[i]) }

    fun adjust(runId: String, teacherId: String, delta: Long, note: String): String? {
        val r = runs.firstOrNull { it.id == runId } ?: return "دوره پیدا نشد"
        if (r.state != RunState.COMPUTED && r.state != RunState.IN_REVIEW) return "این دوره دیگر قابل تعدیل نیست"
        if (note.trim().length < 4) return "دلیل تعدیل را بنویسید"
        updateRun(runId) { cur -> cur.copy(lines = cur.lines.map { if (it.teacherId == teacherId) it.copy(adjust = delta, adjustNote = note.trim()) else it }) }
        audit.log(AuditCategory.FINANCE, "تعدیل حقوق", "${school.user(teacherId)?.name}: ${delta.rial()} — ${note.trim()}", Tone.Caution)
        return null
    }

    fun submit(runId: String): String? {
        val r = runs.firstOrNull { it.id == runId } ?: return "دوره پیدا نشد"
        if (r.state != RunState.COMPUTED) return "فقط دوره‌ی محاسبه‌شده ارسال می‌شود"
        updateRun(runId) { it.copy(state = RunState.IN_REVIEW) }
        audit.log(AuditCategory.FINANCE, "ارسال حقوق برای بررسی", r.title)
        return null
    }

    fun decide(runId: String, approve: Boolean, note: String, by: String): String? {
        val r = runs.firstOrNull { it.id == runId } ?: return "دوره پیدا نشد"
        if (r.state != RunState.IN_REVIEW) return "این دوره در وضعیت بررسی نیست"
        if (r.computedBy == by) return "محاسبه‌کننده نمی‌تواند خودش تأیید یا رد کند (تفکیک وظایف)"
        if (!approve && note.trim().length < 4) return "برای رد، دلیل بنویسید"
        updateRun(runId) { it.copy(state = if (approve) RunState.APPROVED else RunState.REJECTED, decidedBy = by, decisionNote = note.trim()) }
        audit.log(AuditCategory.FINANCE, if (approve) "تأیید حقوق" else "رد حقوق", r.title, if (approve) Tone.Positive else Tone.Negative)
        return null
    }

    fun markPaid(runId: String, by: String): String? {
        val r = runs.firstOrNull { it.id == runId } ?: return "دوره پیدا نشد"
        if (r.state != RunState.APPROVED) return "فقط دوره‌ی تأییدشده پرداخت می‌شود"
        updateRun(runId) { it.copy(state = RunState.PAID) }
        audit.log(AuditCategory.FINANCE, "پرداخت حقوق", "${r.title}: ${r.total.rial()}", Tone.Positive)
        return null
    }

    /** فیش‌های یک استاد (فقط دوره‌های تأییدشده/پرداخت‌شده) */
    fun payslipsOf(teacherId: String): List<Pair<PayRun, PayLine>> =
        runs.filter { it.state == RunState.APPROVED || it.state == RunState.PAID }
            .mapNotNull { r -> r.lines.firstOrNull { it.teacherId == teacherId }?.let { r to it } }

    /* ── CalendarSource ── */
    override fun events(from: LocalDate, to: LocalDate, ctx: StaffCtx): List<CalEvent> {
        if (!ctx.policy.hasWide(Perm.FINANCE_PAYMENTS_VIEW)) return emptyList()
        return invoices.filter { dueOf(it) > 0 && !it.due.isBefore(from) && !it.due.isAfter(to) && ctx.policy.can(Perm.FINANCE_PAYMENTS_VIEW, it.courseId) }
            .groupBy { it.due }.map { (d, list) ->
                CalEvent("fin-$d", d, null, null, "سررسید ${list.size.fa()} قسط", "جمع مانده: ${list.sumOf { dueOf(it) }.rialShort()}", CalKind.FINANCE, Tone.Positive, StaffRoute(Routes.FINANCE))
            }
    }

    /* ── AttentionSource ── */
    override fun items(ctx: StaffCtx): List<AttentionItem> {
        val out = mutableListOf<AttentionItem>()
        if (ctx.policy.hasWide(Perm.FINANCE_PAYMENTS_VIEW)) {
            val od = invoices.filter { isOverdue(it) && ctx.policy.can(Perm.FINANCE_PAYMENTS_VIEW, it.courseId) }
            if (od.isNotEmpty()) out.add(AttentionItem("fin-overdue", "اقساط معوق", "${od.size.fa()} قسط · ${od.sumOf { dueOf(it) }.rialShort()} ریال", Tone.Negative, od.size, StaffRoute(Routes.FINANCE, tab = "overdue")))
        }
        if (ctx.policy.hasOrg(Perm.PAYROLL_DECIDE)) {
            val n = runs.count { it.state == RunState.IN_REVIEW && it.computedBy != ctx.me.name }
            if (n > 0) out.add(AttentionItem("pay-decide", "حقوق منتظر تصمیم", "${n.fa()} دوره‌ی حقوق در انتظار تأیید است", Tone.Caution, n, StaffRoute(Routes.PAYROLL)))
        }
        if (ctx.policy.hasOrg(Perm.PAYROLL_COMPUTE)) {
            val n = runs.count { it.state == RunState.COMPUTED }
            if (n > 0) out.add(AttentionItem("pay-submit", "حقوق ارسال‌نشده", "${n.fa()} دوره‌ی محاسبه‌شده هنوز برای بررسی ارسال نشده", Tone.Accent, n, StaffRoute(Routes.PAYROLL)))
        }
        return out
    }

    private fun seed() {
        val today = LocalDate.now()
        val fee = mapOf("c1" to 18_000_000L, "c2" to 14_500_000L, "c3" to 22_000_000L, "c4" to 12_000_000L, "c5" to 16_000_000L)
        school.courses.forEach { c ->
            val total = fee[c.id] ?: 15_000_000L
            fees[c.id] = total
            c.studentIds.forEachIndexed { i, sid ->
                val half = total / 2
                val a = Invoice(nid("inv"), sid, c.id, half, today.minusDays(40L + i), "قسط اول")
                val b = Invoice(nid("inv"), sid, c.id, total - half, today.plusDays(((i * 5) % 40 - 8).toLong()), "قسط دوم")
                invoices.add(a); invoices.add(b)
                if (i % 5 != 4) payments.add(Payment(nid("pay"), a.id, a.amount, PayMethod.values()[i % 4], today.minusDays(38L + i).atTime(11, 0), "زهرا سلطانی"))
                if (i % 3 == 0) payments.add(Payment(nid("pay"), b.id, b.amount, PayMethod.CARD, today.minusDays(3L + i).atTime(12, 30), "زهرا سلطانی"))
            }
        }
        expenses.add(Expense(nid("exp"), "اجاره‌ی ساختمان", "ثابت", 120_000_000L, today.minusDays(9), "زهرا سلطانی"))
        expenses.add(Expense(nid("exp"), "تجهیزات آزمایشگاه", "تجهیزات", 38_500_000L, today.minusDays(4), "زهرا سلطانی"))
        expenses.add(Expense(nid("exp"), "قبض برق و اینترنت", "ثابت", 9_200_000L, today.minusDays(2), "زهرا سلطانی"))
        school.courses.map { it.teacherId }.distinct().forEachIndexed { i, t -> rates[t] = 1_800_000L + i * 200_000L }
        val lines = rates.keys.sorted().mapNotNull { t -> hoursOf(t).takeIf { it > 0f }?.let { PayLine(t, it, rates[t] ?: 0L) } }
        if (lines.isNotEmpty()) {
            runs.add(PayRun(nid("run"), "ماه قبل", lines, RunState.PAID, "زهرا سلطانی", "علیرضا نوروزی", "تأیید شد", LocalDateTime.now().minusDays(20)))
            runs.add(PayRun(nid("run"), "این ماه (پیش‌نویس)", lines.map { it.copy(hours = it.hours * 0.6f) }, RunState.IN_REVIEW, "زهرا سلطانی", at = LocalDateTime.now().minusDays(1)))
        }
    }
}

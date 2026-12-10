package com.example.andisheh.feature.finance.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/* مالی دانشجو/والد (spec §۴.۴ و §۵.۱۰): فقط مشاهده؛ بدون درگاه پرداخت. مبالغ: ریال، Long. */

internal enum class InstallmentState(val label: String, val severity: Severity) {
    PAID("پرداخت‌شده", Severity.POSITIVE),
    PARTIAL("پرداخت ناقص", Severity.CAUTION),
    OVERDUE("سررسید گذشته", Severity.NEGATIVE),
    DUE_SOON("نزدیک سررسید", Severity.CAUTION),
    UPCOMING("در پیش‌رو", Severity.NEUTRAL),
}

internal data class Installment(
    val id: String,
    val number: Int,
    val dueDate: LocalDate,
    val amountRials: Long,
    val paidRials: Long,
) {
    val remainingRials: Long get() = (amountRials - paidRials).coerceAtLeast(0L)

    /** «نزدیک سررسید» = ۷ روز یا کمتر مانده */
    fun stateAt(today: LocalDate): InstallmentState = when {
        remainingRials == 0L -> InstallmentState.PAID
        dueDate.isBefore(today) -> InstallmentState.OVERDUE
        paidRials > 0L -> InstallmentState.PARTIAL
        ChronoUnit.DAYS.between(today, dueDate) <= 7 -> InstallmentState.DUE_SOON
        else -> InstallmentState.UPCOMING
    }
}

internal data class FeePlan(
    val courseId: String,
    val courseTitle: String,
    val totalRials: Long,
    val discountRials: Long,
    val installments: List<Installment>,
) {
    val netRials: Long get() = (totalRials - discountRials).coerceAtLeast(0L)
    val paidRials: Long get() = installments.sumOf { it.paidRials }
    val remainingRials: Long get() = (netRials - paidRials).coerceAtLeast(0L)
    val paidRatio: Float get() = if (netRials == 0L) 1f else (paidRials.toFloat() / netRials).coerceIn(0f, 1f)
}

internal enum class PayMethod(val label: String) {
    CASH("نقد"), POS("کارت‌خوان"), CARD_TO_CARD("کارت‌به‌کارت"), TRANSFER("حواله‌ی بانکی")
}

internal data class PaymentRecord(
    val id: String,
    val receiptNo: String,           // شناسه‌ی رسید داخلی
    val courseTitle: String,
    val amountRials: Long,
    val paidAt: LocalDateTime,
    val method: PayMethod,
    val recordedBy: String,
    val note: String,
)

internal data class FinanceOverview(
    val netRials: Long,
    val paidRials: Long,
    val remainingRials: Long,
    val overdueRials: Long,
    val overdueCount: Int,
    val nextDue: Installment?,
    val nextDueCourse: String?,
)

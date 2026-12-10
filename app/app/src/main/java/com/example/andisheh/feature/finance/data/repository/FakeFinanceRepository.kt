package com.example.andisheh.feature.finance.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.common.demoPick
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.toJalali
import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.finance.domain.model.Installment
import com.example.andisheh.feature.finance.domain.model.PayMethod
import com.example.andisheh.feature.finance.domain.model.PaymentRecord
import com.example.andisheh.feature.finance.domain.repository.FinanceRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * ریپازیتوری نمونه‌ی مالی: شهریه/اقساط/پرداخت‌ها به‌صورت قطعی (deterministic) از روی دوره‌های ثبت‌نام‌شده ساخته می‌شود.
 * با اتصال به سرور، با پیاده‌سازی Room + Remote عوض می‌شود (مالی فقط آنلاین/فقط‌خواندنی است).
 */
internal class FakeFinanceRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : FinanceRepository {

    private data class Bundle(val plans: List<FeePlan>, val payments: List<PaymentRecord>)

    override fun observePlans(studentId: String): Flow<List<FeePlan>> =
        snapshotFlow { build(studentId) }.map { it.plans }

    override fun observePayments(studentId: String): Flow<List<PaymentRecord>> =
        snapshotFlow { build(studentId) }.map { it.payments }

    private fun hasSibling(studentId: String): Boolean {
        val me = school.user(studentId) ?: return false
        val parents = me.familyIds.mapNotNull { school.user(it) }.filter { "parent" in it.roles }
        return parents.flatMap { it.familyIds }.distinct()
            .filter { it != studentId }
            .mapNotNull { school.user(it) }
            .any { "student" in it.roles && school.coursesOf(it.id).isNotEmpty() }
    }

    private fun build(studentId: String): Bundle {
        val now = clock.now()
        val today: LocalDate = now.toLocalDate()
        val sibling = hasSibling(studentId)
        val plans = mutableListOf<FeePlan>()
        val payments = mutableListOf<PaymentRecord>()

        school.coursesOf(studentId).forEach { course ->
            val total = demoPick("fee-total-${course.id}", listOf(18_000_000L, 24_000_000L, 30_000_000L, 36_000_000L, 42_000_000L))
            val discount = if (sibling) (total / 10 / 100_000L) * 100_000L else 0L
            val net = total - discount
            val count = 3 + demoInt("fee-count-${course.id}", 2)
            val base = (net / count / 100_000L) * 100_000L
            val scenario = if (studentId == "u3") 2 else demoInt("fee-scn-$studentId-${course.id}", 4)

            val installments = (0 until count).map { i ->
                val amount = if (i == count - 1) net - base * (count - 1) else base
                val due = course.startDate.plusMonths(i.toLong())
                val past = !due.isAfter(today)
                val paid = when {
                    !past -> 0L
                    scenario == 2 && i == 1 -> 0L
                    scenario == 1 && i == (0 until count).lastOrNull { course.startDate.plusMonths(it.toLong()) <= today } -> (amount / 2 / 100_000L) * 100_000L
                    else -> amount
                }
                Installment("inst-${course.id}-$studentId-$i", i + 1, due, amount, paid)
            }
            plans += FeePlan(course.id, course.title, total, discount, installments)

            installments.filter { it.paidRials > 0L }.forEach { inst ->
                val seed = "pay-$studentId-${course.id}-${inst.number}"
                val day = inst.dueDate.minusDays(demoInt(seed, 5).toLong())
                val paidDay = if (day.isAfter(today)) today else day
                val at = paidDay.atTime(9 + demoInt("$seed-h", 8), demoInt("$seed-m", 60)).let { if (it.isAfter(now)) now.minusMinutes(5) else it }
                val receipt = "R-${paidDay.toJalali().year}-${(100 + demoInt("$seed-r", 900)).toString().padStart(4, '0')}".toFa()
                payments += PaymentRecord(
                    id = "pr-${inst.id}",
                    receiptNo = receipt,
                    courseTitle = course.title,
                    amountRials = inst.paidRials,
                    paidAt = at,
                    method = demoPick("$seed-meth", PayMethod.entries),
                    recordedBy = demoPick("$seed-by", listOf("منشی آموزشگاه", "حسابدار")),
                    note = "قسط ${inst.number} دوره‌ی ${course.title}",
                )
            }
        }
        return Bundle(plans, payments.sortedByDescending { it.paidAt })
    }
}

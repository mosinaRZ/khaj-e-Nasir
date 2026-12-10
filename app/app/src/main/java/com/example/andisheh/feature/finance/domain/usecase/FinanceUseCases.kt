package com.example.andisheh.feature.finance.domain.usecase

import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.finance.domain.model.FinanceOverview
import com.example.andisheh.feature.finance.domain.model.InstallmentState
import java.time.LocalDate

internal fun buildFinanceOverview(plans: List<FeePlan>, today: LocalDate): FinanceOverview {
    val all = plans.flatMap { p -> p.installments.map { p to it } }
    val overdue = all.filter { (_, i) -> i.stateAt(today) == InstallmentState.OVERDUE }
    val next = all.filter { (_, i) -> i.remainingRials > 0L && !i.dueDate.isBefore(today) }.minByOrNull { (_, i) -> i.dueDate }
    return FinanceOverview(
        netRials = plans.sumOf { it.netRials },
        paidRials = plans.sumOf { it.paidRials },
        remainingRials = plans.sumOf { it.remainingRials },
        overdueRials = overdue.sumOf { (_, i) -> i.remainingRials },
        overdueCount = overdue.size,
        nextDue = next?.second,
        nextDueCourse = next?.first?.courseTitle,
    )
}

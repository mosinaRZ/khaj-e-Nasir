package com.example.andisheh.feature.finance.ui.state

import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.finance.domain.model.FinanceOverview
import com.example.andisheh.feature.finance.domain.model.PaymentRecord
import java.time.LocalDate

internal data class FinanceState(
    val isLoading: Boolean = true,
    val studentName: String = "",
    val plans: List<FeePlan> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val overview: FinanceOverview? = null,
    val today: LocalDate = LocalDate.now(),
    val schoolPhone: String = "",
)

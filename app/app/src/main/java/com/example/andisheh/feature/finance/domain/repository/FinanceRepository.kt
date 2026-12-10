package com.example.andisheh.feature.finance.domain.repository

import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.finance.domain.model.PaymentRecord
import kotlinx.coroutines.flow.Flow

internal interface FinanceRepository {
    fun observePlans(studentId: String): Flow<List<FeePlan>>
    /** جدیدترین اول */
    fun observePayments(studentId: String): Flow<List<PaymentRecord>>
}

package com.example.andisheh.feature.finance.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.feature.finance.domain.usecase.buildFinanceOverview
import com.example.andisheh.feature.finance.ui.state.FinanceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class FinanceViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<FinanceState> = forStudent { ctx ->
        combine(
            container.finance.observePlans(ctx.studentId),
            container.finance.observePayments(ctx.studentId),
        ) { plans, payments ->
            val today = container.clock.today()
            FinanceState(
                isLoading = false,
                studentName = ctx.studentName,
                plans = plans,
                payments = payments,
                overview = buildFinanceOverview(plans, today),
                today = today,
                schoolPhone = container.settings.prefs.phone.ifBlank { "02112345678" },
            )
        }
    }.asState(FinanceState())
}

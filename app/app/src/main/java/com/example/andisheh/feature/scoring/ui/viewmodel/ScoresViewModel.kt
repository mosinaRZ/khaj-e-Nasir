package com.example.andisheh.feature.scoring.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.usecase.buildScoreOverview
import com.example.andisheh.feature.scoring.domain.usecase.rankStandings
import com.example.andisheh.feature.scoring.ui.state.ScoresState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest

internal class ScoresViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    private val scope = MutableStateFlow(LeaderScope.CURRENT_TERM)

    fun setScope(value: LeaderScope) { scope.value = value }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val standings = scope.flatMapLatest { s ->
        combine(
            container.scoring.observeStandings(LeaderScope.ALL),
            container.scoring.observeStandings(s),
        ) { all, scoped -> all to scoped }
    }

    val state: StateFlow<ScoresState> = combine(
        forStudent { c -> container.scoring.observeLedger(c.studentId) },
        standings,
        container.scoring.observeEvents(),
        context.filterNotNull(),
        scope,
    ) { ledger, (all, scoped), events, ctx, sc ->
        val now = container.clock.now()
        val effective = ledger.filter { !it.reversed }.sortedBy { it.at }
        var running = 0f
        val trend = effective.map { running += it.delta; running }
        ScoresState(
            isLoading = false,
            today = now.toLocalDate(),
            myId = ctx.studentId,
            ledger = ledger,
            overview = buildScoreOverview(ledger, all, ctx.studentId, now),
            trend = trend,
            events = events,
            scope = sc,
            leaders = rankStandings(scoped, ctx.studentId),
            termTitle = container.scoring.currentTermTitle(),
        )
    }.asState(ScoresState())
}

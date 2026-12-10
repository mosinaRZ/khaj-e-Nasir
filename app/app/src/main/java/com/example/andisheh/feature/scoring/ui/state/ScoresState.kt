package com.example.andisheh.feature.scoring.ui.state

import com.example.andisheh.feature.scoring.domain.model.LeaderRow
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.model.ScoreEventInfo
import com.example.andisheh.feature.scoring.domain.model.ScoreItem
import com.example.andisheh.feature.scoring.domain.model.ScoreOverview
import java.time.LocalDate

internal data class ScoresState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val myId: String = "",
    val ledger: List<ScoreItem> = emptyList(),
    val overview: ScoreOverview? = null,
    val trend: List<Float> = emptyList(),
    val events: List<ScoreEventInfo> = emptyList(),
    val scope: LeaderScope = LeaderScope.CURRENT_TERM,
    val leaders: List<LeaderRow> = emptyList(),
    val termTitle: String? = null,
)

package com.example.andisheh.feature.reports.ui.state

import com.example.andisheh.feature.reports.domain.model.AcademicReport

internal data class ReportCardState(
    val isLoading: Boolean = true,
    val report: AcademicReport? = null,
)

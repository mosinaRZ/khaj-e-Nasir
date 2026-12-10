package com.example.andisheh.feature.calendar.ui.state

import com.example.andisheh.feature.calendar.domain.model.CalendarEvent
import java.time.LocalDate

internal data class CalendarState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val events: List<CalendarEvent> = emptyList(),
)

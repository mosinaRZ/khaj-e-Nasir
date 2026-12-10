package com.example.andisheh.feature.attendance.ui.state

import com.example.andisheh.feature.attendance.domain.model.AbsenceNotice
import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.NoticeableSession

internal data class AttendanceState(
    val isLoading: Boolean = true,
    val records: List<AttendanceRecord> = emptyList(),
    val notices: List<AbsenceNotice> = emptyList(),
    val noticeable: List<NoticeableSession> = emptyList(),
    val readOnly: Boolean = false,
    val studentName: String = "",
)

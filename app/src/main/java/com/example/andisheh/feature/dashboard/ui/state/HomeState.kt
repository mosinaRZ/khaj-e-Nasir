package com.example.andisheh.feature.dashboard.ui.state

import com.example.andisheh.feature.attendance.domain.model.AttendanceSummary
import com.example.andisheh.feature.comms.domain.model.AdPoster
import com.example.andisheh.feature.comms.domain.model.AnnouncementItem
import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.exams.domain.model.ExamEvent
import com.example.andisheh.feature.finance.domain.model.FinanceOverview
import com.example.andisheh.feature.grading.domain.model.Assignment
import com.example.andisheh.feature.scoring.domain.model.ScoreOverview
import java.time.LocalDateTime

internal data class HomeState(
    val isLoading: Boolean = true,
    val now: LocalDateTime = LocalDateTime.now(),
    val studentName: String = "",
    val viaParent: Boolean = false,
    val canSwitch: Boolean = false,
    val readOnly: Boolean = false,
    val next: Pair<ClassInfo, ClassSession>? = null,
    val nextIsLive: Boolean = false,
    val nextExam: ExamEvent? = null,
    val openAssignments: List<Assignment> = emptyList(),
    val score: ScoreOverview? = null,
    val attendance: AttendanceSummary? = null,
    val finance: FinanceOverview? = null,
    val announcements: List<AnnouncementItem> = emptyList(),
    val posters: List<AdPoster> = emptyList(),
    val unreadNotifications: Int = 0,
)

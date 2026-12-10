package com.example.andisheh.feature.dashboard.ui.viewmodel

import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.ticker
import com.example.andisheh.feature.attendance.domain.usecase.summarize
import com.example.andisheh.feature.dashboard.ui.state.HomeState
import com.example.andisheh.feature.education.domain.model.SessionState
import com.example.andisheh.feature.education.domain.usecase.nextSessionAcross
import com.example.andisheh.feature.exams.domain.usecase.upcomingExams
import com.example.andisheh.feature.finance.domain.usecase.buildFinanceOverview
import com.example.andisheh.feature.grading.domain.model.AssignmentCompletion
import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.usecase.buildScoreOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/** داشبورد خانه‌ی دانشجو/والد: ترکیب جریان‌های همه‌ی ویژگی‌ها در یک وضعیت واحد */
internal class HomeViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    private data class Core(
        val classes: List<com.example.andisheh.feature.education.domain.model.ClassInfo>,
        val exams: List<com.example.andisheh.feature.exams.domain.model.ExamEvent>,
        val assignments: List<com.example.andisheh.feature.grading.domain.model.Assignment>,
        val now: java.time.LocalDateTime,
    )

    private fun core(studentId: String): Flow<Core> = combine(
        container.classes.observeClasses(studentId),
        container.exams.observeExams(studentId),
        container.grading.observeAssignments(studentId),
        container.clock.ticker(),
    ) { c, e, a, now -> Core(c, e, a, now) }

    val state: StateFlow<HomeState> = forStudent { ctx ->
        val sid = ctx.studentId
        combine(
            core(sid),
            container.attendance.observeRecords(sid),
            container.finance.observePlans(sid),
            combine(container.scoring.observeLedger(sid), container.scoring.observeStandings(LeaderScope.ALL)) { l, s -> l to s },
            combine(
                container.announcements.observe(ctx.actorId),
                container.posters.observeActive(),
                container.notifications.observe(ctx.actorId),
            ) { a, p, n -> Triple(a, p, n) },
        ) { core, records, plans, (ledger, standings), (ann, posters, notes) ->
            val next = nextSessionAcross(core.classes, core.now)
            HomeState(
                isLoading = false,
                now = core.now,
                studentName = ctx.studentName,
                viaParent = ctx.viaParent,
                canSwitch = container.account.optionsFor(ctx.actorId).size > 1,
                readOnly = ctx.readOnly,
                next = next,
                nextIsLive = next?.second?.stateAt(core.now) == SessionState.IN_PROGRESS,
                nextExam = upcomingExams(core.exams, core.now).firstOrNull(),
                openAssignments = core.assignments
                    .filter { it.completion != AssignmentCompletion.DONE && (it.dueAt?.isAfter(core.now) ?: false) }
                    .sortedBy { it.dueAt },
                score = buildScoreOverview(ledger, standings, sid, core.now),
                attendance = summarize(records),
                finance = buildFinanceOverview(plans, core.now.toLocalDate()),
                announcements = ann.sortedWith(compareByDescending<com.example.andisheh.feature.comms.domain.model.AnnouncementItem> { it.pinned }.thenByDescending { it.publishedAt }).take(3),
                posters = posters,
                unreadNotifications = notes.count { !it.read },
            )
        }
    }.asState(HomeState())
}

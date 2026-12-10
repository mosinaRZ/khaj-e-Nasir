package com.example.andisheh.feature.attendance.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.feature.attendance.ui.state.AttendanceState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal class AttendanceViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<AttendanceState> = forStudent { ctx ->
        combine(
            container.attendance.observeRecords(ctx.studentId),
            container.attendance.observeNotices(ctx.studentId),
            container.attendance.observeNoticeable(ctx.studentId),
        ) { records, notices, noticeable ->
            AttendanceState(false, records, notices, noticeable, ctx.readOnly, ctx.studentName)
        }
    }.asState(AttendanceState())

    /** نتیجه: null = موفق، وگرنه پیام خطا */
    fun submitNotice(sessionId: String, reason: String, onDone: (String?) -> Unit) {
        val ctx = currentContext ?: return onDone("ابتدا وارد شوید")
        viewModelScope.launch {
            when (val r = container.attendance.submitNotice(ctx, sessionId, reason)) {
                is Outcome.Ok -> onDone(null)
                is Outcome.Fail -> onDone(r.message)
            }
        }
    }

    fun cancelNotice(noticeId: String, onDone: (String?) -> Unit) {
        val ctx = currentContext ?: return onDone("ابتدا وارد شوید")
        viewModelScope.launch {
            when (val r = container.attendance.cancelNotice(ctx, noticeId)) {
                is Outcome.Ok -> onDone(null)
                is Outcome.Fail -> onDone(r.message)
            }
        }
    }
}

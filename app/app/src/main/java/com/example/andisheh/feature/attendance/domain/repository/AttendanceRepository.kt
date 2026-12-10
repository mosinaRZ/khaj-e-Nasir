package com.example.andisheh.feature.attendance.domain.repository

import com.example.andisheh.core.common.Outcome
import com.example.andisheh.feature.account.domain.model.StudentContext
import com.example.andisheh.feature.attendance.domain.model.AbsenceNotice
import com.example.andisheh.feature.attendance.domain.model.AttendanceRecord
import com.example.andisheh.feature.attendance.domain.model.NoticeableSession
import kotlinx.coroutines.flow.Flow

internal interface AttendanceRepository {
    /** جدیدترین اول */
    fun observeRecords(studentId: String): Flow<List<AttendanceRecord>>
    fun observeNotices(studentId: String): Flow<List<AbsenceNotice>>
    fun observeNoticeable(studentId: String): Flow<List<NoticeableSession>>

    /** نیازمند context (ثبت‌کننده‌ی واقعی: دانشجو یا والد). در حالت فقط‌خواندنی (impersonation) رد می‌شود. */
    suspend fun submitNotice(ctx: StudentContext, sessionId: String, reason: String): Outcome<AbsenceNotice>
    suspend fun cancelNotice(ctx: StudentContext, noticeId: String): Outcome<Unit>
}

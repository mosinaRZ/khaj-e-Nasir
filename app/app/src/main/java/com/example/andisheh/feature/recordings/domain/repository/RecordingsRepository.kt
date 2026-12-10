package com.example.andisheh.feature.recordings.domain.repository

import com.example.andisheh.feature.recordings.domain.model.RecordingItem
import kotlinx.coroutines.flow.Flow

internal interface RecordingsRepository {
    fun observe(studentId: String): Flow<List<RecordingItem>>

    /** شبیه‌ساز/اجرای دانلود؛ پیشرفت ۰..۱ و در پایان ۱ (فایل فقط با کنترل دسترسی سرو می‌شود — spec §۷.۷) */
    fun download(recordingId: String): Flow<Float>
}

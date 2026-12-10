package com.example.andisheh.feature.recordings.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDate

/* ضبط‌ها (spec §۵.۶): برای همه‌ی اعضای دوره قابل‌مشاهده و دانلود؛ یک هفته پس از آخرین جلسه‌ی دوره فقط فایل پاک می‌شود */

internal enum class RecordingState(val label: String, val severity: Severity) {
    AVAILABLE("آماده", Severity.POSITIVE),
    PROCESSING("در حال پردازش", Severity.CAUTION),
    PURGED("پاک‌شده", Severity.NEUTRAL),
}

internal data class RecordingItem(
    val id: String,
    val courseId: String,
    val courseTitle: String,
    val sessionNumber: Int,
    val sessionDate: LocalDate,
    val topic: String?,
    val durationMin: Int,
    val sizeMb: Int,
    val state: RecordingState,
    val purgeOn: LocalDate?,         // تاریخ پاک‌سازی فایل (آخرین جلسه + ۷ روز)؛ برای PURGED همان تاریخ گذشته
    val downloaded: Boolean,
)

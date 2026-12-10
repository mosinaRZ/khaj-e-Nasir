package com.example.andisheh.feature.recordings.domain.usecase

import com.example.andisheh.feature.recordings.domain.model.RecordingItem
import com.example.andisheh.feature.recordings.domain.model.RecordingState
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** نگهداری ضبط: تا ۷ روز پس از آخرین جلسه‌ی غیرلغوشده‌ی دوره (spec §۵.۶) */
internal const val RECORDING_RETENTION_DAYS = 7L
/** اعلان درون‌برنامه‌ای ۲ روز قبل از پاک‌سازی */
internal const val RECORDING_WARN_DAYS = 2L

internal fun purgeDateFor(lastSessionDate: LocalDate): LocalDate = lastSessionDate.plusDays(RECORDING_RETENTION_DAYS)

/** روزهای مانده تا پاک‌سازی؛ null اگر ضبط آماده نیست یا تاریخی ندارد */
internal fun RecordingItem.daysUntilPurge(today: LocalDate): Long? =
    if (state != RecordingState.AVAILABLE) null else purgeOn?.let { ChronoUnit.DAYS.between(today, it) }

internal fun RecordingItem.purgeWarning(today: LocalDate): Boolean =
    daysUntilPurge(today)?.let { it <= RECORDING_WARN_DAYS } ?: false

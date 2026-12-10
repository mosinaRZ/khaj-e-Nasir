package com.example.andisheh.feature.recordings.ui.state

import com.example.andisheh.feature.recordings.domain.model.RecordingItem
import java.time.LocalDate

internal data class RecordingsState(
    val isLoading: Boolean = true,
    val items: List<RecordingItem> = emptyList(),
    /** recordingId ← پیشرفت ۰..۱ دانلودهای در جریان */
    val progress: Map<String, Float> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
)

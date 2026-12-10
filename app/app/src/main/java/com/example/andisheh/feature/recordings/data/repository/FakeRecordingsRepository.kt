package com.example.andisheh.feature.recordings.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.SessionStatus
import com.example.andisheh.feature.education.data.repository.demoSessionMode
import com.example.andisheh.feature.education.data.repository.demoTopic
import com.example.andisheh.feature.education.data.repository.sessionNumbers
import com.example.andisheh.feature.education.domain.model.SessionMode
import com.example.andisheh.feature.recordings.domain.model.RecordingItem
import com.example.andisheh.feature.recordings.domain.model.RecordingState
import com.example.andisheh.feature.recordings.domain.usecase.purgeDateFor
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import com.example.andisheh.feature.recordings.domain.repository.RecordingsRepository

/** یک ضبط برای هر جلسه‌ی آنلاینِ برگزارشده؛ پاک‌سازی ۷ روز پس از آخرین جلسه‌ی دوره (spec §۵.۶) */
internal class FakeRecordingsRepository(
    private val school: SchoolStore,
    private val clock: AppClock,
) : RecordingsRepository {

    private val downloaded = MutableStateFlow<Set<String>>(emptySet())

    override fun observe(studentId: String): Flow<List<RecordingItem>> =
        combine(snapshotFlow { build(studentId) }, downloaded) { items, done ->
            items.map { it.copy(downloaded = it.id in done) }
        }

    private fun build(studentId: String): List<RecordingItem> {
        val now = clock.now()
        val today = clock.today()
        val out = mutableListOf<RecordingItem>()
        for (c in school.coursesOf(studentId)) {
            val live = c.sessions.filter { it.status != SessionStatus.CANCELLED }
            val last = live.maxOfOrNull { it.date } ?: continue
            val purgeOn = purgeDateFor(last)
            val numbers = sessionNumbers(c)
            for (s in c.sessions.filter { it.status == SessionStatus.DONE }) {
                val number = numbers[s.id] ?: continue
                if (demoSessionMode(c.category, number) != SessionMode.ONLINE) continue
                val duration = c.slot.endMin - c.slot.startMin
                val end = LocalDateTime.of(s.date, LocalTime.of(c.slot.endMin / 60, c.slot.endMin % 60))
                val sinceEnd = Duration.between(end, now).toMinutes()
                val state = when {
                    purgeOn.isBefore(today) -> RecordingState.PURGED
                    sinceEnd in 0..119 -> RecordingState.PROCESSING
                    else -> RecordingState.AVAILABLE
                }
                val perHour = 400 + demoInt("rec-${c.id}-$number", 401)
                out += RecordingItem(
                    id = "rec-${c.id}-$number", courseId = c.id, courseTitle = c.title, sessionNumber = number,
                    sessionDate = s.date, topic = demoTopic(c.category, number), durationMin = duration,
                    sizeMb = (perHour * duration / 60).coerceAtLeast(1), state = state, purgeOn = purgeOn, downloaded = false,
                )
            }
        }
        return out.sortedByDescending { it.sessionDate }
    }

    override fun download(recordingId: String): Flow<Float> = flow {
        for (i in 1..20) {
            delay(120)
            emit(i / 20f)
        }
        downloaded.value = downloaded.value + recordingId
    }
}

package com.example.andisheh.feature.education.domain.usecase

import com.example.andisheh.feature.education.domain.model.ClassInfo
import com.example.andisheh.feature.education.domain.model.ClassSession
import com.example.andisheh.feature.education.domain.model.SessionState
import java.time.LocalDateTime

/** برش زمانی یک کلاس نسبت به «اکنون» */
internal data class ClassTimeline(
    val past: List<ClassSession>,          // جدیدترین اول
    val current: ClassSession?,            // جلسه‌ی در حال برگزاری
    val next: ClassSession?,               // نزدیک‌ترین جلسه‌ی آینده‌ی قابل‌برگزاری
    val upcoming: List<ClassSession>,      // همه‌ی جلسه‌های آینده (قدیمی‌ترین اول)، شامل next
    val heldCount: Int,
    val liveCount: Int,                    // جلسه‌های غیرلغوشده
    val progress: Float,                   // heldCount / liveCount
) {
    /** «الان جلسه‌ی چندم هستیم»: جلسه‌ی جاری، وگرنه جلسه‌ی بعدی، وگرنه آخرین جلسه‌ی برگزارشده */
    val currentNumber: Int? get() = current?.number ?: next?.number ?: past.firstOrNull { it.state == SessionState.HELD }?.number
}

internal fun ClassInfo.timeline(now: LocalDateTime): ClassTimeline {
    val sorted = sessions.sortedBy { it.start }
    val current = sorted.firstOrNull { it.stateAt(now) == SessionState.IN_PROGRESS }
    val upcoming = sorted.filter {
        it.start.isAfter(now) && it.stateAt(now) in setOf(SessionState.PLANNED, SessionState.SUSPENDED)
    }
    val next = upcoming.firstOrNull { it.stateAt(now) == SessionState.PLANNED }
    val past = sorted.filter { it.end.isBefore(now) || it.state.isFinal }.filter { it !== current }.sortedByDescending { it.start }
    val held = sorted.count { it.state == SessionState.HELD }
    val live = sorted.count { it.state != SessionState.CANCELLED }
    return ClassTimeline(
        past = past,
        current = current,
        next = next,
        upcoming = upcoming,
        heldCount = held,
        liveCount = live,
        progress = if (live == 0) 0f else (held.toFloat() / live).coerceIn(0f, 1f),
    )
}

/** نزدیک‌ترین جلسه‌ی (در حال برگزاری یا آینده) بین چند کلاس */
internal fun nextSessionAcross(classes: List<ClassInfo>, now: LocalDateTime): Pair<ClassInfo, ClassSession>? =
    classes.flatMap { c -> c.sessions.map { c to it } }
        .filter { (_, s) -> s.stateAt(now).let { it == SessionState.IN_PROGRESS || (it == SessionState.PLANNED && s.start.isAfter(now)) } }
        .minByOrNull { (_, s) -> s.start }

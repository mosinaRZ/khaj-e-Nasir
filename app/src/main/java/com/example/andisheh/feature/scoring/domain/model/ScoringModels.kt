package com.example.andisheh.feature.scoring.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

/* امتیاز و لیدربورد (spec §۵.۵ و پیوست ب): دفتر فقط‌افزودنی؛ لیدربورد از روی دفتر محاسبه می‌شود */

internal enum class ScoreSource(val label: String) { AUTO("خودکار"), MANUAL("دستی") }

internal data class ScoreItem(
    val id: String,
    val studentId: String,
    val delta: Int,                  // مثبت/منفی؛ بدون سقف و کف
    val source: ScoreSource,
    val title: String,               // «حضور به‌موقع»، «مشارکت فعال»، …
    val reason: String,
    val courseTitle: String?,
    val at: LocalDateTime,
    val multiplier: Double,          // ضریب رویداد هنگام ثبت (۱ = بدون رویداد)
    val reversed: Boolean,           // با رکورد خنثی‌ساز باطل شده؛ در جمع نمی‌آید
)

internal enum class LeaderScope(val label: String) { CURRENT_TERM("ترم جاری"), ALL("کل") }

/** مجموع امتیاز یک دانشجو (ورودی خام رتبه‌بندی) */
internal data class StandingRow(val studentId: String, val name: String, val total: Int)

internal data class LeaderRow(val studentId: String, val name: String, val total: Int, val rank: Int, val isMe: Boolean)

internal data class ScoreEventInfo(
    val id: String,
    val title: String,
    val multiplier: Double,
    val start: LocalDate,
    val end: LocalDate,
    val courseTitle: String?,        // null = کل آموزشگاه
)

internal data class ScoreOverview(
    val total: Int,
    val rank: Int,
    val population: Int,
    val average: Double,             // میانگین آموزشگاه
    val deltaFromAverage: Double,    // total − average
    val weekDelta: Int,              // مجموع ۷ روز اخیر
    val positiveCount: Int,
    val negativeCount: Int,
)

package com.example.andisheh.feature.scoring.domain.repository

import com.example.andisheh.feature.scoring.domain.model.LeaderScope
import com.example.andisheh.feature.scoring.domain.model.ScoreEventInfo
import com.example.andisheh.feature.scoring.domain.model.ScoreItem
import com.example.andisheh.feature.scoring.domain.model.StandingRow
import kotlinx.coroutines.flow.Flow

internal interface ScoringRepository {
    /** دفتر امتیاز دانشجو، جدیدترین اول (شامل ردیف‌های باطل‌شده با reversed=true) */
    fun observeLedger(studentId: String): Flow<List<ScoreItem>>

    /** مجموع امتیاز همه‌ی دانشجوهای آموزشگاه در بازه (برای لیدربورد؛ نام واقعی، بدون نام مستعار) */
    fun observeStandings(scope: LeaderScope): Flow<List<StandingRow>>

    /** رویدادهای ضریب‌دار فعال یا نزدیک */
    fun observeEvents(): Flow<List<ScoreEventInfo>>

    /** عنوان ترم جاری (مثلاً «ترم پاییز ۱۴۰۵») یا null */
    fun currentTermTitle(): String?
}

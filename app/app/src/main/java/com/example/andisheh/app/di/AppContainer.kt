package com.example.andisheh.app.di

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.SystemAppClock
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.account.data.repository.AccountSession
import com.example.andisheh.feature.appupdate.data.repository.FakeAppConfigRepository
import com.example.andisheh.feature.appupdate.domain.repository.AppConfigRepository
import com.example.andisheh.feature.attendance.data.repository.FakeAttendanceRepository
import com.example.andisheh.feature.attendance.domain.repository.AttendanceRepository
import com.example.andisheh.feature.auth.data.repository.FakeAuthRepository
import com.example.andisheh.feature.auth.domain.repository.AuthRepository
import com.example.andisheh.feature.comms.data.repository.FakeAnnouncementRepository
import com.example.andisheh.feature.comms.data.repository.FakeMessagingRepository
import com.example.andisheh.feature.comms.data.repository.FakeNotificationRepository
import com.example.andisheh.feature.comms.data.repository.FakePosterRepository
import com.example.andisheh.feature.comms.domain.repository.AnnouncementRepository
import com.example.andisheh.feature.comms.domain.repository.MessagingRepository
import com.example.andisheh.feature.comms.domain.repository.NotificationRepository
import com.example.andisheh.feature.comms.domain.repository.PosterRepository
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.education.data.repository.FakeClassesRepository
import com.example.andisheh.feature.education.domain.repository.ClassesRepository
import com.example.andisheh.feature.exams.data.repository.FakeExamsRepository
import com.example.andisheh.feature.exams.domain.repository.ExamsRepository
import com.example.andisheh.feature.finance.data.repository.FakeFinanceRepository
import com.example.andisheh.feature.finance.domain.repository.FinanceRepository
import com.example.andisheh.feature.grading.data.repository.FakeGradingRepository
import com.example.andisheh.feature.grading.domain.repository.GradingRepository
import com.example.andisheh.feature.recordings.data.repository.FakeRecordingsRepository
import com.example.andisheh.feature.recordings.domain.repository.RecordingsRepository
import com.example.andisheh.feature.scoring.data.repository.FakeScoringRepository
import com.example.andisheh.feature.scoring.domain.repository.ScoringRepository
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.feature.settings.model.SettingsStore

/**
 * کانتینر وابستگی‌ها (DI دستی، بدون کتابخانه): گراف را یک‌جا و صریح نگه می‌دارد.
 *
 * امروز همه‌ی ریپازیتوری‌ها «Fake*» هستند و از استورهای درون‌حافظه‌ی پنل مدیریت (SchoolStore، CommsStore، …)
 * می‌خوانند؛ پس هر تغییری که رییس در پنل بدهد (مثلاً لغو جلسه، انتشار اطلاعیه) در اپ دانشجو هم دیده می‌شود.
 * با اتصال بک‌اند، هر Fake با پیاده‌سازی Room + Remote (core/sync) عوض می‌شود و فقط همین کلاس تغییر می‌کند.
 */
internal class AppContainer(
    val school: SchoolStore,
    val security: SecurityStore,
    val settings: SettingsStore,
    val comms: CommsStore,
    val clock: AppClock = SystemAppClock,
) {
    val account = AccountSession(school, clock)

    val auth: AuthRepository = FakeAuthRepository(school, security, account, clock)
    val appConfig: AppConfigRepository = FakeAppConfigRepository()

    val classes: ClassesRepository = FakeClassesRepository(school, settings, clock)
    val attendance: AttendanceRepository = FakeAttendanceRepository(school, clock)
    val recordings: RecordingsRepository = FakeRecordingsRepository(school, clock)

    val grading: GradingRepository = FakeGradingRepository(school, clock)
    val exams: ExamsRepository = FakeExamsRepository(school, clock)
    val scoring: ScoringRepository = FakeScoringRepository(school, settings, attendance, grading, clock)

    val finance: FinanceRepository = FakeFinanceRepository(school, clock)

    val messaging: MessagingRepository = FakeMessagingRepository(school, comms, clock)
    val announcements: AnnouncementRepository = FakeAnnouncementRepository(school, comms, clock)
    val notifications: NotificationRepository = FakeNotificationRepository(school, clock)
    val posters: PosterRepository = FakePosterRepository(comms, settings, clock)
}

internal val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer فراهم نشده است؛ SchoolApp باید LocalAppContainer را تأمین کند.")
}

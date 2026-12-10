package com.example.andisheh.navigation.route

import com.example.andisheh.feature.comms.domain.model.DeepLink
import com.example.andisheh.feature.comms.domain.model.LinkTarget
import kotlinx.serialization.Serializable

/** مسیرهای تایپ‌سیف اپ کاربر (Navigation Compose 2.8) — تب‌ها داخل [MainRoute] هستند */
@Serializable internal data object MainRoute
@Serializable internal data class ClassDetailRoute(val courseId: String)
@Serializable internal data class LiveJoinRoute(val courseId: String, val sessionId: String)
@Serializable internal data class AttendanceRoute(val courseId: String? = null)
@Serializable internal data class RecordingsRoute(val courseId: String? = null)
@Serializable internal data class GradesRoute(val showGradesFirst: Boolean = false)
@Serializable internal data class ExamsRoute(val examId: String? = null)
@Serializable internal data object ScoresRoute
@Serializable internal data object FinanceRoute
@Serializable internal data object ReportCardRoute
@Serializable internal data object NotificationsRoute
@Serializable internal data class ChatRoute(val threadId: String)
@Serializable internal data object ProfileRoute
@Serializable internal data object DevicesRoute

/** نگاشت لینک عمیق اعلان/تقویم → مسیر؛ null یعنی مقصدی برای باز کردن نیست */
internal fun DeepLink.toRoute(): Any? = when (target) {
    LinkTarget.CLASS -> id?.let { ClassDetailRoute(it) }
    LinkTarget.EXAM -> ExamsRoute(id)
    LinkTarget.ASSIGNMENTS -> GradesRoute(showGradesFirst = false)
    LinkTarget.GRADES -> GradesRoute(showGradesFirst = true)
    LinkTarget.SCORES -> ScoresRoute
    LinkTarget.FINANCE -> FinanceRoute
    LinkTarget.ANNOUNCEMENT -> NotificationsRoute
    LinkTarget.RECORDINGS -> RecordingsRoute(id)
    LinkTarget.ATTENDANCE -> AttendanceRoute(id)
    LinkTarget.CHAT -> id?.let { ChatRoute(it) }
}

package com.example.andisheh.core.access

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.security.model.SecurityStore
import java.time.LocalDate

/* ═════════════════════════ Staff contracts ═════════════════════════
 * قراردادهای مشترک بین پوسته‌ی کارکنان و feature ها. هر feature فقط به این‌ها وابسته است،
 * نه به feature دیگر؛ مثلاً تقویم و خانه رویدادها را از CalendarSource ها می‌گیرند.
 */

/** مسیر ناوبری درون پوسته. [id] کلید ویژگی در StaffFeatures است؛ بقیه آرگومان‌های اختیاری‌اند. */
internal data class StaffRoute(
    val id: String,
    val courseId: String? = null,
    val sessionId: String? = null,
    val itemId: String? = null,
    val tab: String? = null,
)

internal interface StaffNav {
    fun open(route: StaffRoute)
    fun back()
}

internal val LocalStaffNav = staticCompositionLocalOf<StaffNav> {
    object : StaffNav {
        override fun open(route: StaffRoute) {}
        override fun back() {}
    }
}

/** شناسه‌ی ویژگی‌ها (StaffFeatures.id) */
internal object Routes {
    const val HOME = "tab.home"
    const val CLASSES = "classes"
    const val CLASS_DETAIL = "class.detail"
    const val CALENDAR = "calendar"
    const val CHAT = "chat"
    const val ACCOUNT = "account"
    const val INBOX = "inbox"
    const val ATTENDANCE = "attendance"
    const val SESSIONS = "sessions"
    const val GRADING = "grading"
    const val EXAMS = "exams"
    const val SCORING = "scoring"
    const val LIVE = "live"
    const val ANNOUNCE = "announce"
    const val SMS = "sms"
    const val ADS = "ads"
    const val CHAT_MONITOR = "chat.monitor"
    const val FINANCE = "finance"
    const val PAYROLL = "payroll"
    const val PAYSLIPS = "payslips"
    const val USERS = "users"
    const val SUPPORT = "support"
    const val REPORTS = "reports"
}

/** کاربر واردشده + سیاست دسترسی او؛ به منبع‌های تقویم و «نیازمند اقدام» داده می‌شود */
internal class StaffCtx(val me: StaffAccount, val policy: AccessPolicy) {
    val userId: String get() = me.userId

    /**
     * دوره‌هایی که کاربر با یکی از مجوزهای [keys] می‌تواند ببیند:
     * دامنه‌ی O ← همه؛ دامنه‌ی C ← همان دوره‌ها؛ دامنه‌ی S ← دوره‌هایی که خودش در آن‌ها دانشجو/استاد است.
     */
    fun courses(school: SchoolStore, vararg keys: String): List<Course> {
        val ks = if (keys.isEmpty()) arrayOf(Perm.COURSES_VIEW) else keys
        return school.courses.filter { c ->
            ks.any { k ->
                policy.can(k, c.id) ||
                    (policy.canSelf(k) && (userId in c.studentIds || c.teacherId == userId))
            }
        }
    }
}

/* ═════════════════════════ Calendar ═════════════════════════ */

internal enum class CalKind(val label: String, val tone: Tone) {
    SESSION("جلسه", Tone.Accent),
    EXAM("آزمون", Tone.Negative),
    DEADLINE("مهلت تکلیف", Tone.Caution),
    HOLIDAY("تعطیل", Tone.Neutral),
    FINANCE("مالی", Tone.Positive),
}

internal data class CalEvent(
    val id: String,
    val date: LocalDate,
    val startMin: Int?,
    val endMin: Int?,
    val title: String,
    val subtitle: String,
    val kind: CalKind,
    val tone: Tone = kind.tone,
    val route: StaffRoute? = null,
)

internal fun interface CalendarSource {
    /** رویدادهای بازه‌ی [from]..[to] (شامل دو سر) که این کاربر مجاز به دیدن آن‌هاست */
    fun events(from: LocalDate, to: LocalDate, ctx: StaffCtx): List<CalEvent>
}

/* ═════════════════════════ Attention («نیازمند اقدام») ═════════════════════════ */

internal data class AttentionItem(
    val id: String,
    val title: String,
    val detail: String,
    val tone: Tone,
    val count: Int,
    val route: StaffRoute?,
)

internal fun interface AttentionSource {
    fun items(ctx: StaffCtx): List<AttentionItem>
}

/* ═════════════════════════ Audit ═════════════════════════ */

/** نوشتن در Audit log یکپارچه (با نام کاربر واردشده: SecurityStore.actorName) */
internal class StaffAudit(private val sec: SecurityStore) {
    fun log(cat: AuditCategory, action: String, target: String, tone: Tone = Tone.Neutral) {
        sec.record(cat, action, target, tone)
    }
}

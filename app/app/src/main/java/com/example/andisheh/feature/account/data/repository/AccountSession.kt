package com.example.andisheh.feature.account.data.repository

import com.example.andisheh.core.access.StaffAccounts
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.account.domain.model.AppSession
import com.example.andisheh.feature.account.domain.model.ContextOption
import com.example.andisheh.feature.account.domain.model.SessionKind
import com.example.andisheh.feature.account.domain.model.StudentContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * وضعیت نشست و «زمینه‌ی دانشجو» (منبع حقیقتِ یگانه برای همه‌ی ViewModel ها).
 *
 * والد با چند فرزند در هر بار باز شدن اپ فرزند را انتخاب می‌کند (spec §۵.۱)؛ چون نشست در حافظه است
 * و با بستن اپ پاک می‌شود، همین رفتار طبیعی است. با یک گزینه، انتخاب خودکار انجام می‌شود.
 */
internal class AccountSession(
    private val school: SchoolStore,
    @Suppress("unused") private val clock: AppClock,
) {
    private val _session = MutableStateFlow<AppSession?>(null)
    val session: StateFlow<AppSession?> = _session.asStateFlow()

    private val _context = MutableStateFlow<StudentContext?>(null)
    val context: StateFlow<StudentContext?> = _context.asStateFlow()

    /** غیر null یعنی باید فرزند انتخاب شود (صفحه‌ی «انتخاب فرزند») */
    private val _pendingPick = MutableStateFlow<List<ContextOption>?>(null)
    val pendingPick: StateFlow<List<ContextOption>?> = _pendingPick.asStateFlow()

    fun optionsFor(userId: String): List<ContextOption> {
        val u = school.user(userId) ?: return emptyList()
        val out = mutableListOf<ContextOption>()
        if ("student" in u.roles) {
            out += ContextOption(u.id, u.name, isSelf = true, hasOwnPhone = u.hasOwnPhone, courseCount = school.coursesOf(u.id).size)
        }
        if ("parent" in u.roles) {
            u.familyIds.mapNotNull { school.user(it) }.filter { "student" in it.roles && it.id != u.id }.forEach { c ->
                out += ContextOption(c.id, c.name, isSelf = false, hasOwnPhone = c.hasOwnPhone, courseCount = school.coursesOf(c.id).size)
            }
        }
        return out
    }

    fun signIn(session: AppSession) {
        _session.value = session
        _context.value = null
        // انتخاب فرزند فقط برای پنل خانواده (کاربر هم‌زمان کارمند و والد در پنل کارکنان پرسیده نمی‌شود)
        val options = if (session.kind == SessionKind.FAMILY) optionsFor(session.userId) else emptyList()
        when (options.size) {
            0 -> _pendingPick.value = null
            1 -> {
                _pendingPick.value = null
                select(session, options.first())
            }
            else -> _pendingPick.value = options
        }
    }

    fun pick(studentId: String) {
        val s = _session.value ?: return
        val option = optionsFor(s.userId).firstOrNull { it.studentId == studentId } ?: return
        _pendingPick.value = null
        select(s, option)
    }

    /** والد می‌خواهد فرزند را عوض کند (از نوار بالای خانه) */
    fun requestSwitch() {
        val s = _session.value ?: return
        val options = optionsFor(s.userId)
        if (options.size > 1) _pendingPick.value = options
    }

    /**
     * پنل دیگری که همین کاربر می‌تواند به آن برود (spec §۴.۱: یک شخص هم‌زمان چند نقش دارد):
     * والد/دانشجو که کارمند هم هست یا مبصر یک دوره است ← پنل کارکنان، و برعکس. null = جابه‌جایی ندارد.
     */
    fun otherPanel(): SessionKind? {
        val s = _session.value ?: return null
        if (s.impersonated) return null
        val u = school.user(s.userId) ?: return null
        val family = u.roles.any { it == "student" || it == "parent" }
        val staff = StaffAccounts.forUser(school, u.id) != null
        return when (s.kind) {
            SessionKind.FAMILY -> if (staff) SessionKind.STAFF else null
            SessionKind.STAFF -> if (family) SessionKind.FAMILY else null
            SessionKind.OWNER -> null
        }
    }

    fun switchPanel() {
        val s = _session.value ?: return
        val target = otherPanel() ?: return
        signIn(s.copy(kind = target))
    }

    private var base: AppSession? = null

    /** «ورود به‌جای کاربر» توسط رییس (spec §۵.۱): نشست رییس نگه داشته می‌شود و با پایان بازگردانده می‌شود */
    fun enterImpersonation(s: AppSession) {
        if (base == null) base = _session.value
        signIn(s)
    }

    fun exitImpersonation() {
        val b = base
        base = null
        if (b != null) signIn(b) else signOut()
    }

    fun signOut() {
        base = null
        _session.value = null
        _context.value = null
        _pendingPick.value = null
    }

    private fun select(s: AppSession, o: ContextOption) {
        _context.value = StudentContext(
            studentId = o.studentId,
            studentName = o.name,
            actorId = s.userId,
            actorName = s.name,
            viaParent = o.studentId != s.userId,
            readOnly = s.impersonated,
        )
    }
}

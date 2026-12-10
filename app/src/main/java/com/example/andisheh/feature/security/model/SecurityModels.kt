package com.example.andisheh.feature.security.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.log
import com.example.andisheh.core.model.roleLabel
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/* ═════════════════════════ Time helpers ═════════════════════════ */

private fun hmOf(dt: LocalDateTime) = String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute).toFa()

internal fun fmtWhen(dt: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
    val d = dt.toLocalDate()
    val today = now.toLocalDate()
    return when {
        d == today -> "امروز ${hmOf(dt)}"
        d == today.minusDays(1) -> "دیروز ${hmOf(dt)}"
        else -> "${Jalali.format(d)} ${hmOf(dt)}"
    }
}

internal fun agoLabel(dt: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
    val m = Duration.between(dt, now).toMinutes().coerceAtLeast(0)
    return when {
        m < 1 -> "هم‌اکنون"
        m < 60 -> "${m.toInt().fa()} دقیقه پیش"
        m < 1440 -> "${(m / 60).toInt().fa()} ساعت پیش"
        else -> "${(m / 1440).toInt().fa()} روز پیش"
    }
}

/* ═════════════════════════ Permissions ═════════════════════════ */

internal data class Permission(val id: String, val label: String, val sensitive: Boolean = false)
internal data class PermissionGroup(val id: String, val title: String, val items: List<Permission>)

internal object PermissionCatalog {
    val groups = listOf(
        PermissionGroup("users", "کاربران", listOf(
            Permission("users.view", "مشاهده کاربران"),
            Permission("users.edit", "ساخت و ویرایش کاربر"),
            Permission("users.link", "پیوند والد و فرزند"),
            Permission("users.lock", "قفل و بازکردن حساب", sensitive = true),
        )),
        PermissionGroup("edu", "آموزش", listOf(
            Permission("edu.view", "مشاهده دوره‌ها"),
            Permission("edu.edit", "ساخت و ویرایش دوره"),
            Permission("edu.attendance", "ثبت حضور و غیاب"),
            Permission("edu.score", "قوانین و رویدادهای امتیاز"),
        )),
        PermissionGroup("comms", "ارتباطات", listOf(
            Permission("comms.sms", "ارسال پیامک انبوه"),
            Permission("comms.content", "پوستر و اطلاعیه"),
            Permission("comms.monitor", "نظارت بر گفتگوها", sensitive = true),
        )),
        PermissionGroup("report", "گزارش‌ها", listOf(
            Permission("report.view", "مشاهده گزارش‌ها"),
        )),
        PermissionGroup("fin", "مالی و حقوق", listOf(
            Permission("fin.view", "مشاهده مالی"),
            Permission("fin.payments", "ثبت پرداخت و هزینه"),
            Permission("fin.payroll", "تصمیم حقوق", sensitive = true),
        )),
        PermissionGroup("sec", "امنیت", listOf(
            Permission("sec.view", "مشاهده لاگ و ورودها"),
            Permission("sec.sessions", "خروج اجباری نشست‌ها", sensitive = true),
            Permission("sec.roles", "مدیریت نقش و مجوز", sensitive = true),
            Permission("sec.impersonate", "ورود به‌جای کاربر", sensitive = true),
        )),
    )
    val all: List<Permission> = groups.flatMap { it.items }
    fun find(id: String): Permission? = all.firstOrNull { it.id == id }
}

/* ═════════════════════════ Records ═════════════════════════ */

internal enum class LoginResult(val label: String, val tone: Tone, val ok: Boolean) {
    SUCCESS("موفق", Tone.Positive, true),
    WRONG_PASSWORD("رمز اشتباه", Tone.Negative, false),
    LOCKED("حساب قفل", Tone.Negative, false),
    UNKNOWN_USER("هویت ناشناس", Tone.Caution, false),
}

internal data class LoginAttempt(
    val id: String,
    val userId: String?,
    val identity: String,
    val device: String,
    val ip: String,
    val time: LocalDateTime,
    val result: LoginResult,
)

internal data class ActiveSession(
    val id: String,
    val userId: String?,      // null = خود رییس
    val name: String,
    val device: String,
    val ip: String,
    val since: LocalDateTime,
    val last: LocalDateTime,
    val current: Boolean = false,
)

internal enum class AuditCategory(val label: String) {
    USER("کاربر"), ROLE("نقش و مجوز"), SESSION("نشست"), AUTH("ورود"), COURSE("آموزش"), FINANCE("مالی"), COMMS("ارتباطات")
}

internal data class AuditEvent(
    val id: String,
    val time: LocalDateTime,
    val actor: String,
    val category: AuditCategory,
    val action: String,
    val target: String,
    val tone: Tone = Tone.Neutral,
)

internal data class Finding(val title: String, val detail: String, val tone: Tone, val penalty: Int, val tab: String)

/* ═════════════════════════ Store ═════════════════════════ */

internal class SecurityStore(private val school: SchoolStore) {
    /** مجوزهای هر نقش (id نقش از RBAC_ROLES). رییس همه‌ی مجوزها را دارد و ذخیره نمی‌شود. */
    val rolePerms = mutableStateMapOf<String, Set<String>>()

    /** مجوزهای اضافه‌ی مستقیم برای هر کاربر (فراتر از نقش‌ها) */
    val grants = mutableStateMapOf<String, Set<String>>()

    val attempts = mutableStateListOf<LoginAttempt>()
    val sessions = mutableStateListOf<ActiveSession>()
    val audit = mutableStateListOf<AuditEvent>()

    /** کاربری که رییس در حال حاضر به‌جای او وارد شده؛ صفحه‌ها باید در این حالت فقط‌خواندنی باشند */
    var impersonating by mutableStateOf<AppUser?>(null)
        private set
    var impersonationReason by mutableStateOf("")
        private set

    /** نام کنشگر برای Audit log؛ پوسته‌ی کارکنان هنگام ورود/خروج آن را به نام کاربر واردشده تغییر می‌دهد */
    var actorName by mutableStateOf("رییس")

    private var seq = 1000
    private fun nid(p: String) = "$p${seq++}"

    init { seed() }

    /* ── audit ── */
    fun record(cat: AuditCategory, action: String, target: String, tone: Tone = Tone.Neutral) {
        audit.add(0, AuditEvent(nid("a"), LocalDateTime.now(), actorName, cat, action, target, tone))
    }

    /* ── permissions ── */
    fun permissionsOf(roleId: String): Set<String> = rolePerms[roleId].orEmpty()

    fun fromRoles(u: AppUser): Set<String> = u.roles.flatMap { permissionsOf(it) }.toSet()

    fun effective(u: AppUser): Set<String> = fromRoles(u) + grants[u.id].orEmpty()

    fun setRolePermissions(roleId: String, perms: Set<String>) {
        val old = permissionsOf(roleId)
        val add = perms - old
        val rem = old - perms
        if (add.isEmpty() && rem.isEmpty()) return
        rolePerms[roleId] = perms
        val sensitive = add.any { PermissionCatalog.find(it)?.sensitive == true }
        record(
            AuditCategory.ROLE, "ویرایش مجوزهای نقش ${roleLabel(roleId)}",
            "+${add.size.fa()} / −${rem.size.fa()}", if (sensitive) Tone.Caution else Tone.Neutral,
        )
    }

    fun applyAssignment(userId: String, roles: List<String>, extra: Set<String>) {
        val u = school.user(userId) ?: return
        if (roles.isEmpty()) return
        val covered = roles.flatMap { permissionsOf(it) }.toSet()
        val cleanExtra = extra - covered
        val rolesChanged = roles.toSet() != u.roles.toSet()
        val oldExtra = grants[userId].orEmpty()
        if (!rolesChanged && cleanExtra == oldExtra) return
        if (rolesChanged) {
            val names = roles.joinToString("، ") { r -> roleLabel(r) }
            school.updateUser(userId) { usr -> usr.copy(roles = roles).log("تغییر نقش‌ها به $names • هم‌اکنون") }
        }
        if (cleanExtra.isEmpty()) grants.remove(userId) else grants[userId] = cleanExtra
        val sensitive = (cleanExtra - oldExtra).any { PermissionCatalog.find(it)?.sensitive == true }
        record(
            AuditCategory.ROLE, "تخصیص نقش و مجوز",
            "${u.name}: ${roles.joinToString("، ") { r -> roleLabel(r) }} + ${cleanExtra.size.fa()} مجوز اضافه",
            if (sensitive) Tone.Caution else Tone.Neutral,
        )
    }

    /* ── accounts ── */
    fun unlock(userId: String) {
        val u = school.user(userId) ?: return
        school.updateUser(userId) { it.copy(status = AccountStatus.ACTIVE).log("باز شدن قفل حساب توسط رییس • هم‌اکنون") }
        record(AuditCategory.USER, "بازکردن قفل حساب", u.name, Tone.Positive)
    }

    /* ── sessions ── */
    private fun afterLogout(userId: String?) {
        if (userId == null) return
        if (sessions.none { it.userId == userId }) {
            school.updateUser(userId) { it.copy(online = false).log("خروج اجباری توسط رییس • هم‌اکنون") }
        }
    }

    fun forceLogout(sessionId: String) {
        val s = sessions.firstOrNull { it.id == sessionId } ?: return
        if (s.current) return
        sessions.remove(s)
        afterLogout(s.userId)
        record(AuditCategory.SESSION, "خروج اجباری نشست", "${s.name} · ${s.device}", Tone.Caution)
    }

    fun forceLogoutUser(userId: String) {
        val rm = sessions.filter { it.userId == userId && !it.current }
        if (rm.isEmpty()) return
        sessions.removeAll(rm)
        afterLogout(userId)
        record(AuditCategory.SESSION, "خروج اجباری همه‌ی نشست‌ها", rm.first().name, Tone.Caution)
    }

    fun forceLogoutAll(): Int {
        val rm = sessions.filter { !it.current }
        if (rm.isEmpty()) return 0
        sessions.removeAll(rm)
        rm.mapNotNull { it.userId }.distinct().forEach { afterLogout(it) }
        record(AuditCategory.SESSION, "خروج اجباری همه‌ی نشست‌ها", "${rm.size.fa()} نشست", Tone.Negative)
        return rm.size
    }

    /* ── impersonation ── */
    fun canImpersonate(u: AppUser) = u.status == AccountStatus.ACTIVE

    /** null = موفق؛ در غیر این صورت متن خطا */
    fun startImpersonation(userId: String, reason: String): String? {
        val u = school.user(userId) ?: return "کاربر پیدا نشد"
        if (impersonating != null) return "ابتدا ورود فعلی را پایان دهید"
        if (!canImpersonate(u)) return "فقط حساب فعال قابل ورود است"
        if (reason.trim().length < 8) return "دلیل ورود را حداقل ۸ حرف بنویسید"
        impersonating = u
        impersonationReason = reason.trim()
        record(AuditCategory.AUTH, "شروع ورود به‌جای کاربر", "${u.name} — ${reason.trim()}", Tone.Negative)
        return null
    }

    fun endImpersonation() {
        val u = impersonating ?: return
        impersonating = null
        impersonationReason = ""
        record(AuditCategory.AUTH, "پایان ورود به‌جای کاربر", u.name)
    }

    /* ── metrics ── */
    fun failedSince(hours: Long): Int {
        val from = LocalDateTime.now().minusHours(hours)
        return attempts.count { !it.result.ok && it.time.isAfter(from) }
    }

    fun sensitiveHolders(): List<AppUser> =
        school.users.filter { u -> effective(u).any { PermissionCatalog.find(it)?.sensitive == true } }

    /** برچسب (روز/ماه جلالی)، موفق‌ها، ناموفق‌ها؛ قدیمی‌ترین روز اول */
    fun dailyCounts(days: Int): Triple<List<String>, List<Float>, List<Float>> {
        val today = LocalDate.now()
        val dates = (days - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val labels = dates.map { Jalali.format(it).takeLast(5) }
        val ok = dates.map { d -> attempts.count { it.result.ok && it.time.toLocalDate() == d }.toFloat() }
        val bad = dates.map { d -> attempts.count { !it.result.ok && it.time.toLocalDate() == d }.toFloat() }
        return Triple(labels, ok, bad)
    }

    fun findings(): List<Finding> {
        val out = mutableListOf<Finding>()
        val locked = school.users.count { it.status == AccountStatus.LOCKED }
        if (locked > 0) out += Finding(
            "${locked.fa()} حساب قفل‌شده", "پس از رمز اشتباه قفل شده‌اند؛ علت را بررسی و در صورت نیاز باز کنید.",
            Tone.Negative, minOf(15, locked * 5), "dash",
        )
        val f24 = failedSince(24)
        if (f24 >= 3) out += Finding(
            "${f24.fa()} ورود ناموفق در ۲۴ ساعت اخیر", "الگوی تلاش‌های مکرر را در تب ورودها ببینید.",
            if (f24 >= 10) Tone.Negative else Tone.Caution, minOf(15, f24), "logins",
        )
        val from = LocalDateTime.now().minusHours(24)
        val unknown = attempts.count { it.result == LoginResult.UNKNOWN_USER && it.time.isAfter(from) }
        if (unknown > 0) out += Finding(
            "تلاش ورود با هویت ناشناس", "${unknown.fa()} تلاش با شماره‌ی ثبت‌نشده؛ احتمال حدس‌زدن حساب.",
            Tone.Caution, 5, "logins",
        )
        val unact = school.users.count { it.status == AccountStatus.UNACTIVATED }
        if (unact > 0) out += Finding(
            "${unact.fa()} حساب فعال‌نشده", "حساب‌های بدون اولین ورود سطح حمله را بالا می‌برند.",
            Tone.Caution, minOf(9, unact * 3), "assign",
        )
        val direct = grants.count { (_, g) -> g.any { PermissionCatalog.find(it)?.sensitive == true } }
        if (direct > 0) out += Finding(
            "${direct.fa()} کاربر با مجوز حساس مستقیم", "مجوزهای حساس بهتر است از مسیر نقش داده شوند.",
            Tone.Caution, direct * 4, "assign",
        )
        val multi = school.users.count { it.devices.size >= 3 }
        if (multi > 0) out += Finding(
            "${multi.fa()} کاربر با ۳ دستگاه یا بیشتر", "دستگاه‌های اضافه را در نشست‌ها بررسی کنید.",
            Tone.Neutral, minOf(6, multi * 2), "sessions",
        )
        return out
    }

    fun score(): Int = (100 - findings().sumOf { it.penalty }).coerceIn(0, 100)

    /* ── seed ── */
    private fun seed() {
        val now = LocalDateTime.now()
        fun ago(min: Long) = now.minusMinutes(min)

        rolePerms["teacher"] = setOf("users.view", "edu.view", "edu.attendance", "edu.score", "report.view")
        rolePerms["assistant"] = setOf("users.view", "users.edit", "users.link", "edu.view", "comms.sms", "comms.content", "report.view")
        rolePerms["parent"] = emptySet()
        rolePerms["student"] = emptySet()
        grants["u5"] = setOf("sec.sessions")

        fun att(uid: String?, ident: String, dev: String, ip: String, min: Long, r: LoginResult) {
            attempts.add(LoginAttempt(nid("l"), uid, ident, dev, ip, ago(min), r))
        }
        att("u1", "کیانوش فرهادی", "Samsung Galaxy Tab S9", "5.112.34.81", 25, LoginResult.SUCCESS)
        att("u7", "دکتر سهراب نادری", "Chrome 126 / Windows", "5.113.4.9", 55, LoginResult.WRONG_PASSWORD)
        att("u7", "دکتر سهراب نادری", "Chrome 126 / Windows", "5.113.4.9", 53, LoginResult.SUCCESS)
        att(null, "09120000000", "ناشناس", "185.220.101.4", 90, LoginResult.UNKNOWN_USER)
        att(null, "09120000000", "ناشناس", "185.220.101.4", 88, LoginResult.UNKNOWN_USER)
        att(null, "09120000000", "ناشناس", "185.220.101.4", 85, LoginResult.UNKNOWN_USER)
        att("u6", "رضا کاظمی", "Android 13", "5.201.66.14", 180, LoginResult.WRONG_PASSWORD)
        att("u6", "رضا کاظمی", "Android 13", "5.201.66.14", 175, LoginResult.WRONG_PASSWORD)
        att("u5", "مریم فرهادی", "Samsung Galaxy S24", "5.112.90.12", 190, LoginResult.SUCCESS)
        att("u7", "دکتر سهراب نادری", "تبلت کلاسی هوشمند ۹۰۲", "5.113.4.9", 340, LoginResult.SUCCESS)
        att("u8", "مهندس نیلوفر راد", "OnePlus 12", "2.176.55.3", 400, LoginResult.SUCCESS)
        att("u1", "کیانوش فرهادی", "Xiaomi Redmi Note 13", "5.112.34.81", 600, LoginResult.WRONG_PASSWORD)
        att("u9", "دکتر آرش منصوری", "iPhone 15", "5.200.12.77", 1500, LoginResult.SUCCESS)
        att("u1", "کیانوش فرهادی", "Xiaomi Redmi Note 13", "5.112.34.81", 1700, LoginResult.SUCCESS)
        att("u5", "مریم فرهادی", "تبلت اداری ۲", "5.112.90.12", 2900, LoginResult.SUCCESS)
        att("u7", "دکتر سهراب نادری", "Google Pixel 8", "5.113.4.9", 4300, LoginResult.SUCCESS)
        listOf(4340L, 4338L, 4336L, 4334L, 4332L).forEach {
            att("u3", "امیرحسین کاظمی", "Xiaomi Pad 6", "37.255.18.200", it, LoginResult.WRONG_PASSWORD)
        }
        att("u3", "امیرحسین کاظمی", "Xiaomi Pad 6", "37.255.18.200", 4331, LoginResult.LOCKED)
        att("u8", "مهندس نیلوفر راد", "OnePlus 12", "2.176.55.3", 5760, LoginResult.SUCCESS)
        att("u9", "دکتر آرش منصوری", "iPhone 15", "5.200.12.77", 7200, LoginResult.SUCCESS)
        att("u1", "کیانوش فرهادی", "Samsung Galaxy Tab S9", "5.112.34.81", 8700, LoginResult.SUCCESS)
        att("u5", "مریم فرهادی", "Samsung Galaxy S24", "5.112.90.12", 10100, LoginResult.SUCCESS)
        att("u7", "دکتر سهراب نادری", "Chrome 126 / Windows", "5.113.4.9", 9800, LoginResult.SUCCESS)

        school.users.filter { it.online }.forEach { u ->
            u.devices.filter { it.lastSeen == "آنلاین" }.forEachIndexed { i, d ->
                sessions.add(ActiveSession(nid("s"), u.id, u.name, d.name, "5.112.${30 + i * 7}.${40 + i}", ago(120L + i * 45), ago(2L + i * 3)))
            }
        }
        sessions.add(ActiveSession(nid("s"), "u1", "کیانوش فرهادی", "Xiaomi Redmi Note 13", "5.112.34.81", ago(300), ago(140)))
        sessions.add(ActiveSession("s-self", null, "رییس (شما)", "این دستگاه", "5.112.34.10", ago(75), ago(0), current = true))

        fun ev(min: Long, actor: String, c: AuditCategory, action: String, target: String, tone: Tone = Tone.Neutral) {
            audit.add(AuditEvent(nid("a"), ago(min), actor, c, action, target, tone))
        }
        ev(12, "دکتر سهراب نادری", AuditCategory.COURSE, "ثبت حضور و غیاب جلسه ۸", "ریاضی پیشرفته")
        ev(45, "رییس", AuditCategory.COURSE, "توقف دوره", "المپیاد ریاضی", Tone.Caution)
        ev(190, "رییس", AuditCategory.USER, "ایجاد حساب", "پریا شریفی")
        ev(900, "رییس", AuditCategory.ROLE, "تخصیص نقش پشتیبان", "مریم فرهادی")
        ev(1500, "رییس", AuditCategory.FINANCE, "ثبت پرداخت شهریه", "سارا فرهادی")
        ev(2000, "سیستم", AuditCategory.COURSE, "تکمیل ظرفیت دوره", "برنامه‌نویسی پایتون")
        ev(2900, "رییس", AuditCategory.SESSION, "خروج اجباری نشست", "آرش منصوری · iPhone 15", Tone.Caution)
        ev(4331, "سیستم", AuditCategory.AUTH, "قفل خودکار حساب (۵ رمز اشتباه)", "امیرحسین کاظمی", Tone.Negative)
        ev(5000, "رییس", AuditCategory.ROLE, "ویرایش مجوزهای نقش مدرس", "+۲ / −۰")
    }
}

package com.example.andisheh.feature.comms.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.Course
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.core.model.log
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.feature.settings.model.SettingsStore
import com.example.andisheh.navigation.FeatureCatalog
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/* ═════════════════════════ Communications ═════════════════════════
 * مدل‌ها و منطق «ارتباطات»: پیامک انبوه · دسته‌ها و تأیید · گزارش · قالب‌ها ·
 * پوستر · اطلاعیه · نظارت بر گفتگوها (نقشه‌ی FeatureCatalog: m.*).
 *
 * قاعده‌ی پروژه: همه‌ی اعتبارسنجی‌ها اینجاست و UI فقط پیام خطا را نشان می‌دهد
 * (نتیجه‌ی null = موفق).
 */

/* ═════════════════════════ SMS helpers ═════════════════════════ */

internal const val SMS_PART_PRICE = 650          // تومان برای هر بخش پیامک (نمونه)
internal const val SMS_MAX_PARTS = 6
internal const val SMS_CONFIRM_THRESHOLD = 5     // از این تعداد گیرنده به بالا تأیید صریح لازم است

/** متغیرهای مجاز در متن پیامک و قالب‌ها */
internal val SMS_TOKENS = listOf("{نام}", "{دوره}", "{تاریخ}", "{آموزشگاه}")

private val MOBILE = Regex("^09\\d{9}$")
internal fun validMobile(p: String) = MOBILE.matches(normalizeFa(p).trim())

internal fun cmMoney(n: Int): String =
    String.format(Locale.US, "%,d", n).replace(',', '٬').toFa() + " تومان"

internal fun cmPct(f: Float) = "${(f * 100).toInt().fa()}٪"

internal data class SmsLength(val chars: Int, val parts: Int, val unicode: Boolean, val perPart: Int)

/** پیامک فارسی (یونیکد) ۷۰ نویسه‌ی اول و ۶۷ نویسه برای هر بخش بعدی؛ لاتین ۱۶۰/۱۵۳ */
internal fun smsLength(text: String): SmsLength {
    val unicode = text.any { it.code > 127 }
    val (single, multi) = if (unicode) 70 to 67 else 160 to 153
    val n = text.length
    val parts = when {
        n == 0 -> 0
        n <= single -> 1
        else -> (n + multi - 1) / multi
    }
    return SmsLength(n, parts, unicode, if (parts <= 1) single else multi)
}

internal fun unknownTokens(body: String): List<String> =
    Regex("\\{[^}]*\\}").findAll(body).map { it.value }.filter { it !in SMS_TOKENS }.distinct().toList()

/** درگاه ارسال؛ برای اتصال به سرویس واقعی پیامک فقط همین رابط را پیاده کنید. null = موفق */
internal fun interface SmsGateway {
    fun send(phone: String, text: String): String?
}

/** درگاه آزمایشی: شماره‌ی نامعتبر همیشه ناموفق؛ شماره‌های ختم‌شده به ۹ بار اول ناموفق و در تلاش دوباره موفق */
internal object FakeSmsGateway : SmsGateway {
    private val seen = mutableSetOf<String>()
    override fun send(phone: String, text: String): String? = when {
        !validMobile(phone) -> "شماره‌ی موبایل نامعتبر است"
        phone.last() == '9' && seen.add(phone) -> "گوشی خاموش یا خارج از دسترس"
        else -> null
    }
}

/* ═════════════════════════ SMS models ═════════════════════════ */

internal data class SmsCategory(
    val id: String,
    val title: String,
    val hint: String,
    val needsApproval: Boolean,
    val optOutFooter: Boolean,
    val dailyCap: Int,
    val builtin: Boolean = false,
)

internal data class SmsTemplate(
    val id: String,
    val title: String,
    val body: String,
    val categoryId: String,
    val builtin: Boolean = false,
)

/** مخاطبان: نقش ∩ دوره ∩ وضعیت حساب. هر بخش خالی یعنی «بدون محدودیت»؛ هر سه خالی یعنی «هیچ‌کس» */
internal data class Audience(
    val roles: Set<String> = emptySet(),
    val courseIds: Set<String> = emptySet(),
    val statuses: Set<AccountStatus> = emptySet(),
) {
    val isEmpty: Boolean get() = roles.isEmpty() && courseIds.isEmpty() && statuses.isEmpty()
}

internal data class Recipient(val userId: String, val name: String, val phone: String, val via: String?, val problem: String?)

internal data class Resolved(val sendable: List<Recipient>, val skipped: List<Recipient>, val duplicates: Int)

internal enum class DeliveryStatus(val label: String, val tone: Tone) {
    DELIVERED("تحویل‌شده", Tone.Positive), FAILED("ناموفق", Tone.Negative)
}

internal data class SmsDelivery(
    val id: String,
    val userId: String,
    val name: String,
    val phone: String,
    val text: String,
    val status: DeliveryStatus,
    val error: String? = null,
)

internal enum class BatchStatus(val label: String, val tone: Tone) {
    PENDING("در انتظار تأیید", Tone.Caution), SENT("ارسال‌شده", Tone.Positive), REJECTED("ردشده", Tone.Negative)
}

internal data class SmsBatch(
    val id: String,
    val title: String,
    val categoryId: String,
    val body: String,
    val audienceLabel: String,
    val audience: Audience,
    val createdAt: LocalDateTime,
    val status: BatchStatus,
    val count: Int,
    val deliveries: List<SmsDelivery> = emptyList(),
    val note: String = "",
    val decidedAt: LocalDateTime? = null,
) {
    val delivered: Int get() = deliveries.count { it.status == DeliveryStatus.DELIVERED }
    val failed: Int get() = deliveries.count { it.status == DeliveryStatus.FAILED }
    val parts: Int get() = deliveries.sumOf { smsLength(it.text).parts }
    val rate: Float get() = if (deliveries.isEmpty()) 0f else delivered.toFloat() / deliveries.size
}

internal data class SubmitResult(val error: String? = null, val batch: SmsBatch? = null)

/** پیش‌نویس صفحه‌ی ارسال؛ با جابه‌جایی بین تب‌ها حفظ می‌شود */
internal class SmsDraft {
    var title by mutableStateOf("")
    var categoryId by mutableStateOf("info")
    var body by mutableStateOf("")
    var audience by mutableStateOf(Audience())
}

/* ═════════════════════════ Poster & notice models ═════════════════════════ */

internal enum class PosterStyle(val label: String) { BLUE("آبی الکتریکی"), INK("مشکی"), PAPER("سفید") }

internal enum class PosterStatus(val label: String, val tone: Tone) {
    DRAFT("پیش‌نویس", Tone.Neutral), LIVE("منتشرشده", Tone.Positive), ARCHIVED("بایگانی", Tone.Caution)
}

internal data class PosterForm(
    val headline: String,
    val subtitle: String,
    val details: String,
    val cta: String,
    val style: PosterStyle,
    val courseId: String?,
    val startText: String,
    val endText: String,
)

internal data class Poster(
    val id: String,
    val headline: String,
    val subtitle: String,
    val details: String,
    val cta: String,
    val style: PosterStyle,
    val courseId: String?,
    val status: PosterStatus,
    val start: LocalDate?,
    val end: LocalDate?,
    val views: Int = 0,
    val updatedAt: LocalDateTime = LocalDateTime.now(),
) {
    fun showing(today: LocalDate) =
        status == PosterStatus.LIVE && (start == null || !today.isBefore(start)) && (end == null || !today.isAfter(end))

    fun stateLabel(today: LocalDate): Pair<String, Tone> = when {
        status != PosterStatus.LIVE -> status.label to status.tone
        end != null && today.isAfter(end) -> "پایان‌یافته" to Tone.Caution
        start != null && today.isBefore(start) -> "زمان‌بندی‌شده" to Tone.Accent
        else -> "در حال نمایش" to Tone.Positive
    }
}

internal enum class NoticePriority(val label: String, val tone: Tone) {
    NORMAL("عادی", Tone.Neutral), IMPORTANT("مهم", Tone.Caution), URGENT("فوری", Tone.Negative)
}

internal enum class NoticeStatus(val label: String, val tone: Tone) {
    DRAFT("پیش‌نویس", Tone.Neutral), PUBLISHED("منتشرشده", Tone.Positive), ARCHIVED("بایگانی", Tone.Caution)
}

internal data class NoticeForm(
    val title: String,
    val body: String,
    val priority: NoticePriority,
    val roles: Set<String>,
    val pinned: Boolean,
    val expiryText: String,
)

internal data class Notice(
    val id: String,
    val title: String,
    val body: String,
    val priority: NoticePriority,
    val roles: Set<String>,          // خالی = همه
    val pinned: Boolean,
    val status: NoticeStatus,
    val publishedAt: LocalDateTime?,
    val expiresOn: LocalDate?,
    val readBy: Int,
    val audienceSize: Int,
    val updatedAt: LocalDateTime = LocalDateTime.now(),
) {
    fun active(today: LocalDate) = status == NoticeStatus.PUBLISHED && (expiresOn == null || !today.isAfter(expiresOn))
    val readRatio: Float get() = if (audienceSize == 0) 0f else (readBy.toFloat() / audienceSize).coerceIn(0f, 1f)
}

/* ═════════════════════════ Chat models ═════════════════════════ */

internal enum class ThreadKind(val label: String) { DIRECT("خصوصی"), COURSE("گروه دوره") }

internal data class ChatMessage(
    val id: String,
    val senderId: String,
    val text: String,
    val time: LocalDateTime,
    val hidden: Boolean = false,
)

internal data class ChatThread(
    val id: String,
    val kind: ThreadKind,
    val memberIds: List<String>,
    val courseId: String?,
    val messages: List<ChatMessage>,
    val reviewed: Boolean = false,
    val muted: Boolean = false,
) {
    val last: ChatMessage? get() = messages.lastOrNull()
}

/* ═════════════════════════ Store ═════════════════════════ */

internal class CommsStore(
    private val school: SchoolStore,
    private val settings: SettingsStore,
    private val sec: SecurityStore,
    private val gateway: SmsGateway = FakeSmsGateway,
) {
    val draft = SmsDraft()
    val categories = mutableStateListOf<SmsCategory>()
    val templates = mutableStateListOf<SmsTemplate>()
    val batches = mutableStateListOf<SmsBatch>()
    val posters = mutableStateListOf<Poster>()
    val notices = mutableStateListOf<Notice>()
    val threads = mutableStateListOf<ChatThread>()
    val blockedWords = mutableStateListOf<String>()

    private val viewed = mutableSetOf<String>()
    private var seq = 500
    private fun nid(p: String) = "$p${seq++}"
    private fun key(s: String) = normalizeFa(s).replace(" ", "")

    init { seed() }

    /* ── summary (برای نشان‌ها و داشبورد) ── */
    val pendingCount: Int get() = batches.count { it.status == BatchStatus.PENDING }
    val reviewCount: Int get() = threads.count { needsReview(it) }

    /* ═════════ SMS: categories ═════════ */

    fun category(id: String?) = categories.firstOrNull { it.id == id }

    /** پیام‌های امروز که سقف روزانه را مصرف می‌کنند (ارسال‌شده + در انتظار تأیید) */
    fun committedToday(catId: String): Int {
        val today = LocalDate.now()
        return batches.filter {
            it.categoryId == catId && it.status != BatchStatus.REJECTED && it.createdAt.toLocalDate() == today
        }.sumOf { it.count }
    }

    private fun validateCategory(id: String?, title: String, cap: Int): String? {
        if (title.trim().isEmpty()) return "نام دسته را وارد کنید"
        if (cap <= 0) return "سقف روزانه باید بیشتر از صفر باشد"
        if (categories.any { it.id != id && key(it.title) == key(title) }) return "دسته‌ای با این نام وجود دارد"
        return null
    }

    fun addCategory(title: String, hint: String, needsApproval: Boolean, optOut: Boolean, cap: Int): String? {
        validateCategory(null, title, cap)?.let { return it }
        categories.add(SmsCategory(nid("k"), title.trim(), hint.trim(), needsApproval, optOut, cap))
        sec.record(AuditCategory.COMMS, "ساخت دسته‌ی پیامک", title.trim())
        return null
    }

    fun updateCategory(id: String, title: String, hint: String, needsApproval: Boolean, optOut: Boolean, cap: Int): String? {
        val old = category(id) ?: return "دسته پیدا نشد"
        validateCategory(id, title, cap)?.let { return it }
        categories[categories.indexOf(old)] =
            old.copy(title = title.trim(), hint = hint.trim(), needsApproval = needsApproval, optOutFooter = optOut, dailyCap = cap)
        sec.record(AuditCategory.COMMS, "ویرایش دسته‌ی پیامک", title.trim())
        return null
    }

    fun deleteCategory(id: String): String? {
        val c = category(id) ?: return "دسته پیدا نشد"
        if (c.builtin) return "دسته‌های پیش‌فرض قابل حذف نیستند"
        if (templates.any { it.categoryId == id } || batches.any { it.categoryId == id })
            return "این دسته در قالب‌ها یا گزارش‌ها استفاده شده است"
        categories.remove(c)
        sec.record(AuditCategory.COMMS, "حذف دسته‌ی پیامک", c.title, Tone.Caution)
        return null
    }

    /* ═════════ SMS: audience ═════════ */

    fun phoneOf(u: AppUser): Pair<String, String?> {
        if (u.phone.isNotBlank()) return u.phone to null
        val parent = u.familyIds.mapNotNull { school.user(it) }.firstOrNull { "parent" in it.roles && it.phone.isNotBlank() }
        return if (parent != null) parent.phone to parent.name else "" to null
    }

    private fun inScope(u: AppUser, cs: List<Course>) = cs.any { c ->
        u.id in c.studentIds || u.id == c.teacherId || u.id == c.monitorId ||
            ("parent" in u.roles && u.familyIds.any { it in c.studentIds })
    }

    private fun matches(u: AppUser, a: Audience): Boolean {
        if (a.isEmpty) return false
        val cs = a.courseIds.mapNotNull { school.course(it) }
        return (a.roles.isEmpty() || u.roles.any { it in a.roles }) &&
            (a.statuses.isEmpty() || u.status in a.statuses) &&
            (cs.isEmpty() || inScope(u, cs))
    }

    fun resolve(a: Audience): Resolved {
        val ok = mutableListOf<Recipient>()
        val bad = mutableListOf<Recipient>()
        val seen = mutableSetOf<String>()
        var dup = 0
        for (u in school.users) {
            if (!matches(u, a)) continue
            val (raw, via) = phoneOf(u)
            val p = normalizeFa(raw).trim()
            if (p.isEmpty()) bad.add(Recipient(u.id, u.name, "", null, "بدون شماره"))
            else if (!validMobile(p)) bad.add(Recipient(u.id, u.name, p, via, "شماره نامعتبر"))
            else if (!seen.add(p)) dup++
            else ok.add(Recipient(u.id, u.name, p, via, null))
        }
        return Resolved(ok, bad, dup)
    }

    fun audienceLabel(a: Audience): String {
        val parts = mutableListOf<String>()
        if (a.roles.isNotEmpty()) parts.add(RBAC_ROLES.filter { it.id in a.roles }.joinToString("، ") { it.label })
        if (a.courseIds.isNotEmpty()) parts.add("دوره: " + a.courseIds.mapNotNull { school.course(it)?.title }.joinToString("، "))
        if (a.statuses.isNotEmpty()) parts.add("حساب " + a.statuses.joinToString("، ") { it.label })
        return if (parts.isEmpty()) "بدون مخاطب" else parts.joinToString(" · ")
    }

    /* ═════════ SMS: render & send ═════════ */

    private fun courseFor(userId: String, a: Audience): Course? {
        val chosen = a.courseIds.mapNotNull { school.course(it) }
        val ids = listOf(userId) + (school.user(userId)?.familyIds ?: emptyList())
        val pool = if (chosen.isNotEmpty()) chosen else school.courses.filter { c -> ids.any { it in c.studentIds } || c.teacherId == userId }
        return pool.firstOrNull { c -> ids.any { it in c.studentIds } || c.teacherId == userId } ?: pool.firstOrNull()
    }

    /** متن نهایی برای یک گیرنده؛ اگر شماره‌ی والد استفاده شود، «{نام}» نام والد است */
    fun render(body: String, r: Recipient, a: Audience, cat: SmsCategory?): String {
        val course = courseFor(r.userId, a)
        var t = body
            .replace("{نام}", r.via ?: r.name)
            .replace("{دوره}", course?.title ?: "دوره‌ی شما")
            .replace("{تاریخ}", Jalali.format(LocalDate.now()))
            .replace("{آموزشگاه}", settings.prefs.schoolName)
        if (cat?.optOutFooter == true) t += "\nلغو ۱۱"
        return t
    }

    private fun deliver(b: SmsBatch): SmsBatch {
        val cat = category(b.categoryId)
        val ds = resolve(b.audience).sendable.map { r ->
            val text = render(b.body, r, b.audience, cat)
            val err = gateway.send(r.phone, text)
            SmsDelivery(
                nid("d"), r.userId, r.name, r.phone, text,
                if (err == null) DeliveryStatus.DELIVERED else DeliveryStatus.FAILED, err,
            )
        }
        return b.copy(status = BatchStatus.SENT, deliveries = ds, count = ds.size, decidedAt = LocalDateTime.now())
    }

    fun submit(title: String, categoryId: String, body: String, a: Audience): SubmitResult {
        val cat = category(categoryId) ?: return SubmitResult("دسته‌ی پیام انتخاب نشده است")
        if (body.isBlank()) return SubmitResult("متن پیامک خالی است")
        unknownTokens(body).firstOrNull()?.let { return SubmitResult("متغیر ناشناخته: $it") }
        if (a.isEmpty) return SubmitResult("مخاطبی انتخاب نشده است")
        val res = resolve(a)
        if (res.sendable.isEmpty()) return SubmitResult("هیچ گیرنده‌ای با شماره‌ی معتبر پیدا نشد")
        val worst = res.sendable.maxOf { smsLength(render(body, it, a, cat)).parts }
        if (worst > SMS_MAX_PARTS) return SubmitResult("متن بیش از ${SMS_MAX_PARTS.fa()} بخش می‌شود؛ کوتاه‌تر کنید")
        val left = cat.dailyCap - committedToday(cat.id)
        if (res.sendable.size > left) {
            return SubmitResult("سقف روزانه‌ی «${cat.title}» (${cat.dailyCap.fa()} پیام) پر می‌شود؛ ${left.coerceAtLeast(0).fa()} پیام باقی مانده است")
        }
        val t = title.trim().ifEmpty { "${cat.title} · ${Jalali.format(LocalDate.now())}" }
        val base = SmsBatch(
            nid("b"), t, cat.id, body, audienceLabel(a), a, LocalDateTime.now(),
            BatchStatus.PENDING, res.sendable.size,
        )
        val batch = if (cat.needsApproval) base else deliver(base)
        batches.add(0, batch)
        sec.record(
            AuditCategory.COMMS,
            if (cat.needsApproval) "ثبت پیامک برای تأیید" else "ارسال پیامک انبوه",
            "$t · ${res.sendable.size.fa()} گیرنده",
        )
        return SubmitResult(batch = batch)
    }

    fun approve(id: String): String? {
        val i = batches.indexOfFirst { it.id == id }
        if (i < 0) return "پیامک پیدا نشد"
        val b = batches[i]
        if (b.status != BatchStatus.PENDING) return "این پیامک قبلاً بررسی شده است"
        val sent = deliver(b)
        if (sent.deliveries.isEmpty()) return "گیرنده‌ی معتبری باقی نمانده است"
        batches[i] = sent
        sec.record(AuditCategory.COMMS, "تأیید و ارسال پیامک", "${b.title} · ${sent.count.fa()} گیرنده", Tone.Positive)
        return null
    }

    fun reject(id: String, reason: String): String? {
        val i = batches.indexOfFirst { it.id == id }
        if (i < 0) return "پیامک پیدا نشد"
        val b = batches[i]
        if (b.status != BatchStatus.PENDING) return "این پیامک قبلاً بررسی شده است"
        batches[i] = b.copy(status = BatchStatus.REJECTED, note = reason.trim(), decidedAt = LocalDateTime.now())
        sec.record(AuditCategory.COMMS, "رد پیامک", b.title, Tone.Caution)
        return null
    }

    /** تعداد پیامکی که این‌بار تحویل شد */
    fun retryFailed(id: String): Int {
        val i = batches.indexOfFirst { it.id == id }
        if (i < 0) return 0
        val b = batches[i]
        var fixed = 0
        val ds = b.deliveries.map { d ->
            if (d.status != DeliveryStatus.FAILED) d
            else {
                val err = gateway.send(d.phone, d.text)
                if (err == null) { fixed++; d.copy(status = DeliveryStatus.DELIVERED, error = null) } else d.copy(error = err)
            }
        }
        batches[i] = b.copy(deliveries = ds)
        sec.record(AuditCategory.COMMS, "ارسال مجدد پیامک‌های ناموفق", "${b.title} · ${fixed.fa()} موفق")
        return fixed
    }

    /** شمار پیامک ارسالی در n روز اخیر؛ قدیمی‌ترین روز اول */
    fun dailyCounts(days: Int = 7, today: LocalDate = LocalDate.now()): List<Pair<LocalDate, Int>> =
        (days - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            d to batches.filter { it.status == BatchStatus.SENT && it.createdAt.toLocalDate() == d }.sumOf { it.deliveries.size }
        }

    /* ═════════ SMS: templates ═════════ */

    private fun validateTemplate(id: String?, title: String, body: String): String? {
        if (title.trim().isEmpty()) return "عنوان قالب را وارد کنید"
        if (body.trim().isEmpty()) return "متن قالب را وارد کنید"
        unknownTokens(body).firstOrNull()?.let { return "متغیر ناشناخته: $it" }
        if (templates.any { it.id != id && key(it.title) == key(title) }) return "قالبی با این عنوان وجود دارد"
        return null
    }

    fun addTemplate(title: String, body: String, categoryId: String): String? {
        validateTemplate(null, title, body)?.let { return it }
        templates.add(0, SmsTemplate(nid("t"), title.trim(), body.trim(), categoryId))
        return null
    }

    fun updateTemplate(id: String, title: String, body: String, categoryId: String): String? {
        val old = templates.firstOrNull { it.id == id } ?: return "قالب پیدا نشد"
        validateTemplate(id, title, body)?.let { return it }
        templates[templates.indexOf(old)] = old.copy(title = title.trim(), body = body.trim(), categoryId = categoryId)
        return null
    }

    fun deleteTemplate(id: String): String? {
        val t = templates.firstOrNull { it.id == id } ?: return "قالب پیدا نشد"
        if (t.builtin) return "قالب‌های پیش‌فرض قابل حذف نیستند"
        templates.remove(t)
        return null
    }

    /* ═════════ Posters ═════════ */

    private fun optDate(s: String): Pair<LocalDate?, Boolean> {
        if (s.isBlank()) return null to true
        val d = Jalali.parse(s)
        return d to (d != null)
    }

    fun savePoster(id: String?, f: PosterForm, publish: Boolean): String? {
        val headline = f.headline.trim()
        if (headline.isEmpty()) return "عنوان پوستر را وارد کنید"
        if (headline.length > 60) return "عنوان حداکثر ۶۰ نویسه باشد"
        val (s, sOk) = optDate(f.startText)
        if (!sOk) return "تاریخ شروع نامعتبر است (مثال: ۱۴۰۵/۰۹/۱۵)"
        val (e, eOk) = optDate(f.endText)
        if (!eOk) return "تاریخ پایان نامعتبر است (مثال: ۱۴۰۵/۰۹/۳۰)"
        if (s != null && e != null && e.isBefore(s)) return "تاریخ پایان باید بعد از شروع باشد"
        if (publish && f.cta.isBlank()) return "برای انتشار، متن دکمه‌ی فراخوان را وارد کنید"
        if (publish && e != null && e.isBefore(LocalDate.now())) return "تاریخ پایان گذشته است"
        val old = posters.firstOrNull { it.id == id }
        if (id != null && old == null) return "پوستر پیدا نشد"
        val status = when {
            publish -> PosterStatus.LIVE
            old != null -> old.status
            else -> PosterStatus.DRAFT
        }
        val p = Poster(
            old?.id ?: nid("p"), headline, f.subtitle.trim(), f.details.trim(), f.cta.trim(),
            f.style, f.courseId, status, s, e, old?.views ?: 0,
        )
        if (old == null) posters.add(0, p) else posters[posters.indexOf(old)] = p
        sec.record(AuditCategory.COMMS, if (old == null) "ساخت پوستر" else "ویرایش پوستر", headline)
        return null
    }

    fun setPosterStatus(id: String, status: PosterStatus): String? {
        val old = posters.firstOrNull { it.id == id } ?: return "پوستر پیدا نشد"
        if (status == PosterStatus.LIVE) {
            if (old.cta.isBlank()) return "برای انتشار، متن دکمه‌ی فراخوان لازم است"
            if (old.end != null && old.end.isBefore(LocalDate.now())) return "تاریخ پایان گذشته است؛ پوستر را ویرایش کنید"
        }
        posters[posters.indexOf(old)] = old.copy(status = status, updatedAt = LocalDateTime.now())
        sec.record(AuditCategory.COMMS, "تغییر وضعیت پوستر ← ${status.label}", old.headline)
        return null
    }

    fun deletePoster(id: String) {
        val p = posters.firstOrNull { it.id == id } ?: return
        posters.remove(p)
        sec.record(AuditCategory.COMMS, "حذف پوستر", p.headline, Tone.Caution)
    }

    /** متن پیشنهادی پوستر از روی دوره */
    fun posterFill(courseId: String): Pair<String, String>? {
        val c = school.course(courseId) ?: return null
        val teacher = school.user(c.teacherId)?.name ?: ""
        val left = (c.capacity - c.studentIds.size).coerceAtLeast(0)
        val sub = "${c.days.joinToString(" و ") { WEEK[it] }} · ${c.slot.format()}"
        val det = "$teacher · ${c.room}" + if (left > 0) " · ${left.fa()} صندلی خالی" else " · ظرفیت تکمیل"
        return sub to det
    }

    /* ═════════ Notices ═════════ */

    fun audienceCount(roles: Set<String>) = school.users.count { u -> roles.isEmpty() || u.roles.any { it in roles } }

    fun saveNotice(id: String?, f: NoticeForm, publish: Boolean): String? {
        val title = f.title.trim()
        if (title.isEmpty()) return "عنوان اطلاعیه را وارد کنید"
        if (f.body.trim().isEmpty()) return "متن اطلاعیه را وارد کنید"
        val (exp, ok) = optDate(f.expiryText)
        if (!ok) return "تاریخ انقضا نامعتبر است (مثال: ۱۴۰۵/۰۹/۳۰)"
        if (exp != null && exp.isBefore(LocalDate.now())) return "تاریخ انقضا نباید گذشته باشد"
        val old = notices.firstOrNull { it.id == id }
        if (id != null && old == null) return "اطلاعیه پیدا نشد"
        val wasPublished = old?.status == NoticeStatus.PUBLISHED
        val status = when {
            publish -> NoticeStatus.PUBLISHED
            old != null -> old.status
            else -> NoticeStatus.DRAFT
        }
        val first = status == NoticeStatus.PUBLISHED && !wasPublished
        val n = Notice(
            old?.id ?: nid("n"), title, f.body.trim(), f.priority, f.roles, f.pinned, status,
            if (first) LocalDateTime.now() else old?.publishedAt, exp,
            if (first) 0 else old?.readBy ?: 0,
            if (first || old == null) audienceCount(f.roles) else audienceCount(f.roles).coerceAtLeast(old.readBy),
        )
        if (old == null) notices.add(0, n) else notices[notices.indexOf(old)] = n
        sec.record(AuditCategory.COMMS, if (publish && first) "انتشار اطلاعیه" else if (old == null) "ساخت اطلاعیه" else "ویرایش اطلاعیه", title)
        return null
    }

    fun setNoticeStatus(id: String, status: NoticeStatus) {
        val old = notices.firstOrNull { it.id == id } ?: return
        val first = status == NoticeStatus.PUBLISHED && old.publishedAt == null
        notices[notices.indexOf(old)] = old.copy(
            status = status,
            publishedAt = if (status == NoticeStatus.PUBLISHED && old.status != NoticeStatus.PUBLISHED) LocalDateTime.now() else old.publishedAt,
            readBy = if (first) 0 else old.readBy,
            audienceSize = if (first) audienceCount(old.roles) else old.audienceSize,
            updatedAt = LocalDateTime.now(),
        )
        sec.record(AuditCategory.COMMS, "تغییر وضعیت اطلاعیه ← ${status.label}", old.title)
    }

    fun toggleNoticePin(id: String) {
        val old = notices.firstOrNull { it.id == id } ?: return
        notices[notices.indexOf(old)] = old.copy(pinned = !old.pinned)
    }

    fun deleteNotice(id: String) {
        val n = notices.firstOrNull { it.id == id } ?: return
        notices.remove(n)
        sec.record(AuditCategory.COMMS, "حذف اطلاعیه", n.title, Tone.Caution)
    }

    /* ═════════ Chat monitoring ═════════ */

    fun nameOf(id: String) = school.user(id)?.name ?: id

    fun roleOf(id: String) = school.user(id)?.roles?.firstOrNull()?.let { roleLabel(it) } ?: ""

    fun titleOf(t: ChatThread): String = when (t.kind) {
        ThreadKind.COURSE -> school.course(t.courseId)?.title ?: "گروه دوره"
        ThreadKind.DIRECT -> t.memberIds.joinToString(" و ") { nameOf(it) }
    }

    fun flagsOf(m: ChatMessage): List<String> {
        val text = normalizeFa(m.text)
        return blockedWords.filter { text.contains(normalizeFa(it)) }
    }

    fun flaggedCount(t: ChatThread) = t.messages.count { !it.hidden && flagsOf(it).isNotEmpty() }

    fun needsReview(t: ChatThread) = !t.reviewed && flaggedCount(t) > 0

    private fun updateThread(id: String, f: (ChatThread) -> ChatThread) {
        val i = threads.indexOfFirst { it.id == id }
        if (i >= 0) threads[i] = f(threads[i])
    }

    /** ارسال پیام در گفتگو (کارکنان). پیام حاوی واژه‌ی ممنوع رد می‌شود؛ گفتگوی دونفره خودکار ساخته می‌شود. */
    fun send(threadId: String, senderId: String, text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return "متن پیام خالی است"
        if (t.length > 1000) return "پیام بیش از ۱۰۰۰ نویسه است"
        val th = threads.firstOrNull { it.id == threadId } ?: return "گفتگو پیدا نشد"
        if (senderId !in th.memberIds) return "شما عضو این گفتگو نیستید"
        if (th.muted) return "این گفتگو بی‌صدا شده است"
        val tmp = ChatMessage("tmp", senderId, t, LocalDateTime.now())
        if (flagsOf(tmp).isNotEmpty()) return "پیام شامل واژه‌ی ممنوع است"
        updateThread(threadId) { it.copy(messages = it.messages + ChatMessage(nid("m"), senderId, t, LocalDateTime.now())) }
        return null
    }

    /** گفتگوی خصوصی موجود یا جدید بین دو کاربر؛ شناسه‌ی گفتگو */
    fun directWith(a: String, b: String): String {
        threads.firstOrNull { it.kind == ThreadKind.DIRECT && it.memberIds.toSet() == setOf(a, b) }?.let { return it.id }
        val id = nid("t")
        threads.add(ChatThread(id, ThreadKind.DIRECT, listOf(a, b), null, emptyList()))
        return id
    }

    /** گروه گفتگوی دوره؛ اگر نبود ساخته می‌شود (استاد + دانشجویان) */
    fun courseThread(courseId: String): String? {
        threads.firstOrNull { it.kind == ThreadKind.COURSE && it.courseId == courseId }?.let { return it.id }
        val c = school.course(courseId) ?: return null
        val id = nid("t")
        threads.add(ChatThread(id, ThreadKind.COURSE, (listOf(c.teacherId) + c.studentIds).distinct(), courseId, emptyList()))
        return id
    }

    /** مشاهده‌ی گفتگو حساس است؛ هر بار باز شدن (یک‌بار در هر نشست) در گزارش تغییرات ثبت می‌شود */
    fun logView(t: ChatThread) {
        if (viewed.add(t.id)) sec.record(AuditCategory.COMMS, "مشاهده‌ی گفتگو", titleOf(t), Tone.Caution)
    }

    fun markReviewed(id: String, reviewed: Boolean) {
        val t = threads.firstOrNull { it.id == id } ?: return
        updateThread(id) { it.copy(reviewed = reviewed) }
        sec.record(AuditCategory.COMMS, if (reviewed) "بازبینی گفتگو" else "بازگرداندن به صف بازبینی", titleOf(t))
    }

    fun toggleMute(id: String) {
        val t = threads.firstOrNull { it.id == id } ?: return
        updateThread(id) { it.copy(muted = !it.muted) }
        sec.record(AuditCategory.COMMS, if (t.muted) "فعال‌سازی گفتگو" else "بی‌صدا کردن گفتگو", titleOf(t), Tone.Caution)
    }

    fun toggleHidden(threadId: String, messageId: String) {
        val t = threads.firstOrNull { it.id == threadId } ?: return
        val m = t.messages.firstOrNull { it.id == messageId } ?: return
        updateThread(threadId) { th -> th.copy(messages = th.messages.map { if (it.id == messageId) it.copy(hidden = !it.hidden) else it }) }
        sec.record(
            AuditCategory.COMMS, if (m.hidden) "نمایش دوباره‌ی پیام" else "پنهان کردن پیام",
            "${nameOf(m.senderId)} · ${titleOf(t)}", Tone.Caution,
        )
    }

    fun warnSender(threadId: String, messageId: String) {
        val t = threads.firstOrNull { it.id == threadId } ?: return
        val m = t.messages.firstOrNull { it.id == messageId } ?: return
        val name = nameOf(m.senderId)
        school.updateUser(m.senderId) { it.log("هشدار رفتار در گفتگو (${titleOf(t)}) • هم‌اکنون") }
        sec.record(AuditCategory.COMMS, "هشدار به کاربر درباره‌ی گفتگو", name, Tone.Caution)
    }

    fun addBlockedWord(w: String): String? {
        val x = w.trim()
        if (x.length < 2) return "کلمه حداقل ۲ نویسه باشد"
        if (blockedWords.any { key(it) == key(x) }) return "این کلمه قبلاً اضافه شده است"
        blockedWords.add(x)
        return null
    }

    fun removeBlockedWord(w: String) { blockedWords.remove(w) }

    /* ═════════ seed ═════════ */

    private fun seed() {
        val now = LocalDateTime.now()
        val today = LocalDate.now()

        categories.addAll(
            listOf(
                SmsCategory("info", "اطلاع‌رسانی آموزشی", "یادآوری جلسه، تغییر برنامه و اخبار دوره", false, false, 200, true),
                SmsCategory("attend", "غیبت و تأخیر", "اطلاع‌رسانی به والدین", false, false, 200, true),
                SmsCategory("fin", "مالی و سررسید", "یادآوری شهریه و اقساط", true, false, 100, true),
                SmsCategory("promo", "تبلیغات و ثبت‌نام", "دوره‌های جدید و تخفیف", true, true, 100, true),
                SmsCategory("urgent", "اضطراری", "لغو کلاس، تعطیلی و رویداد فوری", false, false, 300, true),
            )
        )

        templates.addAll(
            listOf(
                SmsTemplate("t1", "یادآوری جلسه", "سلام {نام}، جلسه‌ی دوره‌ی «{دوره}» فردا برگزار می‌شود. لطفاً به‌موقع حاضر شوید.", "info", true),
                SmsTemplate("t2", "اطلاع غیبت", "{نام} گرامی، فرزند شما امروز در دوره‌ی «{دوره}» غایب بود. لطفاً علت را با آموزشگاه در میان بگذارید.", "attend", true),
                SmsTemplate("t3", "یادآوری شهریه", "{نام} گرامی، سررسید قسط شهریه‌ی دوره‌ی «{دوره}» نزدیک است. لطفاً تا {تاریخ} پرداخت کنید.", "fin", true),
                SmsTemplate("t4", "لغو کلاس", "اطلاعیه‌ی فوری: جلسه‌ی امروز دوره‌ی «{دوره}» لغو شد. زمان جبرانی متعاقباً اعلام می‌شود.", "urgent", true),
                SmsTemplate("t5", "ثبت‌نام دوره‌ی جدید", "ثبت‌نام دوره‌ی «{دوره}» در {آموزشگاه} آغاز شد. ظرفیت محدود است.", "promo", true),
            )
        )

        fun sent(title: String, cat: String, body: String, a: Audience, minAgo: Long): SmsBatch {
            val at = now.minusMinutes(minAgo)
            val base = SmsBatch(nid("b"), title, cat, body, audienceLabel(a), a, at, BatchStatus.PENDING, 0)
            return deliver(base).copy(createdAt = at, decidedAt = at)
        }

        val student = setOf("student")
        val parent = setOf("parent")
        val tpl = { id: String -> templates.first { it.id == id }.body }

        val pendingAud = Audience(roles = parent)
        batches.addAll(
            listOf(
                SmsBatch(
                    nid("b"), "یادآوری قسط ماه آذر", "fin", tpl("t3"), audienceLabel(pendingAud), pendingAud,
                    now.minusMinutes(185), BatchStatus.PENDING, resolve(pendingAud).sendable.size,
                ),
                sent("یادآوری جلسه‌ی المپیاد فیزیک", "info", tpl("t1"), Audience(roles = student, courseIds = setOf("c2")), 40),
                sent("اطلاع غیبت ریاضی پیشرفته", "attend", tpl("t2"), Audience(roles = parent, courseIds = setOf("c1")), 60 * 26),
                sent("ثبت‌نام رباتیک مقدماتی", "promo", tpl("t5"), Audience(roles = student + parent), 60 * 24 * 3),
                sent("برنامه‌ی ترم جدید", "info", "سلام {نام}، برنامه‌ی ترم جدید در بخش اطلاعیه‌های برنامه قرار گرفت. {آموزشگاه}", Audience(roles = student), 60 * 24 * 5),
                SmsBatch(
                    nid("b"), "تخفیف ویژه‌ی پایان ترم", "promo", "تخفیف ۳۰٪ ثبت‌نام زودهنگام! {آموزشگاه}", audienceLabel(Audience(roles = parent)), Audience(roles = parent),
                    now.minusMinutes(60L * 24 * 2), BatchStatus.REJECTED, 2, note = "درصد تخفیف هنوز نهایی نشده است", decidedAt = now.minusMinutes(60L * 24 * 2 - 30),
                ),
            )
        )

        posters.addAll(
            listOf(
                Poster("p1", "ثبت‌نام رباتیک مقدماتی", "یکشنبه‌ها · ۱۰:۰۰ – ۱۲:۰۰", "کارگاه رباتیک · مهندس نیلوفر راد", "ثبت‌نام در دفتر آموزشگاه",
                    PosterStyle.BLUE, "c4", PosterStatus.LIVE, null, today.plusDays(30), 214),
                Poster("p2", "هفته‌ی المپیاد فیزیک", "امتیاز ×۲ برای همه‌ی جلسه‌ها", "المپیاد فیزیک · دکتر آرش منصوری", "حضور فعال، امتیاز بیشتر",
                    PosterStyle.INK, "c2", PosterStatus.LIVE, today.minusDays(2), today.plusDays(5), 96),
                Poster("p3", "کارگاه پایتون برای نوجوانان", "از صفر تا اولین پروژه", "آزمایشگاه ۱", "",
                    PosterStyle.PAPER, "c3", PosterStatus.DRAFT, null, null, 0),
                Poster("p4", "جشن پایان ترم", "با همه‌ی دانشجویان و والدین", "سالن همایش", "رزرو صندلی",
                    PosterStyle.BLUE, null, PosterStatus.ARCHIVED, today.minusDays(80), today.minusDays(60), 388),
            )
        )

        val all = school.users.size
        notices.addAll(
            listOf(
                Notice("n1", "تغییر ساعت کلاس‌های پنجشنبه", "به‌دلیل برگزاری آزمون ورودی، کلاس‌های پنجشنبه یک ساعت زودتر شروع می‌شود.",
                    NoticePriority.URGENT, emptySet(), true, NoticeStatus.PUBLISHED, now.minusHours(6), today.plusDays(7), (all * 0.66).toInt(), all),
                Notice("n2", "مهلت ثبت‌نام ترم جدید", "ثبت‌نام ترم جدید تا پایان ماه ادامه دارد. تخفیف خانوادگی برای ثبت‌نام هم‌زمان دو فرزند اعمال می‌شود.",
                    NoticePriority.IMPORTANT, setOf("student", "parent"), false, NoticeStatus.PUBLISHED, now.minusDays(2), today.plusDays(25), 4, 6),
                Notice("n3", "قوانین جدید حضور و غیاب", "از ترم آینده، تأخیر بیش از ۱۰ دقیقه غیبت محسوب می‌شود.",
                    NoticePriority.NORMAL, setOf("student", "parent", "teacher"), false, NoticeStatus.DRAFT, null, null, 0, 0),
                Notice("n4", "تعطیلی روز طبیعت", "آموزشگاه در این روز تعطیل است.",
                    NoticePriority.NORMAL, emptySet(), false, NoticeStatus.ARCHIVED, now.minusDays(40), today.minusDays(30), all, all),
            )
        )

        blockedWords.addAll(listOf("احمق", "خفه شو", "تقلب", "شماره کارت", "تلگرام"))

        fun m(id: String, who: String, min: Long, text: String, hidden: Boolean = false) =
            ChatMessage(id, who, text, now.minusMinutes(min), hidden)

        threads.addAll(
            listOf(
                ChatThread("th1", ThreadKind.DIRECT, listOf("u1", "u7"), null, listOf(
                    m("m1", "u1", 190, "سلام استاد، تمرین فصل ۳ را تا کی می‌شود تحویل داد؟"),
                    m("m2", "u7", 175, "سلام، تا پنجشنبه مهلت دارید."),
                    m("m3", "u1", 170, "ممنون از شما"),
                )),
                ChatThread("th2", ThreadKind.DIRECT, listOf("u3", "u4"), null, listOf(
                    m("m4", "u3", 95, "چرا تمرین را نفرستادی؟ احمق نباش دیگر"),
                    m("m5", "u4", 90, "به تو ربطی ندارد"),
                    m("m6", "u3", 88, "حتماً از روی دست بقیه تقلب کردی، بگو"),
                )),
                ChatThread("th3", ThreadKind.COURSE, listOf("u1", "u2", "u9"), "c2", listOf(
                    m("m7", "u9", 300, "جلسه‌ی بعد آزمون کوتاه داریم."),
                    m("m8", "u2", 280, "استاد، ضریب هفته‌ی المپیاد را توضیح می‌دهید؟"),
                    m("m9", "u1", 25, "کسی شماره کارت دفتر را دارد؟ می‌خواهم شهریه را کارت‌به‌کارت کنم"),
                )),
                ChatThread("th4", ThreadKind.DIRECT, listOf("u5", "u8"), null, listOf(
                    m("m10", "u5", 1500, "سلام خانم راد، تمرین پایتون سارا ثبت شده؟"),
                    m("m11", "u8", 1480, "سلام، بله دیروز تحویل داده شد."),
                )),
                ChatThread("th5", ThreadKind.COURSE, listOf("u2", "u3", "u4", "u8"), "c3", listOf(
                    m("m12", "u4", 2900, "گروه تلگرام برای تمرین‌ها بسازیم؟"),
                    m("m13", "u8", 2880, "لطفاً هماهنگی‌ها فقط همین‌جا انجام شود."),
                ), reviewed = true),
            )
        )
        updateThread("th5") { t -> t.copy(messages = t.messages.map { if (it.id == "m12") it.copy(hidden = true) else it }) }
    }
}

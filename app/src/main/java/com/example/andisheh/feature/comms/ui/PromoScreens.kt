package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.Notice
import com.example.andisheh.feature.comms.model.NoticeForm
import com.example.andisheh.feature.comms.model.NoticePriority
import com.example.andisheh.feature.comms.model.NoticeStatus
import com.example.andisheh.feature.comms.model.Poster
import com.example.andisheh.feature.comms.model.PosterForm
import com.example.andisheh.feature.comms.model.PosterStatus
import com.example.andisheh.feature.comms.model.PosterStyle
import com.example.andisheh.feature.comms.model.cmPct
import com.example.andisheh.feature.security.model.fmtWhen
import com.example.andisheh.feature.settings.model.SettingsStore
import java.time.LocalDate
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwSpace
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Posters & Notices ═════════════════════════
 * m.posters / m.posterEdit : فهرست پوسترهای تبلیغ + ساخت و ویرایش
 * m.notice                 : ساخت و مدیریت اطلاعیه
 */

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

/* ═════════════════════════ پوستر ═════════════════════════ */

/** پیش‌نمایش زنده‌ی پوستر؛ هم در فهرست و هم در ویرایشگر استفاده می‌شود */
@Composable
private fun PosterArt(
    headline: String,
    subtitle: String,
    details: String,
    cta: String,
    style: PosterStyle,
    school: String,
    modifier: Modifier = Modifier,
) {
    val bg = when (style) { PosterStyle.BLUE -> Sw.Accent; PosterStyle.INK -> Sw.Hero; PosterStyle.PAPER -> Sw.Paper }
    val fg = when (style) { PosterStyle.PAPER -> Sw.Ink; PosterStyle.BLUE -> Sw.OnAccent; else -> Color.White }
    val sub = if (style == PosterStyle.PAPER) Sw.InkMuted else fg.copy(alpha = 0.82f)
    val ctaBg = when (style) { PosterStyle.BLUE -> Sw.OnAccent; PosterStyle.INK -> Sw.Accent; PosterStyle.PAPER -> Sw.Accent }
    val ctaFg = if (style == PosterStyle.INK || style == PosterStyle.PAPER) Sw.OnAccent else Sw.Accent

    Column(
        modifier.fillMaxWidth().clip(SwShape).swBg(bg).border(1.dp, if (style == PosterStyle.PAPER) Sw.Hairline else bg, SwShape).padding(SwSpace.Inset),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).swBg(if (style == PosterStyle.BLUE) Sw.OnAccent else Sw.Accent))
            SwText(school, SwType.Label, sub, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).swBg(fg))
        SwText(headline.ifBlank { "عنوان پوستر" }, SwType.Display, fg, maxLines = 3)
        if (subtitle.isNotBlank()) SwText(subtitle, SwType.Title, sub)
        if (details.isNotBlank()) SwText(details, SwType.Small, sub)
        if (cta.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Box(Modifier.swBg(ctaBg).padding(horizontal = 12.dp, vertical = 8.dp)) { SwText(cta, SwType.Label, ctaFg) }
        }
    }
}

@Composable
internal fun PostersScreen(
    store: SchoolStore,
    comms: CommsStore,
    settings: SettingsStore,
    startCreate: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val toast = LocalToast.current
    val today = remember { LocalDate.now() }
    var filter by remember { mutableStateOf(0) }
    var creating by remember(startCreate) { mutableStateOf(startCreate) }
    var editing by remember { mutableStateOf<Poster?>(null) }
    var deleting by remember { mutableStateOf<Poster?>(null) }

    val list = comms.posters.filter {
        when (filter) {
            1 -> it.showing(today)
            2 -> it.status == PosterStatus.DRAFT
            3 -> it.status == PosterStatus.ARCHIVED
            else -> true
        }
    }
    val school = settings.prefs.schoolName

    Column(modifier.fillMaxSize()) {
        SwHeader("ارتباطات", "پوسترهای تبلیغ")
        Box(Modifier.weight(1f)) {
            CmList {
                item {
                    SwStatRow(
                        listOf(
                            comms.posters.size.fa() to "کل پوسترها",
                            comms.posters.count { it.showing(today) }.fa() to "در حال نمایش",
                            comms.posters.count { it.status == PosterStatus.DRAFT }.fa() to "پیش‌نویس",
                        )
                    )
                }
                item { SwButton("ساخت پوستر جدید", { creating = true }, Modifier.fillMaxWidth()) }
                item { SwSegmented(listOf("همه", "در حال نمایش", "پیش‌نویس", "بایگانی"), filter) { filter = it } }
                if (list.isEmpty()) item { SwEmpty("پوستری نیست", "برای این فیلتر پوستری پیدا نشد.") }
                items(list, key = { it.id }) { p ->
                    val (label, tone) = p.stateLabel(today)
                    val course = store.course(p.courseId)
                    SwCard {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            PosterArt(p.headline, p.subtitle, p.details, p.cta, p.style, school)
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    SwStatus(label, tone)
                                    SwText("${p.views.fa()} بازدید", SwType.Label, Sw.InkMuted)
                                }
                                val range = buildString {
                                    if (p.start != null) append("از ${Jalali.format(p.start)} ")
                                    if (p.end != null) append("تا ${Jalali.format(p.end)}")
                                }
                                if (range.isNotBlank() || course != null) SwText(
                                    listOfNotNull(range.trim().ifEmpty { null }, course?.let { "دوره: ${it.title}" }).joinToString(" · "),
                                    SwType.Label, Sw.InkMuted,
                                )
                                SwTagRow {
                                    SwButton("ویرایش", { editing = p }, kind = BtnKind.Secondary)
                                    when (p.status) {
                                        PosterStatus.LIVE -> SwButton("لغو انتشار", { toast(comms.setPosterStatus(p.id, PosterStatus.DRAFT) ?: "پوستر به پیش‌نویس برگشت") }, kind = BtnKind.Secondary)
                                        PosterStatus.DRAFT -> SwButton("انتشار", { toast(comms.setPosterStatus(p.id, PosterStatus.LIVE) ?: "پوستر منتشر شد") })
                                        PosterStatus.ARCHIVED -> SwButton("بازگردانی", { toast(comms.setPosterStatus(p.id, PosterStatus.DRAFT) ?: "پوستر به پیش‌نویس برگشت") }, kind = BtnKind.Secondary)
                                    }
                                    if (p.status != PosterStatus.ARCHIVED) SwButton("بایگانی", { toast(comms.setPosterStatus(p.id, PosterStatus.ARCHIVED) ?: "پوستر بایگانی شد") }, kind = BtnKind.Text)
                                    SwButton("حذف", { deleting = p }, kind = BtnKind.Text)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) PosterDialog(store, comms, settings, null) { creating = false }
    editing?.let { p -> PosterDialog(store, comms, settings, p) { editing = null } }
    deleting?.let { p ->
        CmConfirm("حذف پوستر", "پوستر «${p.headline}» حذف شود؟", "حذف", { deleting = null }) {
            comms.deletePoster(p.id)
            toast("پوستر حذف شد")
        }
    }
}

@Composable
private fun PosterDialog(store: SchoolStore, comms: CommsStore, settings: SettingsStore, existing: Poster?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var headline by remember { mutableStateOf(existing?.headline ?: "") }
    var subtitle by remember { mutableStateOf(existing?.subtitle ?: "") }
    var details by remember { mutableStateOf(existing?.details ?: "") }
    var cta by remember { mutableStateOf(existing?.cta ?: "") }
    var style by remember { mutableStateOf(existing?.style ?: PosterStyle.BLUE) }
    var courseId by remember { mutableStateOf(existing?.courseId) }
    var start by remember { mutableStateOf(existing?.start?.let { Jalali.format(it) } ?: "") }
    var end by remember { mutableStateOf(existing?.end?.let { Jalali.format(it) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    fun form() = PosterForm(headline, subtitle, details, cta, style, courseId, start, end)
    fun save(publish: Boolean) {
        val err = comms.savePoster(existing?.id, form(), publish)
        if (err != null) error = err
        else {
            toast(if (publish) "پوستر ذخیره و منتشر شد" else "پوستر ذخیره شد")
            onDismiss()
        }
    }

    SwDialog(if (existing == null) "ساخت پوستر" else "ویرایش پوستر", onDismiss, subtitle = existing?.headline) {
        PosterArt(headline, subtitle, details, cta, style, settings.prefs.schoolName)
        SwField("عنوان اصلی", headline, { headline = it; error = null }, placeholder = "مثلاً ثبت‌نام رباتیک مقدماتی", helper = "حداکثر ۶۰ نویسه")
        SwField("زیرعنوان", subtitle, { subtitle = it }, placeholder = "زمان یا شعار کوتاه")
        SwField("جزئیات", details, { details = it }, placeholder = "مدرس، مکان، ظرفیت", singleLine = false)
        SwField("متن دکمه‌ی فراخوان", cta, { cta = it; error = null }, placeholder = "مثلاً ثبت‌نام در دفتر آموزشگاه")
        SwText("سبک", SwType.Label, Sw.InkMuted)
        SwTagRow { PosterStyle.entries.forEach { s -> SwTag(s.label, selected = style == s) { style = s } } }
        SwText("دوره‌ی مرتبط", SwType.Label, Sw.InkMuted)
        SwTagRow {
            SwTag("بدون دوره", selected = courseId == null) { courseId = null }
            store.courses.forEach { c -> SwTag(c.title, selected = courseId == c.id) { courseId = c.id } }
        }
        courseId?.let { cid ->
            SwButton(
                "پر کردن زیرعنوان و جزئیات از دوره",
                { comms.posterFill(cid)?.let { (s, d) -> subtitle = s; details = d } },
                Modifier.fillMaxWidth(), BtnKind.Secondary,
            )
        }
        CmJalaliField("شروع نمایش", start, optional = true) { start = it; error = null }
        CmJalaliField("پایان نمایش", end, optional = true) { end = it; error = null }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ذخیره", { save(false) }, Modifier.weight(1f), BtnKind.Secondary)
        }
        SwButton("ذخیره و انتشار", { save(true) }, Modifier.fillMaxWidth())
    }
}

/* ═════════════════════════ اطلاعیه ═════════════════════════ */

private fun noticeAudience(roles: Set<String>) =
    if (roles.isEmpty()) "همه‌ی کاربران" else RBAC_ROLES.filter { it.id in roles }.joinToString("، ") { it.label }

@Composable
internal fun NoticesScreen(comms: CommsStore, modifier: Modifier = Modifier) {
    val toast = LocalToast.current
    val today = remember { LocalDate.now() }
    var filter by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Notice?>(null) }
    var deleting by remember { mutableStateOf<Notice?>(null) }

    val active = comms.notices.filter { it.active(today) }
    val avgRead = if (active.isEmpty()) null else active.map { it.readRatio }.average().toFloat()
    val list = comms.notices.filter {
        when (filter) {
            0 -> it.active(today)
            1 -> it.status == NoticeStatus.DRAFT
            2 -> it.status == NoticeStatus.ARCHIVED || (it.status == NoticeStatus.PUBLISHED && !it.active(today))
            else -> true
        }
    }.sortedWith(
        compareByDescending<Notice> { it.pinned }.thenByDescending { it.priority.ordinal }.thenByDescending { it.updatedAt }
    )

    Column(modifier.fillMaxSize()) {
        SwHeader("ارتباطات", "اطلاعیه‌ها")
        Box(Modifier.weight(1f)) {
            CmList {
                item {
                    SwStatRow(
                        listOf(
                            active.size.fa() to "اطلاعیه‌ی فعال",
                            comms.notices.count { it.status == NoticeStatus.DRAFT }.fa() to "پیش‌نویس",
                            (avgRead?.let { cmPct(it) } ?: "—") to "میانگین مطالعه",
                        )
                    )
                }
                item { SwButton("اطلاعیه‌ی جدید", { creating = true }, Modifier.fillMaxWidth()) }
                item { SwSegmented(listOf("فعال", "پیش‌نویس", "بایگانی", "همه"), filter) { filter = it } }
                if (list.isEmpty()) item { SwEmpty("اطلاعیه‌ای نیست", "برای این فیلتر اطلاعیه‌ای پیدا نشد.") }
                items(list, key = { it.id }) { n ->
                    val expired = n.status == NoticeStatus.PUBLISHED && !n.active(today)
                    SwCard(selected = n.pinned && n.active(today)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SwStatus(n.priority.label, n.priority.tone)
                                    SwText(n.title, SwType.Title)
                                }
                                if (n.pinned) SwTag("سنجاق‌شده", selected = true)
                            }
                            SwText(n.body, SwType.Small, Sw.InkMuted, maxLines = 3)
                            SwText(
                                listOfNotNull(
                                    "مخاطب: ${noticeAudience(n.roles)}",
                                    n.publishedAt?.let { "انتشار: ${fmtWhen(it)}" },
                                    n.expiresOn?.let { "انقضا: ${Jalali.format(it)}" },
                                ).joinToString(" · "),
                                SwType.Label, Sw.InkMuted,
                            )
                            if (n.status == NoticeStatus.PUBLISHED) SwProgressRow(
                                "مطالعه", "${n.readBy.fa()} از ${n.audienceSize.fa()}", n.readRatio,
                                if (expired) Sw.InkMuted else Sw.Accent,
                            ) else SwStatus(n.status.label, n.status.tone)
                            if (expired) SwStatus("مهلت نمایش تمام شده", Tone.Caution)
                            SwTagRow {
                                SwButton("ویرایش", { editing = n }, kind = BtnKind.Secondary)
                                when (n.status) {
                                    NoticeStatus.DRAFT -> SwButton("انتشار", { comms.setNoticeStatus(n.id, NoticeStatus.PUBLISHED); toast("اطلاعیه منتشر شد") })
                                    NoticeStatus.PUBLISHED -> SwButton("بایگانی", { comms.setNoticeStatus(n.id, NoticeStatus.ARCHIVED); toast("اطلاعیه بایگانی شد") }, kind = BtnKind.Secondary)
                                    NoticeStatus.ARCHIVED -> SwButton("بازگردانی", { comms.setNoticeStatus(n.id, NoticeStatus.DRAFT); toast("اطلاعیه به پیش‌نویس برگشت") }, kind = BtnKind.Secondary)
                                }
                                if (n.status == NoticeStatus.PUBLISHED) SwButton(if (n.pinned) "برداشتن سنجاق" else "سنجاق", { comms.toggleNoticePin(n.id) }, kind = BtnKind.Text)
                                SwButton("حذف", { deleting = n }, kind = BtnKind.Text)
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) NoticeDialog(comms, null) { creating = false }
    editing?.let { n -> NoticeDialog(comms, n) { editing = null } }
    deleting?.let { n ->
        CmConfirm("حذف اطلاعیه", "اطلاعیه‌ی «${n.title}» حذف شود؟", "حذف", { deleting = null }) {
            comms.deleteNotice(n.id)
            toast("اطلاعیه حذف شد")
        }
    }
}

@Composable
private fun NoticeDialog(comms: CommsStore, existing: Notice?, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var body by remember { mutableStateOf(existing?.body ?: "") }
    var priority by remember { mutableStateOf(existing?.priority ?: NoticePriority.NORMAL) }
    var roles by remember { mutableStateOf(existing?.roles ?: emptySet()) }
    var pinned by remember { mutableStateOf(existing?.pinned ?: false) }
    var expiry by remember { mutableStateOf(existing?.expiresOn?.let { Jalali.format(it) } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    fun save(publish: Boolean) {
        val err = comms.saveNotice(existing?.id, NoticeForm(title, body, priority, roles, pinned, expiry), publish)
        if (err != null) error = err
        else {
            toast(if (publish) "اطلاعیه ذخیره و منتشر شد" else "اطلاعیه ذخیره شد")
            onDismiss()
        }
    }

    SwDialog(if (existing == null) "اطلاعیه‌ی جدید" else "ویرایش اطلاعیه", onDismiss, subtitle = existing?.title) {
        SwField("عنوان", title, { title = it; error = null }, placeholder = "مثلاً تغییر ساعت کلاس‌ها")
        SwField("متن اطلاعیه", body, { body = it; error = null }, singleLine = false, placeholder = "متن کامل اطلاعیه")
        SwText("اولویت", SwType.Label, Sw.InkMuted)
        SwTagRow { NoticePriority.entries.forEach { p -> SwTag(p.label, selected = priority == p) { priority = p } } }
        SwText("مخاطبان", SwType.Label, Sw.InkMuted)
        SwTagRow { RBAC_ROLES.forEach { r -> SwTag(r.label, selected = r.id in roles) { roles = roles.toggle(r.id) } } }
        SwText(
            if (roles.isEmpty()) "برای همه‌ی کاربران (${comms.audienceCount(roles).fa()} نفر)"
            else "${comms.audienceCount(roles).fa()} نفر · ${noticeAudience(roles)}",
            SwType.Label, Sw.InkMuted,
        )
        CmJalaliField("تاریخ انقضا", expiry, optional = true) { expiry = it; error = null }
        SwCheckRow("سنجاق در بالای فهرست", pinned) { pinned = it }
        error?.let { SwText(it, SwType.Label, Sw.Negative) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ذخیره", { save(false) }, Modifier.weight(1f), BtnKind.Secondary)
        }
        SwButton("ذخیره و انتشار", { save(true) }, Modifier.fillMaxWidth())
    }
}

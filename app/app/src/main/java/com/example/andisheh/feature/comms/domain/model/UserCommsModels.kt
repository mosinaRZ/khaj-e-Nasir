package com.example.andisheh.feature.comms.domain.model

import com.example.andisheh.core.common.Severity
import java.time.LocalDate
import java.time.LocalDateTime

/* ارتباطات سمت کاربر (spec §۴.۵ و §۵.۷): چت ساده، اطلاعیه‌ی یک‌طرفه، اعلان درون‌برنامه‌ای و پوستر تبلیغ */

/** کسی که کاربر اجازه‌ی شروع گفت‌وگو با او را دارد (فقط استاد و مدیر — spec §۵.۷) */
internal data class Contact(
    val id: String,
    val name: String,
    val roleLabel: String,
    val courseTitles: List<String>,
)

internal enum class ThreadKind(val label: String) { DIRECT("خصوصی"), COURSE("گروه دوره") }

internal data class ThreadSummary(
    val id: String,
    val kind: ThreadKind,
    val title: String,               // نام مخاطب یا عنوان دوره
    val subtitle: String,            // نقش مخاطب یا «گروه دوره»
    val lastText: String?,
    val lastAt: LocalDateTime?,
    val unread: Int,
    val muted: Boolean,
)

internal data class ChatBubble(
    val id: String,
    val threadId: String,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val onBehalfOf: String?,         // والد از طرف فرزند پیام می‌دهد؛ فرستنده مشخص است (spec §۴.۵)
    val text: String,
    val at: LocalDateTime,
    val mine: Boolean,
)

internal enum class AnnouncementPriority(val label: String, val severity: Severity) {
    NORMAL("عادی", Severity.NEUTRAL), IMPORTANT("مهم", Severity.CAUTION), URGENT("فوری", Severity.NEGATIVE)
}

internal data class AnnouncementItem(
    val id: String,
    val title: String,
    val body: String,
    val priority: AnnouncementPriority,
    val pinned: Boolean,
    val publishedAt: LocalDateTime?,
    val expiresOn: LocalDate?,
    val read: Boolean,
)

internal enum class NotificationKind(val label: String) {
    SESSION("جلسه"), EXAM("آزمون"), ASSIGNMENT("تکلیف"), GRADE("نمره"), SCORE("امتیاز"),
    FINANCE("مالی"), ANNOUNCEMENT("اطلاعیه"), SYSTEM("سیستم")
}

/** مقصد ناوبری یک اعلان */
internal enum class LinkTarget { CLASS, EXAM, ASSIGNMENTS, GRADES, SCORES, FINANCE, ANNOUNCEMENT, RECORDINGS, ATTENDANCE, CHAT }

internal data class DeepLink(val target: LinkTarget, val id: String? = null)

internal data class InAppNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val at: LocalDateTime,
    val read: Boolean,
    val link: DeepLink?,
)

internal enum class PosterTone { BLUE, INK, PAPER }

/** پوستر تبلیغ دوره در صفحه‌ی اصلی؛ بدون ثبت‌نام آنلاین، فقط «تماس با آموزشگاه» (spec §۵.۹) */
internal data class AdPoster(
    val id: String,
    val headline: String,
    val subtitle: String,
    val details: String,
    val cta: String,
    val tone: PosterTone,
    val phone: String,
)

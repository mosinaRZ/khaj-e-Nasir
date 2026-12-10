package com.example.andisheh.feature.inbox.model

import androidx.compose.runtime.mutableStateListOf
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffCtx
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.model.SchoolStore
import java.time.LocalDateTime

/** اعلان درون‌برنامه‌ای. [needs] = مجوزی که کاربر باید داشته باشد تا اعلان را ببیند (null = همه) */
internal data class InboxItem(
    val id: String,
    val title: String,
    val body: String,
    val at: LocalDateTime,
    val tone: Tone,
    val needs: String? = null,
    val route: StaffRoute? = null,
    val read: Boolean = false,
)

/** صندوق اعلان‌ها (نمونه)؛ با اتصال بک‌اند از /v1/me/notifications می‌آید */
internal class InboxStore(@Suppress("unused") private val school: SchoolStore) {
    val items = mutableStateListOf<InboxItem>()

    init {
        val now = LocalDateTime.now()
        items.addAll(
            listOf(
                InboxItem("n1", "ثبت حضور و غیاب جلسه‌ی دیروز", "یک جلسه هنوز حضور و غیاب ندارد؛ قبل از پایان روز ثبت کنید.", now.minusHours(3), Tone.Caution, Perm.ATTENDANCE_RECORD, StaffRoute(Routes.ATTENDANCE)),
                InboxItem("n2", "رسید حقوق ماه جاری آماده است", "پس از تأیید نهایی رییس، رسید در بخش «رسید حقوق» قابل مشاهده است.", now.minusHours(9), Tone.Positive, Perm.PAYROLL_PAYSLIPS_VIEW, StaffRoute(Routes.PAYSLIPS)),
                InboxItem("n3", "درخواست تعلیق جلسه", "استاد درخواست تعلیق یک جلسه را ثبت کرده است.", now.minusHours(5), Tone.Caution, Perm.SESSIONS_SUSPEND, StaffRoute(Routes.SESSIONS, tab = "requests")),
                InboxItem("n4", "گزارش هفتگی مالی", "مانده‌ی اقساط معوق این هفته در داشبورد مالی به‌روز شد.", now.minusDays(1), Tone.Accent, Perm.FINANCE_DASHBOARD, StaffRoute(Routes.FINANCE)),
                InboxItem("n5", "کاربر جدید ثبت شد", "یک دانشجوی جدید ثبت‌نام شد و منتظر فعال‌سازی است.", now.minusDays(1).minusHours(2), Tone.Accent, Perm.USERS_VIEW, StaffRoute(Routes.USERS)),
                InboxItem("n6", "اطلاعیه‌ی آموزشگاه", "کلاس‌های روز تعطیل رسمی طبق تقویم، تعلیق می‌شوند؛ جبرانی را از بخش جلسه‌ها بسازید.", now.minusDays(2), Tone.Neutral),
                InboxItem("n7", "ورود از دستگاه جدید", "ورود جدیدی به حساب شما ثبت شد. اگر شما نبودید، رمز را تغییر دهید.", now.minusDays(3), Tone.Negative, null, StaffRoute(Routes.ACCOUNT)),
            )
        )
    }

    fun mine(ctx: StaffCtx): List<InboxItem> =
        items.filter { it.needs == null || ctx.policy.has(it.needs) }.sortedByDescending { it.at }

    fun unreadCount(ctx: StaffCtx): Int = mine(ctx).count { !it.read }

    fun markRead(id: String) {
        val i = items.indexOfFirst { it.id == id }
        if (i >= 0 && !items[i].read) items[i] = items[i].copy(read = true)
    }

    fun markAllRead(ctx: StaffCtx) {
        mine(ctx).forEach { markRead(it.id) }
    }
}

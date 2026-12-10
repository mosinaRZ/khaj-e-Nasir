package com.example.andisheh.feature.finance.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.groupedFa
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.common.rials
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCountUp
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwKeyValue
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwProgress
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.dialPhone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.tone
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.finance.domain.model.FeePlan
import com.example.andisheh.feature.finance.domain.model.Installment
import com.example.andisheh.feature.finance.domain.model.PaymentRecord
import com.example.andisheh.feature.finance.ui.state.FinanceState
import com.example.andisheh.feature.finance.ui.viewmodel.FinanceViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** مالی من (دانشجو/والد): فقط مشاهده؛ بدون درگاه پرداخت (spec §۵.۱۰) */
@Composable
internal fun FinanceScreen(onBack: () -> Unit) {
    val vm = appViewModel { c -> FinanceViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    SwScreen("مالی من", kicker = state.studentName.ifBlank { "شهریه و اقساط" }, onBack = onBack) {
        when {
            state.isLoading -> SwSkeletonList(rows = 3)
            state.plans.isEmpty() -> Column(Modifier.padding(16.dp)) {
                SwEmpty("سابقه‌ی مالی وجود ندارد", "برای این دانشجو هنوز شهریه‌ای تعریف نشده است.")
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = SwListPad,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero") { SwEnter(0) { FinanceHero(state) } }
                val ov = state.overview
                if (ov != null && ov.overdueCount > 0) {
                    item(key = "overdue") {
                        SwEnter(1) {
                            SwBanner(
                                "${ov.overdueCount.fa()} قسط سررسیدگذشته به مبلغ ${ov.overdueRials.rials()} — لطفاً در آموزشگاه پرداخت کنید.",
                                tone = Tone.Negative,
                            )
                        }
                    }
                }
                if (ov?.nextDue != null) {
                    item(key = "next") { SwEnter(2) { NextDueCard(ov.nextDue, ov.nextDueCourse.orEmpty(), state.today) } }
                }
                item(key = "seg") {
                    SwSegmented(listOf("اقساط", "پرداخت‌ها"), tab) { tab = it }
                }
                if (tab == 0) {
                    items(state.plans, key = { "plan-${it.courseId}" }) { plan -> PlanCard(plan, state.today) }
                } else if (state.payments.isEmpty()) {
                    item(key = "no-pay") { SwEmpty("پرداختی ثبت نشده", "پرداخت‌های ثبت‌شده در این‌جا نمایش داده می‌شود.") }
                } else {
                    items(state.payments, key = { it.id }) { p -> PaymentRow(p) }
                }
                item(key = "note") {
                    SwCard(tint = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SwText("پرداخت آنلاین وجود ندارد", SwType.Title)
                            SwText(
                                "پرداخت حضوری در آموزشگاه انجام و توسط مسئول مالی ثبت می‌شود؛ در این‌جا فقط می‌توانید وضعیت را ببینید.",
                                SwType.Small, Sw.InkMuted,
                            )
                            SwButton("تماس با آموزشگاه", { dialPhone(context, state.schoolPhone) }, kind = BtnKind.Secondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceHero(state: FinanceState) {
    val ov = state.overview ?: return
    val ratio = if (ov.netRials == 0L) 1f else (ov.paidRials.toFloat() / ov.netRials).coerceIn(0f, 1f)
    SwInkCard {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SwText("مانده‌ی کل شهریه", SwType.Label, Color.White.copy(alpha = 0.7f))
                SwCountUp(
                    value = ov.remainingRials.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    style = SwType.Display,
                    color = Color.White,
                    format = { v -> v.toLong().groupedFa() },
                )
                SwText("ریال", SwType.Label, Color.White.copy(alpha = 0.7f))
                Box(Modifier.padding(top = 6.dp))
                SwText("پرداخت‌شده: ${ov.paidRials.rials()}", SwType.Small, Color.White)
                SwText("کل پس از تخفیف: ${ov.netRials.rials()}", SwType.Small, Color.White.copy(alpha = 0.7f))
            }
            SwRing(ratio, size = 84.dp, stroke = 8.dp, color = Sw.Accent, track = Color.White.copy(alpha = 0.18f)) {
                SwText(percentFa(ratio), SwType.Title, Color.White, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NextDueCard(inst: Installment, course: String, today: LocalDate) {
    val days = ChronoUnit.DAYS.between(today, inst.dueDate).toInt()
    SwCard(selected = days <= 7) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText("سررسید بعدی", SwType.Label, Sw.InkMuted)
                SwText("قسط ${inst.number.fa()} · $course", SwType.Title, maxLines = 2)
                SwText("${JalaliCalendar.long(inst.dueDate)} — ${inst.remainingRials.rials()}", SwType.Small, Sw.InkMuted)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SwText(if (days <= 0) "امروز" else days.fa(), SwType.Display, if (days <= 7) Sw.Caution else Sw.Ink, maxLines = 1)
                if (days > 0) SwText("روز مانده", SwType.Label, Sw.InkMuted)
            }
        }
    }
}

@Composable
private fun PlanCard(plan: FeePlan, today: LocalDate) {
    SwCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(plan.courseTitle, SwType.Heading)
            SwKeyValue("شهریه", plan.totalRials.rials())
            if (plan.discountRials > 0L) SwKeyValue("تخفیف (خانوادگی)", "−${plan.discountRials.rials()}", valueColor = Sw.Positive)
            SwKeyValue("پرداخت‌شده", plan.paidRials.rials(), valueColor = Sw.Positive)
            SwKeyValue("مانده", plan.remainingRials.rials(), valueColor = if (plan.remainingRials > 0L) Sw.Ink else Sw.Positive)
            SwProgress(plan.paidRatio, color = if (plan.remainingRials == 0L) Sw.Positive else Sw.Accent)
        }
        SwDivider()
        plan.installments.forEachIndexed { i, inst ->
            if (i > 0) SwDivider()
            val st = inst.stateAt(today)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText("قسط ${inst.number.fa()} · ${JalaliCalendar.long(inst.dueDate)}", SwType.Small)
                    SwText(
                        if (inst.paidRials > 0L && inst.remainingRials > 0L) "پرداخت: ${inst.paidRials.groupedFa()} از ${inst.amountRials.groupedFa()}"
                        else inst.amountRials.rials(),
                        SwType.Label, Sw.InkMuted,
                    )
                }
                SwStatus(st.label, st.severity.tone())
            }
        }
    }
}

@Composable
private fun PaymentRow(p: PaymentRecord) {
    SwCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText(p.amountRials.rials(), SwType.Title)
                SwText(p.method.label, SwType.Label, Sw.Accent)
            }
            SwText(p.note, SwType.Small, Sw.InkMuted)
            SwDivider()
            SwKeyValue("شماره‌ی رسید", p.receiptNo)
            SwKeyValue("تاریخ", JalaliCalendar.long(p.paidAt.toLocalDate()))
            SwKeyValue("ثبت‌کننده", p.recordedBy)
        }
    }
}

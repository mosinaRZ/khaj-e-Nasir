package com.example.andisheh.feature.education.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.hmFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.model.JalaliCalendar
import com.example.andisheh.feature.education.ui.viewmodel.ClassDetailViewModel

/** پیش‌ورود کلاس آنلاین: اعلان واضح ضبط (spec §۵.۶). اتصال LiveKit در فاز ۲ است. */
@Composable
internal fun LiveJoinScreen(courseId: String, sessionId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "class-$courseId") { c -> ClassDetailViewModel(c, courseId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val info = state.info
    val session = info?.sessions?.firstOrNull { it.id == sessionId }
    val haptic = rememberHaptic()
    var ack by rememberSaveable { mutableStateOf(false) }
    var mic by rememberSaveable { mutableStateOf(false) }
    var cam by rememberSaveable { mutableStateOf(false) }
    var joined by rememberSaveable { mutableStateOf(false) }

    SwScreen(title = "ورود به کلاس آنلاین", kicker = info?.title, onBack = onBack) {
        when {
            state.isLoading -> SwSkeletonList()
            info == null || session == null ->
                Box(Modifier.padding(16.dp)) { SwEmpty("جلسه پیدا نشد", "ممکن است جلسه تغییر کرده باشد.") }
            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SwText("جلسه‌ی ${session.number.fa()} · ${JalaliCalendar.weekdayShort(session.date)} · ${hmFa(session.start)}", SwType.Title)
                SwBanner(
                    "این جلسه به‌صورت خودکار ضبط می‌شود. هر چیزی که در لحظه دیده و شنیده شود (صدا، تصویر و اشتراک صفحه) در ضبط هست. ضبط تا یک هفته پس از آخرین جلسه‌ی دوره برای اعضای دوره قابل مشاهده و دانلود است.",
                    tone = Tone.Negative,
                )
                SwCheckRow("از ضبط جلسه آگاهم و می‌پذیرم", ack, { ack = it })
                SwSectionTitle("پیش از ورود")
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwCheckRow("میکروفن روشن باشد (اختیاری)", mic, { mic = it })
                        SwCheckRow("دوربین روشن باشد (اختیاری)", cam, { cam = it })
                        SwText("در اغلب کلاس‌ها فقط استاد صحبت می‌کند؛ میکروفن و دوربین دانشجو دلخواه یا با اجازه‌ی استاد است.", SwType.Label, Sw.InkMuted)
                    }
                }
                SwText("ورود فقط با توکن صادرشده توسط سرور ممکن است و در صورت بن‌شدن از جلسه، اتصال فوراً قطع می‌شود.", SwType.Label, Sw.InkMuted)
                SwButton("ورود", { haptic(); joined = true }, Modifier.fillMaxWidth(), enabled = ack && !joined)
                if (joined) {
                    SwCard(tint = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwText("اتصال به LiveKit در فاز ۲ فعال می‌شود", SwType.Title)
                            SwText("در این نسخه‌ی نمایشی فقط مسیر ورود و پذیرش ضبط آماده است؛ اتصال واقعی تصویر و صدا هنوز وجود ندارد.", SwType.Small, Sw.InkMuted)
                        }
                    }
                }
            }
        }
    }
}

package com.example.andisheh.feature.auth.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.AppConfig
import com.example.andisheh.core.common.maskPhone
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwCodeField
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwListRow
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.feature.auth.domain.usecase.passwordStrength
import com.example.andisheh.feature.auth.ui.state.AuthState
import com.example.andisheh.feature.auth.ui.state.AuthStep
import com.example.andisheh.feature.auth.ui.viewmodel.AuthViewModel
import com.example.andisheh.core.designsystem.swBg

/** جریان ورود تمام‌صفحه (قبل از ورود هیچ نوار ناوبری نیست) */
@Composable
internal fun AuthFlow() {
    val vm = appViewModel { c -> AuthViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(enabled = state.step != AuthStep.CREDENTIALS) { vm.back() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Brand()
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 6 } + fadeOut())
                },
                label = "auth-step",
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        AuthStep.CREDENTIALS -> Credentials(state, vm)
                        AuthStep.OTP -> Otp(state, vm)
                        AuthStep.DEVICE_LIMIT -> DeviceLimit(state, vm)
                        AuthStep.SET_PASSWORD -> SetPassword(state, vm)
                        AuthStep.CONSENT -> Consent(state, vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun Brand() {
    SwEnter(0) {
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).swBg(Sw.Accent))
                SwText("آموزشگاه هوشمند خواجه نصیر", SwType.Label, Sw.InkMuted)
            }
            SwText("خواجه نصیر من", SwType.Display)
            SwText("برنامه‌ی کلاس‌ها، حضور و غیاب، نمره‌ها و پیام‌ها — همه یک‌جا.", SwType.Body, Sw.InkMuted)
        }
    }
}

@Composable
private fun ErrorLine(error: String?) {
    if (error != null) SwBanner(error, tone = Tone.Negative)
}

@Composable
private fun Credentials(state: AuthState, vm: AuthViewModel) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    SwSegmented(listOf("ورود با گذرواژه", "ورود با کد پیامکی"), mode) { mode = it }
    SwField("شماره‌ی همراه", phone, { phone = it }, placeholder = "۰۹۱۲۳۴۵۶۷۸۹", keyboard = KeyboardType.Phone, mono = true)
    if (mode == 0) {
        SwField("گذرواژه", password, { password = it }, mono = true, keyboard = KeyboardType.Password)
    }
    ErrorLine(state.error)
    SwButton(
        if (mode == 0) "ورود" else "ارسال کد", { if (mode == 0) vm.loginWithPassword(phone, password) else vm.loginWithOtp(phone) },
        Modifier.fillMaxWidth(), enabled = !state.busy,
    )
    SwText("حساب‌ها را آموزشگاه می‌سازد؛ ثبت‌نام عمومی وجود ندارد. اگر حساب شما فعال نشده، با «ورود با کد پیامکی» فعال‌سازی را شروع کنید.", SwType.Small, Sw.InkMuted)

    if (AppConfig.DEMO_MODE) {
        SwCard(tint = true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwText("حساب‌های آزمایشی (فقط نسخه‌ی نمایشی)", SwType.Label, Sw.Accent)
                SwTagRow {
                    SwTag("دانشجو و مبصر · کیانوش", onClick = { phone = "09128412201"; password = "demo1234"; mode = 0 })
                    SwTag("والد و پشتیبان · مریم (۲ فرزند)", onClick = { phone = "09123456789"; password = "demo1234"; mode = 0 })
                    SwTag("رییس", onClick = { phone = "09120000000"; password = "owner1234"; mode = 0 })
                    SwTag("مدیر · علیرضا", onClick = { phone = "09121230010"; password = "demo1234"; mode = 0 })
                    SwTag("استاد · سهراب", onClick = { phone = "09121094451"; password = "demo1234"; mode = 0 })
                    SwTag("استاد و پشتیبان · نیلوفر", onClick = { phone = "09126673310"; password = "demo1234"; mode = 0 })
                    SwTag("حسابدار · زهرا", onClick = { phone = "09121230011"; password = "demo1234"; mode = 0 })
                    SwTag("منشی · مهسا", onClick = { phone = "09121230012"; password = "demo1234"; mode = 0 })
                    SwTag("فعال‌نشده · پریا", onClick = { phone = "09361129045"; mode = 1 })
                }
                SwText("گذرواژه‌ی نمایشی: demo1234 — کد پیامکی نمایشی: ${AppConfig.DEMO_OTP.toFa()}", SwType.Label, Sw.InkMuted)
            }
        }
    }
}

@Composable
private fun Otp(state: AuthState, vm: AuthViewModel) {
    var code by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(code) { if (code.length == 5) vm.submitOtp(code) }

    SwText("کد تأیید", SwType.Heading)
    SwText("کد ۵رقمی به شماره‌ی ${maskPhone(state.phone)} پیامک شد.", SwType.Body, Sw.InkMuted)
    SwCodeField(code, 5, { code = it }, Modifier.focusRequester(focus), error = state.error != null)
    if (state.demoHint != null) SwBanner("نسخه‌ی نمایشی — کد: ${state.demoHint.toFa()}", tone = Tone.Accent)
    ErrorLine(state.error)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SwButton("تأیید", { vm.submitOtp(code) }, enabled = code.length == 5 && !state.busy)
        SwButton(
            if (state.resendIn > 0) "ارسال دوباره (${state.resendIn.fa()})" else "ارسال دوباره",
            { vm.resend() }, kind = BtnKind.Secondary, enabled = state.resendIn == 0,
        )
        SwButton("بازگشت", { vm.back() }, kind = BtnKind.Text)
    }
}

@Composable
private fun DeviceLimit(state: AuthState, vm: AuthViewModel) {
    SwText("سقف دستگاه‌ها پر است", SwType.Heading)
    SwText("هر حساب حداکثر ${AppConfig.MAX_DEVICES.fa()} دستگاه هم‌زمان دارد. یکی را برای خروج انتخاب کنید؛ سپس با کد پیامکی تأیید می‌کنید.", SwType.Body, Sw.InkMuted)
    ErrorLine(state.error)
    state.devices.forEach { d ->
        SwCard(onClick = { vm.pickDeviceToRemove(d.id) }) {
            SwListRow(d.name, subtitle = "آخرین ورود: ${d.lastSeen}")
        }
    }
    SwButton("انصراف", { vm.back() }, kind = BtnKind.Text)
}

@Composable
private fun SetPassword(state: AuthState, vm: AuthViewModel) {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    SwText("گذرواژه‌ی خود را تعیین کنید", SwType.Heading)
    SwText("حداقل ۸ نویسه شامل حرف و رقم. این تنها اطلاعاتی است که خودتان می‌توانید تغییر دهید.", SwType.Body, Sw.InkMuted)
    SwField("گذرواژه", p1, { p1 = it }, mono = true, keyboard = KeyboardType.Password)
    StrengthBar(passwordStrength(p1))
    SwField("تکرار گذرواژه", p2, { p2 = it }, mono = true, keyboard = KeyboardType.Password)
    ErrorLine(state.error)
    SwButton("ثبت و ادامه", { vm.setPassword(p1, p2) }, Modifier.fillMaxWidth(), enabled = !state.busy)
}

@Composable
internal fun StrengthBar(level: Int) {
    val labels = listOf("خیلی ضعیف", "ضعیف", "متوسط", "خوب", "قوی")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(4) { i -> Box(Modifier.weight(1f).height(4.dp).swBg(if (i < level) (if (level >= 3) Sw.Positive else Sw.Caution) else Sw.Hairline)) }
        SwText(labels[level.coerceIn(0, 4)], SwType.Label, Sw.InkMuted)
    }
}

@Composable
private fun Consent(state: AuthState, vm: AuthViewModel) {
    var ok by remember { mutableStateOf(false) }
    SwText("رضایت‌نامه‌ی ضبط کلاس‌ها", SwType.Heading)
    SwCard(tint = true) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText("• کلاس‌های آنلاین به‌صورت خودکار ضبط می‌شوند؛ هر چه دیده و شنیده شود (صدا، تصویر، اشتراک صفحه) در ضبط هست.", SwType.Body)
            SwText("• هنگام ورود به هر جلسه اعلان واضح ضبط نمایش داده می‌شود.", SwType.Body)
            SwText("• ضبط‌ها فقط برای اعضای همان دوره قابل مشاهده و دانلودند و ۷ روز پس از آخرین جلسه‌ی دوره پاک می‌شوند.", SwType.Body)
            SwText("• شماره‌ی ملی و تاریخ تولد فقط نزد آموزشگاه نگهداری می‌شود و برای دیگران ماسک است.", SwType.Body)
        }
    }
    SwCheckRow("می‌پذیرم (و در صورت والد بودن، از طرف فرزندم می‌پذیرم)", ok, { ok = it })
    SwButton("ورود به برنامه", { vm.acceptConsent() }, Modifier.fillMaxWidth(), enabled = ok)
}

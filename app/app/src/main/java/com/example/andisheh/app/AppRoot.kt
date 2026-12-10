package com.example.andisheh.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.andisheh.app.di.LocalAppContainer
import com.example.andisheh.core.access.Routes
import com.example.andisheh.core.access.StaffAccounts
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.common.AppConfig
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.feature.account.domain.model.AppSession
import com.example.andisheh.feature.account.domain.model.SessionKind
import com.example.andisheh.feature.account.ui.ChildPickerScreen
import com.example.andisheh.feature.appupdate.ui.UpdateRequiredScreen
import com.example.andisheh.feature.auth.ui.AuthFlow
import com.example.andisheh.feature.finance.ui.StaffFinanceScreen
import com.example.andisheh.feature.payroll.ui.PayrollScreen
import com.example.andisheh.feature.payroll.ui.PayslipsScreen
import com.example.andisheh.feature.shell.StaffShell
import com.example.andisheh.navigation.ComingSoon
import com.example.andisheh.navigation.HomeShell
import com.example.andisheh.navigation.UserApp
import com.example.andisheh.core.designsystem.SwSpace

/**
 * ریشه‌ی تصمیم‌گیری (به ترتیب اولویت):
 * ۱) به‌روزرسانی اجباری ← ۲) نشست/ورود ← ۳) انتخاب فرزند ← ۴) پنل مناسب نقش.
 * «ورود به‌جای کاربر» (رییس) نشست فقط‌خواندنی می‌سازد و با پایان، به پنل مدیریت برمی‌گردد.
 */
@Composable
internal fun AppRoot(vm: AppViewModel) {
    val container = LocalAppContainer.current
    val session by container.account.session.collectAsStateWithLifecycle()
    val pending by container.account.pendingPick.collectAsStateWithLifecycle()

    val config = container.appConfig.current()
    if (config.minVersionCode > AppConfig.VERSION_CODE) {
        UpdateRequiredScreen(config)
        return
    }

    // اتصال impersonation مدیر امنیت ↔ نشست حساب
    val who = vm.security.impersonating
    LaunchedEffect(who) {
        if (who != null) {
            val family = who.roles.any { it == "student" || it == "parent" }
            container.account.enterImpersonation(
                AppSession(
                    userId = who.id, name = who.name, phone = who.phone,
                    kind = if (family) SessionKind.FAMILY else SessionKind.STAFF,
                    roles = who.roles, impersonated = true,
                ),
            )
        } else if (container.account.session.value?.impersonated == true) {
            container.account.exitImpersonation()
        }
    }

    val s = session
    val options = pending
    when {
        s == null -> AuthFlow()
        options != null -> ChildPickerScreen(options) { container.account.pick(it) }
        s.kind == SessionKind.OWNER -> OwnerPanel(vm) { container.auth.signOut() }
        s.kind == SessionKind.FAMILY -> UserApp(
            impersonatedName = if (s.impersonated) s.name else null,
            onEndImpersonation = { vm.security.endImpersonation() },
            switchPanel = container.account.otherPanel()?.let { "رفتن به پنل کارکنان / مبصر" to { container.account.switchPanel() } },
        )
        else -> StaffPanel(vm, s)
    }
}

/**
 * پنل رییس: همان HomeShell (کاربران، آموزش، ارتباطات، گزارش و تنظیمات، دسترسی و امنیت) و
 * گروه «مالی و حقوق» که با صفحه‌های مالی/حقوق پوسته‌ی کارکنان و مجوز کامل رییس پر می‌شود.
 */
@Composable
private fun OwnerPanel(vm: AppViewModel, onLogout: () -> Unit) {
    val owner = remember { StaffAccounts.forOwner() }
    DisposableEffect(owner) {
        vm.access.signIn(owner)
        onDispose { vm.access.signOut() }
    }
    HomeShell(
        store = vm.school, sec = vm.security, settings = vm.settings, comms = vm.comms,
        settingsContent = {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { com.example.andisheh.feature.settings.ui.SettingsScreen(vm.school, vm.settings) }
                Box(Modifier.fillMaxWidth().padding(start = SwSpace.Screen, end = SwSpace.Screen, bottom = SwSpace.NavHeight + SwSpace.Section + SwSpace.Gap, top = SwSpace.Tight)) {
                    SwButton("خروج از حساب", onLogout, Modifier.fillMaxWidth(), BtnKind.Danger)
                }
            }
        },
        financeContent = { f ->
            if (vm.access.account == null) {
                ComingSoon(f.title)
            } else {
                val env = vm.staffEnv()
                when (f.id) {
                    "f.dash" -> StaffFinanceScreen(env, StaffRoute(Routes.FINANCE, tab = "dash"))
                    "f.tuition" -> StaffFinanceScreen(env, StaffRoute(Routes.FINANCE, tab = "fees"))
                    "f.payments" -> StaffFinanceScreen(env, StaffRoute(Routes.FINANCE, tab = "inst"))
                    "f.expenses" -> StaffFinanceScreen(env, StaffRoute(Routes.FINANCE, tab = "exp"))
                    "f.dues" -> StaffFinanceScreen(env, StaffRoute(Routes.FINANCE, tab = "overdue"))
                    "f.contracts" -> PayrollScreen(env, StaffRoute(Routes.PAYROLL, tab = "contracts"))
                    "f.months", "f.monthDetail" -> PayrollScreen(env, StaffRoute(Routes.PAYROLL))
                    "f.slip" -> PayslipsScreen(env, StaffRoute(Routes.PAYSLIPS))
                    else -> ComingSoon(f.title)
                }
            }
        },
    )
}

/**
 * پنل کارکنان (مدیر، استاد، مبصر، حسابدار، منشی، پشتیبان): صفحه‌ها فقط از مجوزهای همان فرد ساخته می‌شود.
 * ورود به‌جای کارمند (impersonation) بنر قرمز دارد؛ توجه: در این نسخه‌ی نمونه نوشتن در استورها مسدود نمی‌شود.
 */
@Composable
private fun StaffPanel(vm: AppViewModel, s: AppSession) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val account = remember(s.userId, s.roles) { StaffAccounts.forUser(vm.school, s.userId) }
    if (account == null) {
        StaffPlaceholder(s.name) { container.auth.signOut() }
        return
    }
    DisposableEffect(account) {
        vm.access.signIn(account)
        onDispose { vm.access.signOut() }
    }
    if (vm.access.account?.id != account.id) return   // یک فریم تا اتمام signIn
    StaffShell(
        env = vm.staffEnv(),
        onLogout = { container.auth.signOut() },
        switchPanel = container.account.otherPanel()?.let { "رفتن به پنل والد / دانشجو" to { container.account.switchPanel() } },
        changePassword = { old, new, done ->
            scope.launch {
                val r = container.auth.changePassword(s.userId, old, new)
                done((r as? Outcome.Fail)?.message)
            }
        },
        impersonatedName = if (s.impersonated) s.name else null,
        onEndImpersonation = { vm.security.endImpersonation() },
    )
}

/** حسابی که هیچ نقش کارمندی با مجوز ندارد (مثلاً نقش بدون مجوز تعریف‌شده) */
@Composable
private fun StaffPlaceholder(name: String, onLogout: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(SwSpace.Section),
        verticalArrangement = Arrangement.spacedBy(SwSpace.Gap, Alignment.CenterVertically),
    ) {
        SwText("سلام، $name", SwType.Display)
        SwText("برای این حساب هنوز مجوزی تعریف نشده است؛ با رییس آموزشگاه تماس بگیرید.", SwType.Body, Sw.InkMuted)
        SwButton("خروج از حساب", onLogout, kind = BtnKind.Secondary)
    }
}

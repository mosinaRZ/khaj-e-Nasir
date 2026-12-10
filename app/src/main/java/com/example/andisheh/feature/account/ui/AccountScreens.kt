package com.example.andisheh.feature.account.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.LocalAppContainer
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.AppConfig
import com.example.andisheh.core.common.maskNationalId
import com.example.andisheh.core.common.maskPhone
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwAvatar
import com.example.andisheh.core.designsystem.SwBanner
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwKeyValue
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwListRow
import com.example.andisheh.core.designsystem.SwPress
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwTopBar
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.rememberHaptic
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.feature.account.domain.model.ContextOption
import com.example.andisheh.feature.account.ui.viewmodel.AccountViewModel
import com.example.andisheh.feature.auth.domain.usecase.passwordStrength
import com.example.andisheh.feature.auth.ui.StrengthBar
import com.example.andisheh.core.designsystem.SwAppearanceSection

/** انتخاب فرزند؛ در هر بار باز شدن اپ برای والد با چند فرزند (spec §۵.۱) */
@Composable
internal fun ChildPickerScreen(options: List<ContextOption>, onPick: (String) -> Unit) {
    val haptic = rememberHaptic()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwEnter(0) {
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwText("امروز برای کدام فرزند؟", SwType.Display)
                    SwText("داشبورد، برنامه، نمره‌ها و مالی همان فرزند نمایش داده می‌شود. هر وقت خواستید از صفحه‌ی خانه عوضش کنید.", SwType.Body, Sw.InkMuted)
                }
            }
            options.forEachIndexed { i, o ->
                SwEnter(i + 1) {
                    SwPress({ haptic(); onPick(o.studentId) }) {
                        SwCard {
                            SwListRow(
                                o.name,
                                subtitle = (if (o.isSelf) "خودتان · " else "") + "${o.courseCount.fa()} دوره",
                                meta = if (!o.hasOwnPhone) "پروفایل بدون ورود — فقط از حساب شما دیده می‌شود" else null,
                                leading = { SwAvatar(o.name, size = 48.dp, accent = !o.isSelf) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** تب «بیشتر»: حساب، میان‌برها و خروج */
@Composable
internal fun MoreScreen(
    onOpenProfile: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenGrades: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenScores: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenRecordings: () -> Unit,
    modifier: Modifier = Modifier,
    switchPanel: Pair<String, () -> Unit>? = null,
) {
    val vm = appViewModel { c -> AccountViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        SwTopBar("بیشتر", kicker = "حساب و امکانات")
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = SwTabListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SwEnter(0) {
                    SwCard(onClick = onOpenProfile) {
                        SwListRow(
                            state.profile.name.ifBlank { "…" },
                            subtitle = state.profile.roles,
                            meta = if (state.viaParent) "در حال مشاهده‌ی ${state.studentName}" else null,
                            leading = { SwAvatar(state.profile.name.ifBlank { "؟" }, size = 52.dp) },
                        )
                    }
                }
            }
            if (state.canSwitch) item {
                SwButton("تغییر فرزند (اکنون: ${state.studentName})", { vm.switchChild() }, Modifier.fillMaxWidth(), BtnKind.Secondary)
            }
            if (switchPanel != null) item {
                SwButton(switchPanel.first, switchPanel.second, Modifier.fillMaxWidth(), BtnKind.Secondary)
            }
            item { SwSectionTitle("تحصیلی") }
            item {
                SwCard {
                    Column {
                        SwListRow("کارنامه", subtitle = "حضور، نمره، امتیاز و رتبه", onClick = onOpenReport)
                        SwDivider()
                        SwListRow("حضور و غیاب", subtitle = "تاریخچه و اطلاع غیبت", onClick = onOpenAttendance)
                        SwDivider()
                        SwListRow("تکلیف و نمرات", onClick = onOpenGrades)
                        SwDivider()
                        SwListRow("آزمون‌ها", subtitle = "برنامه و یادآوری‌ها", onClick = onOpenExams)
                        SwDivider()
                        SwListRow("امتیاز و لیدربورد", onClick = onOpenScores)
                        SwDivider()
                        SwListRow("ضبط کلاس‌ها", onClick = onOpenRecordings)
                    }
                }
            }
            item { SwSectionTitle("مالی و حساب") }
            item {
                SwCard {
                    Column {
                        SwListRow("مالی من", subtitle = "شهریه، اقساط و رسیدها", onClick = onOpenFinance)
                        SwDivider()
                        SwListRow("دستگاه‌های حساب", subtitle = "${state.devices.size.fa()} از ${AppConfig.MAX_DEVICES.fa()} دستگاه", onClick = onOpenDevices)
                        SwDivider()
                        SwListRow("مشخصات و گذرواژه", onClick = onOpenProfile)
                    }
                }
            }
            item { SwSectionTitle("ظاهر") }
            item { SwAppearanceSection() }
            item { SwButton("خروج از حساب", { vm.logout() }, Modifier.fillMaxWidth(), BtnKind.Danger) }
            item { SwText("خواجه نصیر من · نسخه‌ی ${AppConfig.VERSION_NAME.toFa()}", SwType.Label, Sw.InkMuted) }
        }
    }
}

/** مشخصات (فقط‌خواندنی) + تغییر گذرواژه؛ تنها تغییر مجاز برای کاربر (spec §۳.۱) */
@Composable
internal fun ProfileScreen(onBack: () -> Unit) {
    val vm = appViewModel { c -> AccountViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val haptic = rememberHaptic()
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showSensitive by remember { mutableStateOf(false) }
    val p = state.profile

    SwScreen("مشخصات", kicker = "حساب", onBack = onBack) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.readOnly) SwBanner("ورود به‌جای کاربر — فقط‌خواندنی")
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwAvatar(p.name.ifBlank { "؟" }, size = 56.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(p.name, SwType.Heading)
                            SwStatus(p.status.ifBlank { "فعال" }, Tone.Positive)
                        }
                    }
                    SwDivider()
                    SwKeyValue("نقش", p.roles)
                    SwKeyValue("شماره‌ی همراه", if (showSensitive) p.phone.toFa() else maskPhone(p.phone))
                    SwKeyValue("شماره‌ی ملی", if (showSensitive) p.nationalId.toFa() else maskNationalId(p.nationalId))
                    SwKeyValue("تاریخ تولد", if (showSensitive) p.birthdate.toFa() else "••••/••/••")
                    if (p.children.isNotEmpty()) SwKeyValue("فرزندان", p.children.joinToString("، "))
                    SwButton(if (showSensitive) "پنهان کردن" else "نمایش اطلاعات", { showSensitive = !showSensitive }, kind = BtnKind.Text)
                }
            }
            SwBanner("مشخصات فقط توسط آموزشگاه قابل ویرایش است؛ برای اصلاح با دفتر تماس بگیرید.", tone = Tone.Accent)

            SwSectionTitle("تغییر گذرواژه")
            SwField("گذرواژه‌ی فعلی", old, { old = it }, mono = true, keyboard = KeyboardType.Password)
            SwField("گذرواژه‌ی جدید", new, { new = it }, mono = true, keyboard = KeyboardType.Password)
            StrengthBar(passwordStrength(new))
            SwField("تکرار گذرواژه‌ی جدید", confirm, { confirm = it }, mono = true, keyboard = KeyboardType.Password, error = error)
            SwButton("ثبت گذرواژه‌ی جدید", {
                haptic()
                vm.changePassword(old, new, confirm) { err ->
                    error = err
                    if (err == null) { toast("گذرواژه تغییر کرد"); old = ""; new = ""; confirm = "" }
                }
            }, Modifier.fillMaxWidth(), enabled = !state.readOnly && old.isNotBlank() && new.isNotBlank())
        }
    }
}

/** دستگاه‌های حساب: حداکثر ۳ دستگاه؛ خروج از یک یا همه (spec §۵.۱) */
@Composable
internal fun DevicesScreen(onBack: () -> Unit) {
    val vm = appViewModel { c -> AccountViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current

    SwScreen("دستگاه‌های حساب", kicker = "${state.devices.size.fa()} از ${AppConfig.MAX_DEVICES.fa()}", onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = SwListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SwBanner("اگر دستگاهی را نمی‌شناسید، از آن خارج شوید و گذرواژه‌ی خود را تغییر دهید.", tone = Tone.Caution) }
            items(state.devices, key = { it.id }) { d ->
                SwEnter(0) {
                    SwCard(selected = d.current) {
                        SwListRow(
                            d.name, subtitle = "آخرین ورود: ${d.lastSeen}",
                            meta = if (d.current) "این دستگاه" else null,
                            trailing = {
                                if (!d.current) SwButton("خروج", { vm.revoke(d.id) { m -> toast(m) } }, kind = BtnKind.Danger, enabled = !state.readOnly)
                            },
                            chevron = false,
                        )
                    }
                }
            }
            item { SwButton("خروج از همه‌ی دستگاه‌های دیگر", { vm.revokeOthers { m -> toast(m) } }, Modifier.fillMaxWidth(), BtnKind.Secondary, enabled = !state.readOnly) }
        }
    }
}

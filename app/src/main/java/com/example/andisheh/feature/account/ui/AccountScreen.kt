package com.example.andisheh.feature.account.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.Scope
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwStaffAvatar
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwConfirm
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwKv
import com.example.andisheh.core.designsystem.SwList
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.swBlock
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.designsystem.SwAppearanceSection

/* ═════════════════════════ حساب من ═════════════════════════
 * پروفایل «فقط‌خواندنی» (ویرایش اطلاعات هویتی با مدیر است)؛ شماره‌ی ملی و تاریخ تولد فقط با users.view_sensitive
 * کامل دیده می‌شود. «مجوزهای من» به تفکیک دامنه (آموزشگاه / دوره / خود)، دستگاه‌ها (حداکثر ۳)، تغییر رمز و خروج.
 */

private fun mask(s: String, keep: Int = 2): String =
    if (s.length <= keep * 2) "••••" else s.take(keep) + "••••••" + s.takeLast(keep)

@Composable
internal fun AccountScreen(
    env: StaffEnv,
    route: StaffRoute,
    onLogout: () -> Unit,
    /** عنوان و عمل رفتن به پنل دیگر (کاربری که هم کارمند است و هم والد/دانشجو/مبصر) */
    switchPanel: Pair<String, () -> Unit>? = null,
    /** تغییر گذرواژه‌ی واقعی (قدیمی، جدید، نتیجه: null = موفق یا پیام خطا)؛ بدون آن، حالت نمونه */
    changePassword: ((String, String, (String?) -> Unit) -> Unit)? = null,
) {
    val toast = LocalToast.current
    val me = env.me
    val user = env.school.user(me.userId)
    val sensitive = env.policy.hasWide(Perm.USERS_VIEW_SENSITIVE)
    var pwd by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        SwHeader("حساب", me.name)
        Box(Modifier.weight(1f)) {
            SwList {
                item {
                    SwCard {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SwStaffAvatar(me.name, size = 56.dp, filled = true)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SwText(me.name, SwType.Heading)
                                SwTagRow { me.roleLabels.forEach { SwTag(it, selected = true) } }
                            }
                        }
                        SwDivider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwKv("موبایل", me.phone.toFa(), mono = true)
                            SwKv("شماره‌ی ملی", user?.let { if (sensitive) it.nationalId.toFa() else mask(it.nationalId).toFa() } ?: "—", mono = true)
                            SwKv("تاریخ تولد", user?.let { if (sensitive) it.birthdate.toFa() else "••••/••/••" } ?: "—", mono = true)
                            if (!sensitive) SwText("اطلاعات حساس فقط با مجوز «${PermCatalog.label(Perm.USERS_VIEW_SENSITIVE)}» کامل دیده می‌شود.", SwType.Label, Sw.InkMuted)
                            SwText("برای تغییر اطلاعات هویتی با مدیر آموزشگاه تماس بگیرید.", SwType.Label, Sw.InkMuted)
                        }
                    }
                }
                val groups = PermCatalog.groups.map { g -> g to g.items.filter { env.policy.has(it.key) } }.filter { it.second.isNotEmpty() }
                swBlock("مجوزهای من", env.policy.grants.map { it.key }.distinct().size.fa()) {
                    SwText("O = کل آموزشگاه · C = فقط دوره‌های مشخص · S = فقط اطلاعات خود", SwType.Label, Sw.InkMuted)
                    (if (showAll) groups else groups.take(3)).forEach { (g, items) ->
                        SwCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwText(g.title, SwType.Title)
                                items.forEach { p ->
                                    val sc = env.policy.widest(p.key)
                                    val label = when (sc) {
                                        Scope.ORG -> "O"
                                        Scope.COURSE -> "C: " + env.policy.courseIds(p.key).sorted().joinToString("، ") { env.school.course(it)?.title ?: it }
                                        else -> "S"
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                        SwText(p.label, SwType.Small, modifier = Modifier.weight(1f))
                                        SwText(label, SwType.Label, Sw.Accent, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.End)
                                    }
                                }
                            }
                        }
                    }
                    if (groups.size > 3) SwButton(if (showAll) "نمایش کمتر" else "نمایش همه‌ی گروه‌ها", { showAll = !showAll }, kind = BtnKind.Secondary)
                }
                swBlock("دستگاه‌های من", "${(user?.devices?.size ?: 0).fa()} از ۳") {
                    val ds = user?.devices.orEmpty()
                    if (ds.isEmpty()) SwText("دستگاهی ثبت نشده است.", SwType.Small, Sw.InkMuted)
                    ds.forEach { d ->
                        SwCard {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    SwText(d.name, SwType.Title)
                                    SwText("آخرین فعالیت: ${d.lastSeen}", SwType.Label, Sw.InkMuted)
                                }
                                SwButton("خروج", { toast("خروج دستگاه پس از اتصال به سرور فعال می‌شود") }, kind = BtnKind.Secondary)
                            }
                        }
                    }
                    SwText("حداکثر ۳ دستگاه هم‌زمان؛ ورود از دستگاه چهارم قدیمی‌ترین نشست را بسته می‌کند.", SwType.Label, Sw.InkMuted)
                }
                swBlock("ظاهر") { SwAppearanceSection() }
                swBlock("امنیت") {
                    if (switchPanel != null) SwButton(switchPanel.first, switchPanel.second, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    SwButton("تغییر رمز عبور", { pwd = true }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
                    SwButton("خروج از حساب", { logout = true }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
                }
            }
        }
    }
    if (pwd) PasswordSheet(
        submit = { cur, new, done ->
            if (changePassword != null) changePassword(cur, new, done) else done(null)
        },
        onDone = { pwd = false; toast("رمز عبور تغییر کرد") },
        onDismiss = { pwd = false },
    )
    if (logout) SwConfirm("خروج از حساب", "از حساب «${me.name}» خارج می‌شوید.", "خروج", { logout = false }, danger = false) { logout = false; onLogout() }
}

@Composable
private fun PasswordSheet(submit: (String, String, (String?) -> Unit) -> Unit, onDone: () -> Unit, onDismiss: () -> Unit) {
    var cur by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var rep by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    fun validate(): String? = when {
        cur.isBlank() -> "رمز فعلی را وارد کنید"
        new.length < 8 -> "رمز جدید دست‌کم ۸ نویسه باشد"
        new.none { it.isDigit() } || new.none { it.isLetter() } -> "رمز جدید باید هم حرف و هم رقم داشته باشد"
        new == cur -> "رمز جدید باید با رمز فعلی فرق کند"
        new != rep -> "تکرار رمز یکسان نیست"
        else -> null
    }
    SwSheet(onDismiss) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("تغییر رمز عبور", SwType.Heading)
            SwField("رمز فعلی", cur, { cur = it; err = null }, keyboard = KeyboardType.Password, mono = true)
            SwField("رمز جدید", new, { new = it; err = null }, keyboard = KeyboardType.Password, mono = true, helper = "دست‌کم ۸ نویسه، شامل حرف و رقم")
            SwField("تکرار رمز جدید", rep, { rep = it; err = null }, keyboard = KeyboardType.Password, mono = true, error = err)
            SwButton("ثبت رمز جدید", {
                err = validate()
                if (err == null) submit(cur, new) { e -> if (e == null) onDone() else err = e }
            }, Modifier.fillMaxWidth())
        }
    }
}

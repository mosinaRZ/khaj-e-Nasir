package com.example.andisheh.feature.security.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwProgress
import com.example.andisheh.core.designsystem.SwProgressRow
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.log
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.dashboard.ui.Legend
import com.example.andisheh.feature.dashboard.ui.PairBarChart
import com.example.andisheh.feature.security.model.AuditCategory
import com.example.andisheh.feature.security.model.PermissionCatalog
import com.example.andisheh.feature.security.model.SecurityStore
import com.example.andisheh.feature.security.model.agoLabel
import com.example.andisheh.feature.security.model.fmtWhen
import androidx.compose.foundation.shape.CircleShape
import com.example.andisheh.core.designsystem.SwConfirm
import com.example.andisheh.core.designsystem.SwTabListPad
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Tabs ═════════════════════════
 * ۸ صفحه‌ی «دسترسی و امنیت» در ۷ تب:
 *  a.dash → dash | a.roles + a.roleEdit → roles (ویرایش در دیالوگ) | a.assign → assign
 *  a.logins → logins | a.sessions → sessions | a.audit → audit | a.impersonate → imp
 */

private val secTabs = listOf(
    "dash" to "داشبورد", "roles" to "نقش‌ها", "assign" to "تخصیص", "logins" to "ورودها",
    "sessions" to "نشست‌ها", "audit" to "گزارش تغییرات", "imp" to "ورود به‌جای کاربر",
)

internal fun secTabFor(featureId: String) = when (featureId) {
    "a.roles", "a.roleEdit" -> "roles"
    "a.assign" -> "assign"
    "a.logins" -> "logins"
    "a.sessions" -> "sessions"
    "a.audit" -> "audit"
    "a.impersonate" -> "imp"
    else -> "dash"
}

@Composable
internal fun AccessSecurityScreen(
    store: SchoolStore,
    sec: SecurityStore,
    startTab: String = "dash",
    modifier: Modifier = Modifier,
) {
    var tab by remember(startTab) { mutableStateOf(startTab) }
    Column(modifier.fillMaxSize()) {
        SwHeader("آموزشگاه هوشمند خواجه نصیر — فقط رییس", "دسترسی و امنیت")
        SwTabs(secTabs, tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                "dash" -> SecDash(store, sec) { tab = it }
                "roles" -> RolesTab(store, sec)
                "assign" -> AssignTab(store, sec)
                "logins" -> LoginsTab(sec)
                "sessions" -> SessionsTab(sec)
                "audit" -> AuditTab(sec)
                "imp" -> ImpersonateTab(store, sec)
            }
        }
    }
}

/* ═════════════════════════ Shared bits ═════════════════════════ */

@Composable
private fun PadList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = SwTabListPad,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    onConfirm: () -> Unit,
) {
    SwConfirm(title, message, confirm, onDismiss, danger, onConfirm)
}

/* ═════════════════════════ ۱. داشبورد امنیتی ═════════════════════════ */

@Composable
private fun SecDash(store: SchoolStore, sec: SecurityStore, goto: (String) -> Unit) {
    val toast = LocalToast.current
    val findings = sec.findings()
    val score = sec.score()
    val (levelText, levelTone) = when {
        score >= 85 -> "ایمن" to Tone.Positive
        score >= 65 -> "نیازمند توجه" to Tone.Caution
        else -> "پرخطر" to Tone.Negative
    }
    val (labels, okSeries, badSeries) = sec.dailyCounts(7)
    val locked = store.users.filter { it.status == AccountStatus.LOCKED }
    val topFailed = sec.attempts.filter { !it.result.ok }
        .groupBy { it.identity }.map { it.key to it.value.size }
        .sortedByDescending { it.second }.take(4)
    var unlockId by remember { mutableStateOf<String?>(null) }

    PadList {
        item {
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Column {
                            SwText("امتیاز امنیت", SwType.Label, Sw.InkMuted)
                            SwText(score.fa(), SwType.Display.copy(fontSize = 44.sp, lineHeight = 52.sp))
                        }
                        SwStatus(levelText, levelTone)
                    }
                    SwProgress(score / 100f, color = levelTone.color)
                    SwText("از روی ${findings.size.fa()} یافته محاسبه می‌شود؛ هر یافته مقدار مشخصی کم می‌کند.", SwType.Small, Sw.InkMuted)
                }
            }
        }
        item {
            SwCard {
                SwStatRow(listOf(
                    sec.sessions.size.fa() to "نشست فعال",
                    sec.failedSince(24).fa() to "ناموفق ۲۴ساعته",
                    locked.size.fa() to "قفل‌شده",
                    sec.sensitiveHolders().size.fa() to "مجوز حساس",
                ))
            }
        }

        item { SwSectionTitle("یافته‌های امنیتی", "${findings.size.fa()} مورد") }
        if (findings.isEmpty()) item { SwEmpty("یافته‌ای وجود ندارد", "هیچ ریسک امنیتی شناسایی نشد.") }
        else item {
            SwCard {
                findings.forEachIndexed { i, f ->
                    if (i > 0) SwDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { goto(f.tab) }.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SwStatus(f.title, f.tone)
                            SwText(f.detail, SwType.Small, Sw.InkMuted)
                        }
                        SwText("−${f.penalty.fa()}", SwType.Mono, Sw.InkMuted)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.InkMuted, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        item { SwSectionTitle("ورودها در ۷ روز اخیر", "موفق در برابر ناموفق") }
        item {
            SwCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Legend("موفق", Sw.Accent)
                        Legend("ناموفق", Sw.Ink)
                    }
                    PairBarChart(labels, okSeries, badSeries)
                }
            }
        }

        if (topFailed.isNotEmpty()) {
            item { SwSectionTitle("بیشترین تلاش ناموفق", "۷ روز اخیر") }
            item {
                SwCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val max = topFailed.first().second.toFloat()
                        topFailed.forEach { (who, n) -> SwProgressRow(who, n.fa(), n / max, Sw.Negative) }
                    }
                }
            }
        }

        if (locked.isNotEmpty()) {
            item { SwSectionTitle("حساب‌های قفل‌شده", "${locked.size.fa()} حساب") }
            item {
                SwCard {
                    locked.forEachIndexed { i, u ->
                        if (i > 0) SwDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                SwText(u.name, SwType.Title)
                                SwText(u.audit.firstOrNull() ?: "—", SwType.Small, Sw.InkMuted, maxLines = 2)
                            }
                            SwButton("باز کردن قفل", { unlockId = u.id }, kind = BtnKind.Secondary)
                        }
                    }
                }
            }
        }
    }

    unlockId?.let { id ->
        val name = store.user(id)?.name ?: ""
        ConfirmDialog("باز کردن قفل حساب", "قفل حساب $name باز می‌شود و می‌تواند دوباره وارد شود.", "باز کردن", { unlockId = null }, danger = false) {
            sec.unlock(id); toast("قفل حساب باز شد")
        }
    }
}

/* ═════════════════════════ ۲. نقش‌ها + ویرایش نقش و مجوزها ═════════════════════════ */

@Composable
private fun RolesTab(store: SchoolStore, sec: SecurityStore) {
    var editId by remember { mutableStateOf<String?>(null) }
    val total = PermissionCatalog.all.size
    PadList {
        item { SwSectionTitle("نقش‌ها", "${(RBAC_ROLES.size + 1).fa()} نقش") }
        item {
            SwCard(tint = true) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        SwText("رییس", SwType.Title)
                        SwText("همه‌ی ${total.fa()} مجوز · غیرقابل ویرایش", SwType.Small, Sw.InkMuted)
                    }
                    SwTag("سیستمی")
                }
            }
        }
        items(RBAC_ROLES, key = { it.id }) { r ->
            val n = store.users.count { r.id in it.roles }
            val p = sec.permissionsOf(r.id)
            val sens = p.count { PermissionCatalog.find(it)?.sensitive == true }
            SwCard(onClick = { editId = r.id }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SwText(r.label, SwType.Title)
                        SwText("${n.fa()} کاربر", SwType.Label, Sw.InkMuted)
                    }
                    SwProgressRow("مجوزها", "${p.size.fa()} از ${total.fa()}", p.size.toFloat() / total)
                    if (sens > 0) SwStatus("${sens.fa()} مجوز حساس", Tone.Caution)
                }
            }
        }
        item { SwSectionTitle("ماتریس دسترسی", "نقش × مجوز") }
        item { Matrix(sec) }
    }
    editId?.let { RoleEditDialog(sec, it) { editId = null } }
}

@Composable
private fun Matrix(sec: SecurityStore) {
    SwCard {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(3f))
            (listOf("رییس") + RBAC_ROLES.map { it.label }).forEach {
                SwText(it, SwType.Label, Sw.InkMuted, Modifier.weight(1f), maxLines = 1, align = TextAlign.Center)
            }
        }
        PermissionCatalog.groups.forEach { g ->
            SwDivider()
            Box(Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(horizontal = 12.dp, vertical = 6.dp)) {
                SwText(g.title, SwType.Label, Sw.Accent)
            }
            g.items.forEach { p ->
                SwDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SwText(p.label, SwType.Small, modifier = Modifier.weight(3f), maxLines = 2)
                    (listOf(true) + RBAC_ROLES.map { p.id in sec.permissionsOf(it.id) }).forEach { on ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(12.dp).clip(CircleShape)
                                    .swBg(if (on) Sw.Accent else Color.Transparent)
                                    .border(1.dp, if (on) Sw.Accent else Sw.Hairline, CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleEditDialog(sec: SecurityStore, roleId: String, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val draft = remember { mutableStateListOf<String>().apply { addAll(sec.permissionsOf(roleId)) } }
    var confirming by remember { mutableStateOf(false) }
    val addedSensitive = (draft.toSet() - sec.permissionsOf(roleId)).mapNotNull { PermissionCatalog.find(it) }.filter { it.sensitive }
    fun save() {
        sec.setRolePermissions(roleId, draft.toSet())
        toast("مجوزهای نقش ذخیره شد")
        onDismiss()
    }

    SwDialog("ویرایش نقش و مجوزها", onDismiss, subtitle = roleLabel(roleId)) {
        if (!confirming) {
            PermissionCatalog.groups.forEach { g ->
                SwText(g.title, SwType.Label, Sw.Accent)
                g.items.forEach { p ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SwCheckRow(p.label, p.id in draft, { on -> if (on) draft.add(p.id) else draft.remove(p.id) }, Modifier.weight(1f))
                        if (p.sensitive) SwTag("حساس")
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
                SwButton("ذخیره", { if (addedSensitive.isNotEmpty()) confirming = true else save() }, Modifier.weight(1f))
            }
        } else {
            SwText(
                "مجوزهای حساس زیر به نقش ${roleLabel(roleId)} اضافه می‌شود و برای همه‌ی کاربران دارای این نقش فعال خواهد شد:",
                SwType.Body, Sw.InkMuted,
            )
            addedSensitive.forEach { SwStatus(it.label, Tone.Caution) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwButton("بازگشت", { confirming = false }, Modifier.weight(1f), BtnKind.Secondary)
                SwButton("تأیید و ذخیره", { save() }, Modifier.weight(1f), BtnKind.Danger)
            }
        }
    }
}

/* ═════════════════════════ ۳. تخصیص نقش یا مجوز ═════════════════════════ */

@Composable
private fun AssignTab(store: SchoolStore, sec: SecurityStore) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    val q = normalizeFa(query.trim())
    val list = store.users.filter { q.isEmpty() || normalizeFa(it.name).contains(q) || it.nationalId.contains(q) }
    val user = store.user(selected)
    PadList {
        item { SwField("جستجوی کاربر", query, { query = it }, placeholder = "نام یا کد ملی") }
        if (user != null) item(key = "editor-${user.id}") { AssignEditor(sec, user) }
        item { SwSectionTitle("انتخاب کاربر", "${list.size.fa()} نفر") }
        items(list, key = { it.id }) { u ->
            SwCard(selected = u.id == selected, onClick = { selected = u.id }) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        SwText(u.name, SwType.Title, maxLines = 1)
                        SwText(u.roles.joinToString(" · ") { roleLabel(it) }, SwType.Small, Sw.InkMuted, maxLines = 1)
                    }
                    SwStatus(u.status.label, u.status.tone)
                }
            }
        }
    }
}

@Composable
private fun AssignEditor(sec: SecurityStore, user: AppUser) {
    val toast = LocalToast.current
    val roles = remember(user.id) { mutableStateListOf<String>().apply { addAll(user.roles) } }
    val extra = remember(user.id) { mutableStateListOf<String>().apply { addAll(sec.grants[user.id].orEmpty()) } }
    var confirm by remember(user.id) { mutableStateOf(false) }
    val fromRoles = roles.flatMap { sec.permissionsOf(it) }.toSet()
    val effective = fromRoles + extra.toSet()
    val newSensitive = (extra.toSet() - sec.grants[user.id].orEmpty()).mapNotNull { PermissionCatalog.find(it) }.filter { it.sensitive && it.id !in fromRoles }
    fun apply() {
        sec.applyAssignment(user.id, roles.toList(), extra.toSet())
        toast("تغییرات اعمال شد")
    }

    SwCard(tint = true) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText("دسترسی‌های ${user.name}", SwType.Heading)
            SwText("نقش‌ها", SwType.Label, Sw.InkMuted)
            RBAC_ROLES.forEach { r ->
                SwCheckRow(r.label, r.id in roles, { on -> if (on) roles.add(r.id) else roles.remove(r.id) })
            }
            SwText("مجوز اضافه (فراتر از نقش)", SwType.Label, Sw.InkMuted)
            PermissionCatalog.groups.forEach { g ->
                SwText(g.title, SwType.Label, Sw.Accent)
                SwTagRow {
                    g.items.forEach { p ->
                        val inherited = p.id in fromRoles
                        val label = (if (p.sensitive) "⚠ " else "") + p.label + if (inherited) " (از نقش)" else ""
                        SwTag(
                            label, selected = p.id in extra && !inherited, enabled = !inherited,
                            onClick = { if (p.id in extra) extra.remove(p.id) else extra.add(p.id) },
                        )
                    }
                }
            }
            SwStatRow(listOf(
                effective.size.fa() to "مجوز مؤثر",
                fromRoles.size.fa() to "از نقش‌ها",
                (extra.toSet() - fromRoles).size.fa() to "اضافه",
            ))
            if (roles.isEmpty()) SwText("حداقل یک نقش لازم است.", SwType.Label, Sw.Negative)
            SwButton(
                "اعمال تغییرات",
                { if (newSensitive.isNotEmpty()) confirm = true else apply() },
                Modifier.fillMaxWidth(), enabled = roles.isNotEmpty(),
            )
        }
    }
    if (confirm) ConfirmDialog(
        "تأیید مجوز حساس",
        "این مجوزهای حساس مستقیماً به ${user.name} داده می‌شود: ${newSensitive.joinToString("، ") { it.label }}",
        "تأیید و اعمال", { confirm = false },
    ) { apply() }
}

/* ═════════════════════════ ۴. ورودهای موفق و ناموفق ═════════════════════════ */

@Composable
private fun LoginsTab(sec: SecurityStore) {
    var filter by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val q = normalizeFa(query.trim())
    val rows = sec.attempts.sortedByDescending { it.time }.filter {
        val byFilter = when (filter) { 1 -> it.result.ok; 2 -> !it.result.ok; else -> true }
        byFilter && (q.isEmpty() || normalizeFa(it.identity).contains(q) || it.ip.contains(q))
    }
    val ok = sec.attempts.count { it.result.ok }
    PadList {
        item {
            SwCard {
                SwStatRow(listOf(
                    sec.attempts.size.fa() to "کل تلاش‌ها",
                    ok.fa() to "موفق",
                    (sec.attempts.size - ok).fa() to "ناموفق",
                ))
            }
        }
        item { SwField("جستجو", query, { query = it }, placeholder = "نام، شماره یا IP") }
        item { SwSegmented(listOf("همه", "موفق", "ناموفق"), filter) { filter = it } }
        item { SwSectionTitle("رویدادهای ورود", "${rows.size.fa()} مورد") }
        if (rows.isEmpty()) item { SwEmpty("موردی پیدا نشد", "فیلتر یا عبارت جستجو را تغییر دهید.") }
        items(rows.take(80), key = { it.id }) { a ->
            SwCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SwText(a.identity, SwType.Title, maxLines = 1, modifier = Modifier.weight(1f))
                        SwStatus(a.result.label, a.result.tone)
                    }
                    SwText("${a.device} · ${fmtWhen(a.time)}", SwType.Small, Sw.InkMuted, maxLines = 1)
                    SwText(a.ip, SwType.Mono, Sw.InkMuted)
                }
            }
        }
    }
}

/* ═════════════════════════ ۵. نشست‌های فعال و خروج اجباری ═════════════════════════ */

@Composable
private fun SessionsTab(sec: SecurityStore) {
    val toast = LocalToast.current
    var killId by remember { mutableStateOf<String?>(null) }
    var killUser by remember { mutableStateOf<String?>(null) }
    var killAll by remember { mutableStateOf(false) }
    val grouped = sec.sessions.groupBy { it.userId ?: "self" }

    PadList {
        item {
            SwCard {
                SwStatRow(listOf(
                    sec.sessions.size.fa() to "نشست فعال",
                    grouped.size.fa() to "حساب آنلاین",
                ))
            }
        }
        item {
            SwButton(
                "خروج اجباری همه‌ی نشست‌ها (به‌جز من)", { killAll = true },
                Modifier.fillMaxWidth(), BtnKind.Danger, enabled = sec.sessions.any { !it.current },
            )
        }
        if (grouped.isEmpty()) item { SwEmpty("نشست فعالی نیست", "هیچ کاربری وارد نشده است.") }
        grouped.forEach { (uid, list) ->
            item(key = "g-$uid") {
                SwCard {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SwText("${list.first().name} · ${list.size.fa()} نشست", SwType.Title, maxLines = 1, modifier = Modifier.weight(1f))
                        if (uid != "self" && list.size > 1) SwButton("خروج همه", { killUser = uid }, kind = BtnKind.Text)
                    }
                    list.forEach { s ->
                        SwDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                SwText(s.device, SwType.Body, maxLines = 1)
                                SwText("از ${fmtWhen(s.since)} · آخرین فعالیت ${agoLabel(s.last)}", SwType.Label, Sw.InkMuted, maxLines = 2)
                                SwText(s.ip, SwType.Mono, Sw.InkMuted)
                            }
                            if (s.current) SwTag("نشست شما")
                            else SwButton("خروج اجباری", { killId = s.id }, kind = BtnKind.Danger)
                        }
                    }
                }
            }
        }
    }

    killId?.let { id ->
        val s = sec.sessions.firstOrNull { it.id == id }
        if (s != null) ConfirmDialog("خروج اجباری", "نشست ${s.name} روی «${s.device}» بسته می‌شود.", "خروج اجباری", { killId = null }) {
            sec.forceLogout(id); toast("نشست بسته شد")
        }
    }
    killUser?.let { uid ->
        val name = sec.sessions.firstOrNull { it.userId == uid }?.name ?: ""
        ConfirmDialog("خروج همه‌ی نشست‌ها", "همه‌ی نشست‌های $name بسته می‌شود.", "خروج همه", { killUser = null }) {
            sec.forceLogoutUser(uid); toast("نشست‌ها بسته شد")
        }
    }
    if (killAll) ConfirmDialog(
        "خروج اجباری همه", "نشست همه‌ی کاربران بسته می‌شود و باید دوباره وارد شوند. نشست شما حفظ می‌شود.",
        "خروج همه", { killAll = false },
    ) { toast("${sec.forceLogoutAll().fa()} نشست بسته شد") }
}

/* ═════════════════════════ ۶. گزارش تغییرات (Audit log) ═════════════════════════ */

@Composable
private fun AuditTab(sec: SecurityStore) {
    var cat by remember { mutableStateOf<AuditCategory?>(null) }
    var query by remember { mutableStateOf("") }
    val q = normalizeFa(query.trim())
    val rows = sec.audit.filter {
        (cat == null || it.category == cat) &&
            (q.isEmpty() || normalizeFa("${it.action} ${it.target} ${it.actor}").contains(q))
    }
    PadList {
        item { SwField("جستجو", query, { query = it }, placeholder = "عملیات، هدف یا انجام‌دهنده") }
        item {
            SwTagRow {
                SwTag("همه (${sec.audit.size.fa()})", selected = cat == null, onClick = { cat = null })
                AuditCategory.entries.forEach { c ->
                    SwTag("${c.label} (${sec.audit.count { it.category == c }.fa()})", selected = cat == c, onClick = { cat = c })
                }
            }
        }
        item { SwSectionTitle("رویدادها", "${rows.size.fa()} مورد") }
        if (rows.isEmpty()) item { SwEmpty("رویدادی پیدا نشد", "فیلتر یا عبارت جستجو را تغییر دهید.") }
        items(rows, key = { it.id }) { e ->
            SwCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SwStatus(e.category.label, if (e.tone == Tone.Neutral) Tone.Accent else e.tone)
                        SwText(fmtWhen(e.time), SwType.Label, Sw.InkMuted)
                    }
                    SwText(e.action, SwType.Title)
                    SwText("${e.actor} ← ${e.target}", SwType.Small, Sw.InkMuted, maxLines = 2)
                }
            }
        }
        item { SwText("رویدادهای این گزارش قابل ویرایش و حذف نیستند.", SwType.Label, Sw.InkMuted) }
    }
}

/* ═════════════════════════ ۷. ورود به‌جای کاربر ═════════════════════════ */

@Composable
private fun ImpersonateTab(store: SchoolStore, sec: SecurityStore) {
    val toast = LocalToast.current
    var query by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<AppUser?>(null) }
    val q = normalizeFa(query.trim())
    val cur = sec.impersonating
    val list = store.users.filter { q.isEmpty() || normalizeFa(it.name).contains(q) }

    PadList {
        if (cur != null) item {
            SwCard(selected = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwStatus("ورود فعال به‌جای ${cur.name}", Tone.Negative)
                    SwText("دلیل: ${sec.impersonationReason}", SwType.Small, Sw.InkMuted)
                    SwButton(
                        "پایان ورود به‌جای کاربر",
                        { sec.endImpersonation(); toast("ورود به‌جای کاربر پایان یافت") },
                        Modifier.fillMaxWidth(), BtnKind.Danger,
                    )
                }
            }
        }
        item {
            SwCard(tint = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SwText("قوانین این قابلیت", SwType.Title)
                    SwText("فقط حساب‌های فعال قابل ورود هستند.", SwType.Small, Sw.InkMuted)
                    SwText("ثبت دلیل الزامی است و شروع و پایان در گزارش تغییرات می‌ماند.", SwType.Small, Sw.InkMuted)
                    SwText("در این حالت صفحه‌ها باید فقط‌خواندنی باشند.", SwType.Small, Sw.InkMuted)
                }
            }
        }
        item { SwField("جستجوی کاربر", query, { query = it }, placeholder = "نام کاربر") }
        item { SwSectionTitle("کاربران", "${list.size.fa()} نفر") }
        items(list, key = { it.id }) { u ->
            val can = sec.canImpersonate(u)
            SwCard {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        SwText(u.name, SwType.Title, maxLines = 1)
                        SwStatus(u.status.label, u.status.tone)
                    }
                    SwButton("ورود", { pick = u }, kind = BtnKind.Secondary, enabled = can && cur == null)
                }
            }
        }
    }

    pick?.let { u -> ImpersonateDialog(sec, u) { pick = null } }
}

@Composable
private fun ImpersonateDialog(sec: SecurityStore, u: AppUser, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    SwDialog("ورود به‌جای ${u.name}", onDismiss, subtitle = "اقدام حساس · در گزارش تغییرات ثبت می‌شود") {
        SwField("دلیل ورود", reason, { reason = it; error = null }, placeholder = "مثلاً: بررسی مشکل نمایش کارنامه", error = error, singleLine = false)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("شروع ورود", {
                val e = sec.startImpersonation(u.id, reason)
                if (e == null) { toast("وارد حساب ${u.name} شدید"); onDismiss() } else error = e
            }, Modifier.weight(1f), BtnKind.Danger)
        }
    }
}

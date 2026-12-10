package com.example.andisheh.feature.users.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCheckRow
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwFab
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwSheet
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTabs
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.centerAt
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.designsystem.toFa
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.WEEK
import com.example.andisheh.core.model.isValidIranianNationalId
import com.example.andisheh.core.model.log
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.core.designsystem.SwMenu
import com.example.andisheh.core.designsystem.SwMenuItem
import com.example.andisheh.core.designsystem.SwShapePill
import com.example.andisheh.core.designsystem.SwShapeSm
import com.example.andisheh.core.designsystem.SwSpace
import com.example.andisheh.core.designsystem.SwTabBottomPad
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.swBg

private val detailTabs = listOf(
    "info" to "اطلاعات", "family" to "خانواده", "devices" to "دستگاه‌ها", "access" to "دسترسی", "activity" to "فعالیت",
)

private fun maskNid(n: String) = if (n.length >= 7) "${n.take(3)}***${n.takeLast(4)}" else n
private fun maskDate(d: String) = "${d.take(4)}/**/**"

/* ═════════════════════════ Screen ═════════════════════════ */

@Composable
internal fun UserManagementScreen(store: SchoolStore, modifier: Modifier = Modifier) {
    val toast = LocalToast.current

    var familiesView by remember { mutableStateOf(false) }
    var activeRole by remember { mutableStateOf("all") }
    var activeStatus by remember { mutableStateOf<AccountStatus?>(null) }
    var query by remember { mutableStateOf("") }
    var multi by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var detailId by remember { mutableStateOf<String?>(null) }
    var showWizard by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var showBulkCourse by remember { mutableStateOf(false) }
    var showSms by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val expanded = remember { mutableStateListOf<String>() }

    val filtered by remember {
        derivedStateOf {
            val q = normalizeFa(query.trim())
            store.users.filter { u ->
                if (activeRole != "all" && activeRole !in u.roles) return@filter false
                if (activeStatus != null && u.status != activeStatus) return@filter false
                if (q.isEmpty()) return@filter true
                val courseTitles = store.coursesOf(u.id).map { it.title }
                if (q == "والد") return@filter "parent" in u.roles
                if (q.startsWith("دوره:")) {
                    val term = q.removePrefix("دوره:").trim()
                    return@filter courseTitles.any { normalizeFa(it).contains(term) }
                }
                val last4 = if (u.phone.isNotEmpty()) u.phone.takeLast(4) else ""
                normalizeFa(u.name).contains(q) || normalizeFa(u.nationalId).contains(q) ||
                    (last4.isNotEmpty() && last4.contains(q)) ||
                    courseTitles.any { normalizeFa(it).contains(q) }
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SwHeader("آموزشگاه هوشمند اندیشه — پنل رییس", "مدیریت کاربران") {
                Box {
                    SwIconButton(Icons.Default.MoreVert, "منوی ابزارها") { menuOpen = true }
                    SwMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                        SwMenuItem(
                            label = if (multi) "خروج از انتخاب چندتایی" else "حالت انتخاب چندتایی",
                            onClick = { multi = !multi; selected.clear(); menuOpen = false },
                        )
                        SwMenuItem(
                            label = if (familiesView) "نمای افراد" else "نمای خانواده‌ها",
                            onClick = { familiesView = !familiesView; menuOpen = false },
                        )
                        SwMenuItem(
                            label = "نمایش همه کاربران",
                            onClick = { activeRole = "all"; activeStatus = null; query = ""; familiesView = false; menuOpen = false },
                        )
                    }
                }
            }

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SwTabBottomPad)) {
                item {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwField("جستجو", query, { query = it }, placeholder = "نام، ۴ رقم آخر تماس یا دوره:ریاضی")
                        SwTagRow {
                            SwText("توکن‌ها", SwType.Label, Sw.InkMuted)
                            listOf("دوره:ریاضی", "والد").forEach { t -> SwTag(t, onClick = { query = t }) }
                        }
                        SwTagRow {
                            SwText("نقش", SwType.Label, Sw.InkMuted)
                            SwTag("همه (${store.users.size.fa()})", selected = activeRole == "all", onClick = { activeRole = "all" })
                            RBAC_ROLES.forEach { r ->
                                val n = store.users.count { r.id in it.roles }
                                SwTag("${r.label} (${n.fa()})", selected = activeRole == r.id, onClick = { activeRole = r.id })
                            }
                        }
                        SwTagRow {
                            SwText("وضعیت", SwType.Label, Sw.InkMuted)
                            SwTag("همه", selected = activeStatus == null, onClick = { activeStatus = null })
                            AccountStatus.entries.forEach { st ->
                                val n = store.users.count { it.status == st }
                                SwTag("${st.label} (${n.fa()})", selected = activeStatus == st, onClick = { activeStatus = st })
                            }
                        }
                    }
                }

                item {
                    val parents = store.users.filter { "parent" in it.roles }
                    SwSectionTitle(
                        if (familiesView) "خانواده‌ها و پیوندها" else "فهرست افراد",
                        if (familiesView) "${parents.size.fa()} خانواده" else "${filtered.size.fa()} کاربر",
                        Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (familiesView) {
                    val parents = store.users.filter { "parent" in it.roles }
                    val orphanStudents = store.users.filter { "student" in it.roles && it.familyIds.isEmpty() }
                    val orphanParents = parents.filter { it.familyIds.isEmpty() }
                    if (orphanStudents.isNotEmpty() || orphanParents.isNotEmpty()) {
                        item {
                            SwCard(Modifier.padding(16.dp), tint = true) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SwStatus("پیوند ناقص (${(orphanStudents.size + orphanParents.size).fa()})", Tone.Caution)
                                    SwTagRow {
                                        orphanStudents.forEach { SwTag("${it.name} (بدون والد)", onClick = { detailId = it.id }) }
                                        orphanParents.forEach { SwTag("${it.name} (بدون فرزند)", onClick = { detailId = it.id }) }
                                    }
                                }
                            }
                        }
                    }
                    items(parents, key = { "fam-${it.id}" }) { p ->
                        val kids = p.familyIds.mapNotNull { store.user(it) }
                        val open = p.id in expanded
                        Column {
                            Row(
                                Modifier.fillMaxWidth().clickable { if (open) expanded.remove(p.id) else expanded.add(p.id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Monogram(p.name, accent = true)
                                Column(Modifier.weight(1f)) {
                                    SwText(p.name, SwType.Title)
                                    SwText("${kids.size.fa()} فرزند متصل", SwType.Small, Sw.InkMuted)
                                }
                                Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = Sw.InkMuted)
                            }
                            if (open) {
                                Column(Modifier.swBg(Sw.AccentTint)) {
                                    kids.forEach { c ->
                                        Row(
                                            Modifier.fillMaxWidth().clickable { detailId = c.id }.padding(horizontal = 32.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                SwText(c.name, SwType.Title)
                                                SwText(
                                                    "${store.coursesOf(c.id).size.fa()} دوره" + if (!c.hasOwnPhone) " • بدون شماره (دسترسی از والد)" else "",
                                                    SwType.Small, Sw.InkMuted,
                                                )
                                            }
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.Accent)
                                        }
                                    }
                                }
                            }
                            SwDivider()
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item {
                        Box(Modifier.padding(16.dp)) {
                            SwEmpty("کاربری با این فیلتر یافت نشد", "عبارت جستجو یا فیلتر فعال را تغییر دهید.", "پاک کردن فیلترها") {
                                activeRole = "all"; activeStatus = null; query = ""
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { u ->
                        val checked = u.id in selected
                        val courses = store.coursesOf(u.id)
                        Column {
                            Row(
                                Modifier.fillMaxWidth()
                                    .swBg(if (checked) Sw.AccentTint else Sw.Paper)
                                    .clickable {
                                        if (multi) { if (checked) selected.remove(u.id) else selected.add(u.id) }
                                        else detailId = u.id
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (multi) {
                                    Box(
                                        Modifier.size(22.dp).clip(SwShapeSm).swBg(if (checked) Sw.Accent else Color.Transparent)
                                            .border(1.5.dp, if (checked) Sw.Accent else Sw.InkMuted, SwShapeSm),
                                    )
                                }
                                Monogram(u.name, online = u.online)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SwText(u.name, SwType.Title, maxLines = 1)
                                    SwText(
                                        if (courses.isNotEmpty()) "${courses.size.fa()} دوره • ${courses.first().title}" else "بدون دوره فعال",
                                        SwType.Small, Sw.InkMuted, maxLines = 1,
                                    )
                                    SwTagRow {
                                        SwStatus(u.status.label, u.status.tone)
                                        u.roles.forEach { SwTag(roleLabel(it)) }
                                        if (!u.hasOwnPhone) SwTag("فقط از حساب والد")
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    SwText("${u.devices.size.fa()}/۳", SwType.Label, Sw.InkMuted)
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.InkMuted)
                                }
                            }
                            SwDivider()
                        }
                    }
                }
            }
        }

        /* Multi-select bar / FAB */
        if (multi && selected.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Tight).navigationBarsPadding().swBg(Sw.Hero).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwText("${selected.size.fa()} انتخاب شده", SwType.Label, Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SwButton("افزودن به دوره", { showBulkCourse = true })
                    SwButton("ارسال پیامک", { showSms = true }, kind = BtnKind.Secondary)
                    Icon(Icons.Default.Close, "لغو انتخاب", tint = Color.White,
                        modifier = Modifier.size(24.dp).clickable { multi = false; selected.clear() })
                }
            }
        } else {
            SwFab("افزودن کاربر", Icons.Default.Add, { showWizard = true },
                Modifier.align(Alignment.BottomStart).padding(16.dp))
        }
    }

    /* Overlays */
    val detail = detailId?.let { store.user(it) }
    if (detail != null) {
        UserDetailSheet(
            store = store, userId = detail.id,
            onClose = { detailId = null },
            onOpenUser = { detailId = it },
            onEdit = { editId = detail.id },
        )
    }
    editId?.let { id -> store.user(id)?.let { u -> UserEditDialog(store, u) { editId = null } } }
    if (showWizard) UserWizardDialog(store) { showWizard = false }
    if (showBulkCourse) {
        BulkEnrollDialog(store, selected.toList()) { showBulkCourse = false; multi = false; selected.clear() }
    }
    if (showSms) {
        SmsDialog(store, selected.toList()) { sent ->
            showSms = false
            if (sent) { toast("پیامک برای ${selected.size.fa()} نفر ثبت شد"); multi = false; selected.clear() }
        }
    }
}

/* ═════════════════════════ Small pieces ═════════════════════════ */

@Composable
private fun Monogram(name: String, accent: Boolean = false, online: Boolean = false) {
    Box {
        Box(
            Modifier.size(40.dp).swBg(if (accent) Sw.Accent else Sw.AccentTint).border(1.dp, if (accent) Sw.Accent else Sw.Hairline, SwShape),
            contentAlignment = Alignment.Center,
        ) { SwText(name.firstOrNull { !it.isWhitespace() }?.toString() ?: "؟", SwType.Title, if (accent) Sw.OnAccent else Sw.AccentDeep) }
        if (online) {
            Box(Modifier.align(Alignment.BottomStart).size(10.dp).swBg(Sw.Positive).border(2.dp, Sw.Base, SwShapePill))
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = true) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SwText(label, SwType.Label, Sw.InkMuted)
        CompositionLocalProvider(LocalLayoutDirection provides if (mono) LayoutDirection.Ltr else LayoutDirection.Rtl) {
            SwText(value.toFa(), if (mono) SwType.Mono else SwType.Body)
        }
    }
}

/* ═════════════════════════ Detail sheet ═════════════════════════ */

private data class GNode(val label: String, val type: String, val targetId: String?, val x: Float, val y: Float)

@Composable
private fun UserDetailSheet(
    store: SchoolStore,
    userId: String,
    onClose: () -> Unit,
    onOpenUser: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val toast = LocalToast.current
    val user = store.user(userId) ?: return
    var heightIdx by remember { mutableStateOf(2) }   // 0 خلاصه، 1 نیمه، 2 کامل
    var tab by remember { mutableStateOf("info") }
    val screenH = LocalConfiguration.current.screenHeightDp
    val courses = store.coursesOf(user.id)

    SwSheet(onDismiss = onClose) {
        Row(
            Modifier.fillMaxWidth().swBg(Sw.AccentTint).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwSegmented(listOf("خلاصه", "نیمه", "کامل"), heightIdx) { heightIdx = it }
            Icon(Icons.Default.Close, "بستن", tint = Sw.Ink, modifier = Modifier.size(22.dp).clickable(onClick = onClose))
        }
        SwDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwText(user.name, SwType.Heading)
            SwTagRow {
                SwStatus(user.status.label, user.status.tone)
                user.roles.forEach { SwTag(roleLabel(it)) }
            }
        }
        SwDivider()

        if (heightIdx > 0) {
            SwTabs(detailTabs, tab) { tab = it }
            val maxH = (screenH * if (heightIdx == 1) 0.32f else 0.60f).dp
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxH).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (tab) {
                    "info" -> {
                        RadialGraph(store, user, onOpenUser) { tab = it }
                        SwCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    LabeledValue("کد ملی", maskNid(user.nationalId), Modifier.weight(1f))
                                    LabeledValue("تاریخ تولد", maskDate(user.birthdate), Modifier.weight(1f))
                                }
                                LabeledValue(
                                    "شماره همراه",
                                    if (user.hasOwnPhone) user.phone else "بدون شماره (دسترسی از حساب والد)",
                                    mono = user.hasOwnPhone,
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwButton("ویرایش کاربر", onEdit, Modifier.weight(1f), BtnKind.Secondary)
                            if (user.status == AccountStatus.LOCKED) {
                                SwButton("رفع قفل حساب", {
                                    store.updateUser(user.id) { it.copy(status = AccountStatus.ACTIVE).log("رفع قفل حساب توسط رییس • هم‌اکنون") }
                                    toast("قفل حساب ${user.name} برداشته شد")
                                }, Modifier.weight(1f))
                            }
                            if (user.status == AccountStatus.UNACTIVATED) {
                                SwButton("ارسال مجدد دعوت‌نامه", {
                                    store.updateUser(user.id) { it.log("دعوت‌نامه مجدداً ارسال شد • هم‌اکنون") }
                                    toast("دعوت‌نامه ارسال شد")
                                }, Modifier.weight(1f))
                            }
                        }
                    }

                    "family" -> {
                        val family = user.familyIds.mapNotNull { store.user(it) }
                        if (family.isEmpty()) SwText("پیوند خانوادگی ثبت نشده است.", SwType.Small, Sw.InkMuted)
                        family.forEach { f ->
                            SwCard {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f).clickable { onOpenUser(f.id) }) {
                                        SwText(f.name, SwType.Title)
                                        SwText(f.roles.joinToString("، ") { roleLabel(it) }, SwType.Small, Sw.InkMuted)
                                    }
                                    SwButton("قطع پیوند", {
                                        store.unlink(user.id, f.id)
                                        toast("پیوند ${user.name} و ${f.name} قطع شد")
                                    }, kind = BtnKind.Danger)
                                }
                            }
                        }
                        val candidates = when {
                            "parent" in user.roles -> store.users.filter { "student" in it.roles && it.id !in user.familyIds && it.id != user.id }
                            "student" in user.roles -> store.users.filter { "parent" in it.roles && it.id !in user.familyIds && it.id != user.id }
                            else -> emptyList()
                        }
                        if (candidates.isNotEmpty()) {
                            SwDivider()
                            SwText(if ("parent" in user.roles) "پیوند فرزند جدید" else "پیوند والد جدید", SwType.Title)
                            SwTagRow {
                                candidates.forEach { c ->
                                    SwTag(c.name, onClick = { store.link(user.id, c.id); toast("${c.name} پیوند خورد") })
                                }
                            }
                        }
                    }

                    "devices" -> {
                        SwText("سقف مجاز ۳ دستگاه فعال است. برای خروج اجباری نشست از دکمه هر جایگاه استفاده کنید.", SwType.Small, Sw.InkMuted)
                        (0..2).forEach { idx ->
                            val dev = user.devices.getOrNull(idx)
                            if (dev == null) {
                                Row(
                                    Modifier.fillMaxWidth().swBg(Sw.AccentTint).border(1.dp, Sw.Hairline, SwShape).padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    SwText("جایگاه ${(idx + 1).fa()}: خالی", SwType.Small, Sw.InkMuted)
                                    SwText("آماده اتصال", SwType.Label, Sw.InkMuted)
                                }
                            } else {
                                SwCard {
                                    Row(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            SwText(dev.name, SwType.Title, maxLines = 1)
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                SwText("${dev.code} • ${dev.lastSeen.toFa()}", SwType.Mono, Sw.InkMuted)
                                            }
                                        }
                                        SwButton("خروج اجباری", {
                                            store.updateUser(user.id) {
                                                it.copy(devices = it.devices.filterNot { d -> d.id == dev.id })
                                                    .log("خروج اجباری ${dev.name} توسط رییس • هم‌اکنون")
                                            }
                                        }, kind = BtnKind.Danger)
                                    }
                                }
                            }
                        }
                    }

                    "access" -> {
                        SwCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwText("نقش‌ها", SwType.Title)
                                SwTagRow { user.roles.forEach { SwTag(roleLabel(it), selected = true) } }
                            }
                        }
                        SwCard {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SwText("دوره‌های فعال", SwType.Title)
                                if (courses.isEmpty()) SwText("بدون دوره", SwType.Small, Sw.InkMuted)
                                courses.forEach { c ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            SwText(c.title, SwType.Body)
                                            SwText("${c.days.joinToString("، ") { WEEK[it] }} • ${c.slot.format()}", SwType.Label, Sw.InkMuted)
                                        }
                                        SwButton("حذف", { store.unenroll(user.id, c.id) }, kind = BtnKind.Text)
                                    }
                                }
                            }
                        }
                        if ("student" in user.roles) {
                            val avail = store.courses.filter { user.id !in it.studentIds }
                            if (avail.isNotEmpty()) {
                                SwText("افزودن به دوره", SwType.Title)
                                SwTagRow {
                                    avail.forEach { c ->
                                        SwTag(c.title, onClick = {
                                            val err = store.enroll(user.id, c.id)
                                            toast(err ?: "${user.name} به «${c.title}» افزوده شد")
                                        })
                                    }
                                }
                            }
                        }
                    }

                    "activity" -> user.audit.forEach { log ->
                        SwCard { Box(Modifier.padding(12.dp)) { SwText(log, SwType.Small) } }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RadialGraph(store: SchoolStore, user: AppUser, onOpenUser: (String) -> Unit, onTab: (String) -> Unit) {
    val nodes = buildList {
        user.familyIds.mapNotNull { store.user(it) }
            .forEachIndexed { i, f -> add(GNode(f.name, "family", f.id, 0.18f + i * 0.24f, 0.18f)) }
        store.coursesOf(user.id).take(2)
            .forEachIndexed { i, c -> add(GNode(c.title, "access", null, 0.74f, 0.22f + i * 0.54f)) }
        user.devices.take(2)
            .forEachIndexed { i, d -> add(GNode(d.name.split(" ").first(), "devices", null, 0.18f + i * 0.24f, 0.80f)) }
    }
    SwCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SwText("گراف رابطه‌ی شعاعی", SwType.Title)
                SwText("برای پرش لمس کنید", SwType.Label, Sw.InkMuted)
            }
            Box(Modifier.fillMaxWidth().height(224.dp).swBg(Sw.AccentTint).border(1.dp, Sw.Hairline, SwShape)) {
                Canvas(Modifier.matchParentSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    nodes.forEach { n ->
                        drawLine(
                            Sw.Accent.copy(alpha = 0.45f),
                            Offset(size.width * 0.5f, size.height * 0.5f),
                            Offset(size.width * n.x, size.height * n.y),
                            strokeWidth = 2f, pathEffect = dash,
                        )
                    }
                }
                Box(Modifier.matchParentSize().centerAt(0.5f, 0.5f)) {
                    Box(Modifier.swBg(Sw.Accent).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        SwText(user.name.split(" ").first(), SwType.Label, Sw.OnAccent)
                    }
                }
                nodes.forEach { n ->
                    Box(Modifier.matchParentSize().centerAt(n.x, n.y)) {
                        SwTag(n.label, onClick = { if (n.targetId != null) onOpenUser(n.targetId) else onTab(n.type) })
                    }
                }
            }
        }
    }
}

/* ═════════════════════════ Edit dialog ═════════════════════════ */

@Composable
private fun UserEditDialog(store: SchoolStore, user: AppUser, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var name by remember { mutableStateOf(user.name) }
    var nid by remember { mutableStateOf(user.nationalId) }
    var phone by remember { mutableStateOf(user.phone) }
    var birth by remember { mutableStateOf(user.birthdate) }
    val roles = remember { mutableStateListOf<String>().apply { addAll(user.roles) } }

    val nidError = when {
        nid.length < 10 -> "۱۰ رقم کد ملی را وارد کنید."
        !isValidIranianNationalId(nid) -> "کد ملی نامعتبر است (خطای رقم کنترلی)"
        store.users.any { it.id != user.id && it.nationalId == nid } -> "این کد ملی برای کاربر دیگری ثبت شده است"
        else -> null
    }
    val normPhone = normalizeFa(phone.trim())
    val phoneError = when {
        !user.hasOwnPhone && normPhone.isEmpty() -> null
        !Regex("^09\\d{9}$").matches(normPhone) -> "شماره همراه باید ۱۱ رقم و با ۰۹ شروع شود"
        store.users.any { it.id != user.id && it.phone == normPhone } -> "این شماره برای کاربر دیگری ثبت شده است"
        else -> null
    }
    val birthOk = Regex("^\\d{4}/\\d{2}/\\d{2}$").matches(normalizeFa(birth.trim()))
    val valid = name.isNotBlank() && nidError == null && phoneError == null && roles.isNotEmpty() && birthOk

    SwDialog("ویرایش کاربر", onDismiss, subtitle = user.name) {
        SwField("نام و نام خانوادگی", name, { name = it })
        SwField("کد ملی", nid, { nid = normalizeFa(it).filter { c -> c.isDigit() }.take(10) }, mono = true,
            keyboard = KeyboardType.Number, error = if (nid.isNotEmpty()) nidError else null)
        if (user.hasOwnPhone) {
            SwField("شماره همراه", phone, { phone = it }, mono = true, keyboard = KeyboardType.Phone, error = phoneError)
        }
        SwField("تاریخ تولد (شمسی)", birth, { birth = it }, mono = true, placeholder = "1388/04/12",
            error = if (birth.isNotEmpty() && !birthOk) "قالب تاریخ: 1388/04/12" else null)
        SwText("نقش‌ها", SwType.Label, Sw.InkMuted)
        SwTagRow {
            RBAC_ROLES.forEach { r ->
                SwTag(r.label, selected = r.id in roles, onClick = { if (r.id in roles) roles.remove(r.id) else roles.add(r.id) })
            }
        }
        if (roles.isEmpty()) SwText("حداقل یک نقش لازم است.", SwType.Label, Sw.Negative)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SwButton("انصراف", onDismiss, Modifier.weight(1f), BtnKind.Secondary)
            SwButton("ذخیره تغییرات", {
                store.updateUser(user.id) {
                    it.copy(
                        name = name.trim(), nationalId = nid,
                        phone = if (it.hasOwnPhone) normPhone else it.phone,
                        birthdate = normalizeFa(birth.trim()), roles = roles.toList(),
                    ).log("ویرایش مشخصات توسط رییس • هم‌اکنون")
                }
                toast("تغییرات ذخیره شد")
                onDismiss()
            }, Modifier.weight(1f), enabled = valid)
        }
    }
}

/* ═════════════════════════ Create wizard ═════════════════════════ */

@Composable
private fun UserWizardDialog(store: SchoolStore, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    var step by remember { mutableStateOf(1) }
    var type by remember { mutableStateOf("student-phone") }
    var name by remember { mutableStateOf("") }
    var nid by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var alsoParent by remember { mutableStateOf(false) }
    var pName by remember { mutableStateOf("") }
    var pNid by remember { mutableStateOf("") }
    var pPhone by remember { mutableStateOf("") }
    var linkedParentId by remember { mutableStateOf<String?>(null) }

    val needsPhone = type != "student-no-phone"
    val normPhone = normalizeFa(phone.trim())
    val dup = if (normPhone.isEmpty()) null else store.users.firstOrNull { it.phone.isNotEmpty() && it.phone == normPhone }

    val nidError = when {
        nid.length < 10 -> null
        !isValidIranianNationalId(nid) -> "کد ملی نامعتبر است (خطای رقم کنترلی)"
        store.users.any { it.nationalId == nid } -> "این کد ملی قبلاً ثبت شده است"
        else -> null
    }
    val nidOk = nid.length == 10 && nidError == null
    val pNidOk = pNid.length == 10 && isValidIranianNationalId(pNid) && store.users.none { it.nationalId == pNid } && pNid != nid
    val phoneOk = !needsPhone || (Regex("^09\\d{9}$").matches(normPhone) && dup == null)
    val parentOk = when {
        type == "parent" -> true
        alsoParent -> pName.isNotBlank() && pNidOk
        type == "student-no-phone" -> linkedParentId != null
        else -> true
    }
    val valid = name.isNotBlank() && nidOk && phoneOk && parentOk

    SwDialog(
        "ویزارد ساخت کاربر", onDismiss,
        subtitle = if (step == 1) "مرحله ۱ از ۲: این شخص کیست؟" else "مرحله ۲ از ۲: اطلاعات هویتی و پیوند",
    ) {
        if (step == 1) {
            SwText("نوع حساب کاربری در بدو ساخت تعیین می‌شود:", SwType.Small, Sw.InkMuted)
            listOf(
                Triple("student-phone", "دانشجو با شماره‌ی خودش", "ورود مستقل با شماره همراه دانشجو"),
                Triple("student-no-phone", "دانشجو بدون شماره", "فقط از حساب والد قابل مشاهده و دسترسی است"),
                Triple("parent", "والد (ولی دانشجو)", "مدیریت فرزندان متصل و مشاهده گزارش‌ها"),
            ).forEach { (id, title, sub) ->
                SwCard(onClick = { type = id; step = 2 }) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(title, SwType.Title)
                            SwText(sub, SwType.Small, Sw.InkMuted)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.Accent)
                    }
                }
            }
        } else {
            SwField("نام و نام خانوادگی", name, { name = it }, placeholder = "مثلاً: نیما فرهادی")
            SwField("کد ملی (اعتبارسنجی زنده)", nid, { nid = normalizeFa(it).filter { c -> c.isDigit() }.take(10) },
                mono = true, keyboard = KeyboardType.Number, placeholder = "0023849102",
                error = nidError, helper = if (nid.length < 10) "۱۰ رقم کد ملی را وارد کنید." else if (nidOk) "کد ملی معتبر است" else null)

            if (needsPhone) {
                SwField("شماره همراه", phone, { phone = it }, mono = true, keyboard = KeyboardType.Phone, placeholder = "09123456789",
                    error = if (normPhone.isNotEmpty() && !Regex("^09\\d{9}$").matches(normPhone)) "۱۱ رقم و با ۰۹ شروع شود" else null)
                if (dup != null) {
                    SwCard(tint = true) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwText(
                                if (linkedParentId == dup.id) "به «${dup.name}» پیوند خورد (والد)." else "این شماره برای «${dup.name}» ثبت شده؛ به‌عنوان والد پیوند بزنم؟",
                                SwType.Small, modifier = Modifier.weight(1f),
                            )
                            if (type != "parent") SwButton("پیوند بزن", { linkedParentId = dup.id }, kind = BtnKind.Secondary)
                        }
                    }
                }
            }

            if (type != "parent") {
                SwCheckRow("ساخت حساب والد هم‌زمان در همین جریان", alsoParent, { alsoParent = it; if (it) linkedParentId = null })
                if (alsoParent) {
                    SwCard(tint = true) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SwText("مشخصات والد", SwType.Title)
                            SwField("نام والد", pName, { pName = it })
                            SwField("کد ملی والد", pNid, { pNid = normalizeFa(it).filter { c -> c.isDigit() }.take(10) },
                                mono = true, keyboard = KeyboardType.Number,
                                error = if (pNid.length == 10 && !pNidOk) "کد ملی والد نامعتبر یا تکراری است" else null)
                            SwField("شماره همراه والد (اختیاری)", pPhone, { pPhone = it }, mono = true, keyboard = KeyboardType.Phone)
                        }
                    }
                }
                if (type == "student-no-phone" && !alsoParent && linkedParentId == null) {
                    SwText("برای دانشجوی بدون شماره، ساخت یا پیوند والد لازم است.", SwType.Label, Sw.Caution)
                }
            }

            SwDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwButton("مرحله قبل", { step = 1 }, Modifier.weight(1f), BtnKind.Secondary)
                SwButton("تأیید و ساخت کاربر", {
                    val stamp = System.currentTimeMillis().toString().takeLast(5)
                    val childId = "u$stamp"
                    val role = if (type == "parent") "parent" else "student"
                    store.users.add(0, AppUser(
                        id = childId, name = name.trim(), roles = listOf(role), nationalId = nid, birthdate = "1390/01/01",
                        phone = if (needsPhone) normPhone else "", hasOwnPhone = needsPhone,
                        status = AccountStatus.UNACTIVATED, online = false, familyIds = emptyList(), devices = emptyList(),
                        audit = listOf("حساب از طریق ویزارد ساخته شد • هم‌اکنون"),
                    ))
                    if (alsoParent && type != "parent") {
                        val pid = "p$stamp"
                        store.users.add(0, AppUser(
                            id = pid, name = pName.trim(), roles = listOf("parent"), nationalId = pNid, birthdate = "1360/01/01",
                            phone = normalizeFa(pPhone.trim()), hasOwnPhone = pPhone.isNotBlank(),
                            status = AccountStatus.UNACTIVATED, online = false, familyIds = emptyList(), devices = emptyList(),
                            audit = listOf("حساب هم‌زمان با ساخت فرزند ایجاد شد • هم‌اکنون"),
                        ))
                        store.link(pid, childId)
                    }
                    linkedParentId?.let { pid ->
                        store.updateUser(pid) { if ("parent" in it.roles) it else it.copy(roles = it.roles + "parent") }
                        store.link(pid, childId)
                    }
                    toast("کاربر «${name.trim()}» ساخته شد")
                    onDismiss()
                }, Modifier.weight(1f), enabled = valid)
            }
        }
    }
}

/* ═════════════════════════ Bulk actions ═════════════════════════ */

@Composable
private fun BulkEnrollDialog(store: SchoolStore, ids: List<String>, onDone: () -> Unit) {
    val toast = LocalToast.current
    var courseId by remember { mutableStateOf<String?>(null) }
    SwDialog("افزودن به دوره", onDone, subtitle = "${ids.size.fa()} کاربر انتخاب شده") {
        SwText("دوره را انتخاب کنید (دانشجویان دارای تداخل یا ظرفیت ناکافی رد می‌شوند):", SwType.Small, Sw.InkMuted)
        store.courses.forEach { c ->
            SwCard(selected = courseId == c.id, onClick = { courseId = c.id }) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SwText(c.title, SwType.Title)
                        SwText("${c.days.joinToString("، ") { WEEK[it] }} • ${c.slot.format()}", SwType.Small, Sw.InkMuted)
                    }
                    SwText("${c.studentIds.size.fa()}/${c.capacity.fa()}", SwType.Label, Sw.InkMuted)
                }
            }
        }
        SwButton("افزودن", {
            val cid = courseId ?: return@SwButton
            val errors = ids.mapNotNull { store.enroll(it, cid) }
            val ok = ids.size - errors.size
            toast(if (errors.isEmpty()) "${ok.fa()} نفر افزوده شدند" else "${ok.fa()} نفر افزوده شد؛ ${errors.size.fa()} مورد رد شد: ${errors.first()}")
            onDone()
        }, Modifier.fillMaxWidth(), enabled = courseId != null)
    }
}

@Composable
private fun SmsDialog(store: SchoolStore, ids: List<String>, onDone: (Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    SwDialog("ارسال پیامک", { onDone(false) }, subtitle = "${ids.size.fa()} گیرنده") {
        SwField("متن پیام", text, { text = it }, singleLine = false)
        val noPhone = ids.mapNotNull { store.user(it) }.filter { !it.hasOwnPhone }
        if (noPhone.isNotEmpty()) {
            SwText("${noPhone.size.fa()} نفر شماره ندارند؛ پیام به والد آن‌ها ارسال می‌شود.", SwType.Label, Sw.Caution)
        }
        SwButton("ارسال", {
            ids.forEach { id -> store.updateUser(id) { it.log("پیامک ارسال شد: ${text.trim().take(30)} • هم‌اکنون") } }
            onDone(true)
        }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
    }
}

package com.example.andisheh.feature.users.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.PermCatalog
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.RBAC_ROLES
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.security.model.AuditCategory

/* ═════════════════════════ کاربران (کارکنان) و میز پشتیبانی ═════════════════════════
 * فهرست و جزئیات کاربران با users.view؛ شماره‌ی ملی/تولد فقط با users.view_sensitive. ثبت‌نام در دوره با users.update،
 * بازکردن قفل با security.lockouts.manage، بستن نشست‌ها با security.sessions.revoke، حذف دستگاه با devices.revoke.
 * همه‌ی تغییرها در گزارش تغییرات (Audit) ثبت می‌شود.
 */

private fun maskId(s: String) = if (s.length < 5) "••••" else s.take(2) + "••••••" + s.takeLast(2)

@Composable
internal fun StaffUsersScreen(env: StaffEnv, route: StaffRoute) = UserDirectory(env, "کاربران", support = false)

@Composable
internal fun SupportScreen(env: StaffEnv, route: StaffRoute) = UserDirectory(env, "میز پشتیبانی", support = true)

@Composable
private fun UserDirectory(env: StaffEnv, title: String, support: Boolean) {
    val key = if (support) Perm.DEVICES_VIEW else Perm.USERS_VIEW
    if (!env.policy.hasWide(key) && !(support && env.policy.hasWide(Perm.SECURITY_LOCKOUTS))) {
        Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(key)) }; return
    }
    var q by remember { mutableStateOf("") }
    var role by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }
    val nq = normalizeFa(q).trim()
    val list = env.school.users.filter { u ->
        (role == null || role in u.roles) && (nq.isEmpty() || u.name.contains(nq) || u.phone.contains(nq))
    }
    Column(Modifier.fillMaxSize()) {
        SwHeader(if (support) "افراد و پشتیبانی" else "افراد", title)
        Box(Modifier.weight(1f)) {
            SwList {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwField("جست‌وجو", q, { q = it }, placeholder = "نام یا شماره‌ی موبایل")
                        SwTagRow {
                            SwTag("همه ${env.school.users.size.fa()}", selected = role == null, onClick = { role = null })
                            RBAC_ROLES.filter { r -> env.school.users.any { r.id in it.roles } }.forEach { r ->
                                SwTag(r.label, selected = role == r.id, onClick = { role = if (role == r.id) null else r.id })
                            }
                        }
                    }
                }
                if (list.isEmpty()) item { SwEmpty("کاربری پیدا نشد", "عبارت جست‌وجو یا فیلتر را تغییر دهید.") }
                list.forEach { u ->
                    item(key = u.id) {
                        SwCard(onClick = { openId = u.id }) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                SwStaffAvatar(u.name)
                                Column(Modifier.weight(1f)) {
                                    SwText(u.name, SwType.Title, maxLines = 1)
                                    SwText(u.roles.joinToString("، ") { roleLabel(it) }, SwType.Label, Sw.InkMuted, maxLines = 1)
                                }
                                SwStatus(u.status.label, u.status.tone)
                            }
                        }
                    }
                }
            }
        }
    }
    env.school.user(openId)?.let { UserSheet(env, it, support) { openId = null } }
}

@Composable
private fun UserSheet(env: StaffEnv, u: AppUser, support: Boolean, onClose: () -> Unit) {
    val toast = LocalToast.current
    val p = env.policy
    val sensitive = p.hasWide(Perm.USERS_VIEW_SENSITIVE)
    var enroll by remember { mutableStateOf(false) }
    val enrolled = env.school.coursesOf(u.id)
    SwSheet(onClose) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SwStaffAvatar(u.name, size = 48.dp)
                Column { SwText(u.name, SwType.Heading); SwText(u.roles.joinToString("، ") { roleLabel(it) }, SwType.Label, Sw.Accent) }
            }
            SwKv("وضعیت", u.status.label, valueColor = u.status.tone.color)
            SwKv("موبایل", u.phone.toFa(), mono = true)
            SwKv("شماره‌ی ملی", (if (sensitive) u.nationalId else maskId(u.nationalId)).toFa(), mono = true)
            if (sensitive) SwKv("تاریخ تولد", u.birthdate.toFa(), mono = true)
            if (u.familyIds.isNotEmpty()) SwKv("خانواده", u.familyIds.mapNotNull { env.school.user(it)?.name }.joinToString("، "))
            if (enrolled.isNotEmpty()) SwKv("دوره‌ها", enrolled.joinToString("، ") { it.title })
            if (!support && p.hasWide(Perm.USERS_UPDATE) && "student" in u.roles) {
                SwButton("ثبت‌نام در دوره", { enroll = true }, Modifier.fillMaxWidth(), kind = BtnKind.Secondary)
            }
            if (u.status == AccountStatus.LOCKED && p.hasWide(Perm.SECURITY_LOCKOUTS)) {
                SwButton("بازکردن قفل حساب", { env.sec.unlock(u.id); toast("قفل حساب باز شد") }, Modifier.fillMaxWidth())
            }
            if (p.hasWide(Perm.SECURITY_SESSIONS_REVOKE)) {
                SwButton("بستن همه‌ی نشست‌ها", { env.sec.forceLogoutUser(u.id); toast("نشست‌های کاربر بسته شد") }, Modifier.fillMaxWidth(), kind = BtnKind.Danger)
            }
            if (support || p.hasWide(Perm.DEVICES_VIEW)) {
                SwText("دستگاه‌ها (${u.devices.size.fa()} از ۳)", SwType.Title)
                if (u.devices.isEmpty()) SwText("دستگاهی ثبت نشده.", SwType.Small, Sw.InkMuted)
                u.devices.forEach { d ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { SwText(d.name, SwType.Small); SwText("آخرین فعالیت: ${d.lastSeen}", SwType.Label, Sw.InkMuted) }
                        if (p.hasWide(Perm.DEVICES_REVOKE)) SwButton("حذف", {
                            env.school.updateUser(u.id) { it.copy(devices = it.devices.filter { x -> x.id != d.id }) }
                            env.audit.log(AuditCategory.SESSION, "حذف دستگاه", "${u.name} — ${d.name}", Tone.Caution)
                            toast("دستگاه حذف شد")
                        }, kind = BtnKind.Danger)
                    }
                }
            }
        }
    }
    if (enroll) {
        val open = env.courses(Perm.USERS_UPDATE, Perm.COURSES_VIEW).filter { it.id !in enrolled.map { c -> c.id } }
        SwPicker("ثبت‌نام در…", open.map { PickItem(it.id, it.title, "${it.studentIds.size.fa()} از ${it.capacity.fa()}") }, null, { id ->
            enroll = false
            env.school.enroll(u.id, id)?.let(toast) ?: run {
                env.audit.log(AuditCategory.USER, "ثبت‌نام در دوره", "${u.name} ← ${env.school.course(id)?.title ?: id}")
                toast("ثبت‌نام انجام شد")
            }
        }, { enroll = false })
    }
}

package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.app.StaffEnv
import com.example.andisheh.core.access.Perm
import com.example.andisheh.core.access.StaffRoute
import com.example.andisheh.core.designsystem.*
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.security.model.AuditCategory

/* ═════════════════════════ پیامک (کارکنان) ═════════════════════════
 * با مجوز ارسال انبوه، همان صفحه‌ی کامل پیامک (قالب، مخاطب، تأیید، گزارش) نمایش داده می‌شود.
 * با فقط «پیامک تکی»، فرم ارسال به یک کاربر؛ شماره‌ی معتبر و حداکثر ۳ بخش؛ ثبت در گزارش تغییرات.
 */

@Composable
internal fun StaffSmsScreen(env: StaffEnv, route: StaffRoute) {
    val p = env.policy
    if (p.hasAnyWide(Perm.SMS_SEND_BULK_SERVICE, Perm.SMS_SEND_BULK_PROMO)) {
        SmsScreen(env.school, env.comms, env.settings)
        return
    }
    val toast = LocalToast.current
    var target by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val sent = remember { mutableStateListOf<String>() }
    val canSend = p.hasWide(Perm.SMS_SEND_SINGLE)
    val u = env.school.user(target)
    val len = com.example.andisheh.feature.comms.model.smsLength(text)

    Column(Modifier.fillMaxSize()) {
        SwHeader("آنلاین و ارتباط", "پیامک")
        Box(Modifier.weight(1f)) {
            SwList {
                if (!canSend) item { SwNoAccess("ارسال پیامک تکی") }
                else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SwSelectField("گیرنده", u?.name ?: "انتخاب کاربر", { pick = true })
                            if (u != null) SwText("شماره: ${u.phone}", SwType.Label, Sw.InkMuted)
                            SwField("متن پیامک", text, { text = it }, singleLine = false, helper = "${len.chars.fa()} نویسه · ${len.parts.fa()} بخش")
                            SwButton("ارسال", {
                                val err = when {
                                    u == null -> "گیرنده را انتخاب کنید"
                                    !com.example.andisheh.feature.comms.model.validMobile(u.phone) -> "شماره‌ی کاربر معتبر نیست"
                                    text.isBlank() -> "متن پیامک خالی است"
                                    len.parts > 3 -> "متن بیش از ۳ بخش می‌شود"
                                    else -> null
                                }
                                if (err != null) toast(err)
                                else {
                                    env.audit.log(AuditCategory.COMMS, "پیامک تکی", "${u?.name} · ${len.parts.fa()} بخش")
                                    sent.add(0, "${u?.name}: ${text.trim()}"); text = ""; toast("پیامک در صف ارسال قرار گرفت")
                                }
                            }, Modifier.fillMaxWidth())
                        }
                    }
                    if (sent.isNotEmpty()) swBlock("ارسال‌های این نشست", sent.size.fa()) { sent.forEach { SwText(it, SwType.Small, Sw.InkMuted) } }
                }
            }
        }
    }
    if (pick) SwPicker("گیرنده", env.school.users.map { PickItem(it.id, it.name, it.roles.firstOrNull()?.let { r -> roleLabel(r) } ?: "") }, target, { target = it; pick = false }, { pick = false })
}

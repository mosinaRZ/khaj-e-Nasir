package com.example.andisheh.feature.payroll.ui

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
import com.example.andisheh.feature.finance.model.RunState
import com.example.andisheh.feature.finance.model.rial
import com.example.andisheh.feature.finance.model.rialShort

/* ═════════════════════════ رسید حقوق من ═════════════════════════
 * فقط فیش‌های «خود» کاربر و فقط پس از تأیید دوره‌ی حقوق (دامنه‌ی S). هیچ داده‌ی همکاران دیده نمی‌شود.
 */

@Composable
internal fun PayslipsScreen(env: StaffEnv, route: StaffRoute) {
    if (!env.policy.has(Perm.PAYROLL_PAYSLIPS_VIEW)) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.PAYROLL_PAYSLIPS_VIEW)) }; return }
    val slips = env.finance.payslipsOf(env.me.userId)
    Column(Modifier.fillMaxSize()) {
        SwHeader("مالی", "رسید حقوق من")
        Box(Modifier.weight(1f)) {
            SwList {
                if (slips.isEmpty()) item { SwEmpty("فیشی نیست", "پس از تأیید دوره‌ی حقوق، فیش شما اینجا نمایش داده می‌شود.") }
                else item { SwStatRow(listOf(slips.size.fa() to "فیش", slips.sumOf { it.second.net }.rialShort() to "جمع خالص")) }
                slips.forEach { (run, line) ->
                    item(key = run.id) {
                        SwCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    SwText(run.title, SwType.Heading)
                                    SwStatus(if (run.state == RunState.PAID) "پرداخت‌شده" else "تأییدشده", run.state.tone)
                                }
                                SwKv("ساعت برگزارشده", String.format(java.util.Locale.US, "%.1f", line.hours).toFa())
                                SwKv("نرخ ساعتی", line.rate.rial())
                                SwKv("حقوق پایه", line.base.rial())
                                if (line.adjust != 0L) SwKv("تعدیل (${line.adjustNote})", line.adjust.rial())
                                SwDivider()
                                SwKv("خالص", line.net.rial())
                            }
                        }
                    }
                }
            }
        }
    }
}

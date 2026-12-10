package com.example.andisheh.feature.reports.ui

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
import com.example.andisheh.feature.attendance.model.AttStatus

/* ═════════════════════════ گزارش‌ها (کارکنان) ═════════════════════════
 * شاخص‌های هر دوره‌ی مجاز: حضور، میانگین نمره، پر بودن ظرفیت، پیشرفت جلسه‌ها. فقط‌خواندنی؛
 * جمع کل آموزشگاه فقط با دامنه‌ی O دیده می‌شود.
 */

@Composable
internal fun StaffReportsScreen(env: StaffEnv, route: StaffRoute) {
    val courses = env.courses(Perm.REPORTS_VIEW)
    if (courses.isEmpty()) { Column(Modifier.padding(16.dp)) { SwNoAccess(PermCatalog.label(Perm.REPORTS_VIEW)) }; return }
    fun attRate(cid: String): Float? {
        val rs = env.attendance.records.filter { it.courseId == cid }
        return if (rs.isEmpty()) null else rs.count { it.status != AttStatus.ABSENT }.toFloat() / rs.size
    }
    fun pct(f: Float?) = f?.let { "${(it * 100).toInt().fa()}٪" } ?: "—"
    Column(Modifier.fillMaxSize()) {
        SwHeader("سنجش", "گزارش‌ها")
        Box(Modifier.weight(1f)) {
            SwList {
                if (env.policy.hasOrg(Perm.REPORTS_VIEW)) {
                    val rates = courses.mapNotNull { attRate(it.id) }
                    item {
                        SwStatRow(listOf(
                            courses.size.fa() to "دوره",
                            courses.sumOf { it.studentIds.size }.fa() to "دانشجو",
                            pct(if (rates.isEmpty()) null else rates.average().toFloat()) to "میانگین حضور",
                        ))
                    }
                }
                courses.forEach { c ->
                    item(key = c.id) {
                        val avg = env.grading.averageOf(c.id)
                        SwCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SwText(c.title, SwType.Title)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                    SwRing(attRate(c.id) ?: 0f, pct(attRate(c.id)))
                                    SwRing((avg ?: 0f) / env.grading.maxScore, avg?.let { String.format(java.util.Locale.US, "%.1f", it).toFa() } ?: "—", color = Sw.Positive)
                                    SwRing(c.fillRatio, pct(c.fillRatio), color = Sw.Caution)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    SwText("حضور", SwType.Label, Sw.InkMuted); SwText("میانگین نمره", SwType.Label, Sw.InkMuted); SwText("ظرفیت", SwType.Label, Sw.InkMuted)
                                }
                                SwProgressRow("جلسه‌ها", "${c.doneCount.fa()} از ${c.liveCount.fa()}", c.sessionRatio)
                            }
                        }
                    }
                }
            }
        }
    }
}

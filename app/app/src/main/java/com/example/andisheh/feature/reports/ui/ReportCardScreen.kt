package com.example.andisheh.feature.reports.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.andisheh.app.di.appViewModel
import com.example.andisheh.core.common.decimalFa
import com.example.andisheh.core.common.percentFa
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwCompareBar
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwEnter
import com.example.andisheh.core.designsystem.SwIconButton
import com.example.andisheh.core.designsystem.SwInkCard
import com.example.andisheh.core.designsystem.SwListPad
import com.example.andisheh.core.designsystem.SwRing
import com.example.andisheh.core.designsystem.SwScreen
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwSkeletonList
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.feature.reports.domain.model.AcademicReport
import com.example.andisheh.feature.reports.domain.model.CourseReport
import com.example.andisheh.feature.reports.ui.viewmodel.ReportCardViewModel

/** کارنامه‌ی تحصیلی دانشجو/والد */
@Composable
internal fun ReportCardScreen(onBack: () -> Unit) {
    val vm = appViewModel { c -> ReportCardViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val report = state.report

    SwScreen(
        "کارنامه", kicker = report?.studentName ?: "گزارش تحصیلی", onBack = onBack,
        actions = {
            if (report != null) SwIconButton(Icons.Default.Share, "اشتراک‌گذاری") { shareReport(ctx, report) }
        },
    ) {
        when {
            state.isLoading || report == null -> SwSkeletonList(3)
            report.courses.isEmpty() -> Column(Modifier.padding(16.dp)) {
                SwEmpty("هنوز کارنامه‌ای نیست", "پس از ثبت حضور و نمره، گزارش تحصیلی این‌جا ساخته می‌شود.")
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = SwListPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { SwEnter(0) { Hero(report) } }
                if (report.strengths.isNotEmpty() || report.warnings.isNotEmpty()) item {
                    SwEnter(1) {
                        SwCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                report.strengths.forEach { SwStatus(it, Tone.Positive) }
                                report.warnings.forEach { SwStatus(it, Tone.Caution) }
                            }
                        }
                    }
                }
                item { SwSectionTitle("به‌تفکیک دوره", "${report.courses.size.fa()} دوره") }
                items(report.courses, key = { it.courseId }) { c -> SwEnter(1) { CourseCard(c) } }
            }
        }
    }
}

@Composable
private fun Hero(r: AcademicReport) {
    SwInkCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(r.termTitle ?: "کارنامه‌ی کلی", SwType.Label, Color.White.copy(alpha = 0.7f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SwRing(r.attendanceRate ?: 0f, size = 92.dp, stroke = 9.dp, color = Sw.Accent, track = Color.White.copy(alpha = 0.18f)) {
                    SwText(r.attendanceRate?.let { percentFa(it) } ?: "—", SwType.Heading, Color.White)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwText("نرخ حضور", SwType.Label, Color.White.copy(alpha = 0.7f))
                    SwText("میانگین نمره: ${r.gradeAverage20?.let { decimalFa(it, 2) } ?: "—"} از ۲۰", SwType.Title, Color.White)
                    SwText("رتبه‌ی ${r.scoreRank.fa()} از ${r.scorePopulation.fa()}  ·  امتیاز ${r.scoreTotal.fa()}", SwType.Small, Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

@Composable
private fun CourseCard(c: CourseReport) {
    SwCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SwText(c.courseTitle, SwType.Title)
            SwText("استاد ${c.teacherName}  ·  ${c.heldSessions.fa()} از ${c.totalSessions.fa()} جلسه برگزار شده", SwType.Small, Sw.InkMuted)
            SwDivider()
            SwCompareBar(
                label = "حضور", value = c.attendanceRate ?: 0f, marker = null,
                valueText = c.attendanceRate?.let { percentFa(it) } ?: "—",
                color = if ((c.attendanceRate ?: 1f) < 0.75f) Sw.Caution else Sw.Positive,
            )
            SwText("حاضر ${c.present.fa()}  ·  متأخر ${c.late.fa()}  ·  غایب ${c.absent.fa()}", SwType.Label, Sw.InkMuted)
            val avg = c.gradeAverage20
            if (avg != null) {
                SwCompareBar(
                    label = "میانگین نمره (خط مشکی = میانگین کلاس)",
                    value = (avg / 20.0).toFloat(),
                    marker = c.classGradeAverage20?.let { (it / 20.0).toFloat() },
                    valueText = "${decimalFa(avg, 2)} از ۲۰",
                )
            }
        }
    }
}

private fun shareReport(ctx: android.content.Context, r: AcademicReport) {
    val text = buildString {
        appendLine("کارنامه‌ی ${r.studentName} — خواجه نصیر من")
        r.termTitle?.let { appendLine(it) }
        appendLine("نرخ حضور: ${r.attendanceRate?.let { percentFa(it) } ?: "—"}")
        appendLine("میانگین نمره: ${r.gradeAverage20?.let { decimalFa(it, 2) } ?: "—"} از ۲۰")
        appendLine("رتبه‌ی امتیاز: ${r.scoreRank.fa()} از ${r.scorePopulation.fa()}")
        r.courses.forEach { appendLine("• ${it.courseTitle}: حضور ${it.attendanceRate?.let { a -> percentFa(a) } ?: "—"}") }
    }
    runCatching {
        val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
        ctx.startActivity(Intent.createChooser(i, "اشتراک‌گذاری کارنامه").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

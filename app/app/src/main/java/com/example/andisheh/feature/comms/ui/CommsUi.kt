package com.example.andisheh.feature.comms.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwDialog
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwSectionTitle
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.model.Jalali
import com.example.andisheh.core.designsystem.SwConfirm
import com.example.andisheh.core.designsystem.SwTabListPad
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ Shared comms UI ═════════════════════════
 * کامپوننت‌های کوچک مشترک بین صفحه‌های ارتباطات (پیامک، پوستر، اطلاعیه، گفتگو).
 */

@Composable
internal fun CmList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = SwTabListPad,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

internal fun LazyListScope.cmBlock(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.padding(top = 12.dp)) {
            SwSectionTitle(title, trailing)
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
internal fun CmConfirm(
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    onConfirm: () -> Unit,
) {
    SwConfirm(title, message, confirm, onDismiss, danger, onConfirm)
}

@Composable
internal fun CmMini(items: List<Pair<String, String>>) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { (v, l) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(v, SwType.Title, maxLines = 1)
                SwText(l, SwType.Label, Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

/** فیلد تاریخ شمسی؛ optional=true یعنی خالی بودن مجاز است */
@Composable
internal fun CmJalaliField(label: String, value: String, optional: Boolean = false, onChange: (String) -> Unit) {
    val parsed = Jalali.parse(value)
    SwField(
        label, value, { onChange(normalizeFa(it)) },
        placeholder = "۱۴۰۵/۰۹/۱۵",
        mono = true,
        helper = when {
            parsed != null -> Jalali.label(parsed)
            optional -> "اختیاری — قالب: سال/ماه/روز"
            else -> "قالب: سال/ماه/روز — مثلاً ۱۴۰۵/۰۹/۱۵"
        },
    )
}

/** ستون‌های ساده‌ی ۷ روز اخیر (بدون وابستگی به کتابخانه‌ی نمودار) */
@Composable
internal fun CmBars(values: List<Int>, labels: List<String>) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                SwText(if (v == 0) "" else v.fa(), SwType.Label, Sw.InkMuted, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                val h = if (v == 0) 2.dp else (60.dp * (v.toFloat() / max)).coerceAtLeast(4.dp)
                Box(Modifier.fillMaxWidth().height(h).swBg(if (i == values.lastIndex) Sw.Accent else Sw.AccentSoft))
                Spacer(Modifier.height(4.dp))
                SwText(labels[i], SwType.Label, Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

internal fun cmShare(ctx: Context, title: String, body: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    ctx.startActivity(Intent.createChooser(i, title))
}

internal val CM_DAY_SHORT = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

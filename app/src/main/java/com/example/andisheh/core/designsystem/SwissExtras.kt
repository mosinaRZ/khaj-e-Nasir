package com.example.andisheh.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* ═════════════════════════ SwissExtras ═════════════════════════
 * اتم‌ها و الگوهای مشترک تازه برای صفحه‌های کارکنان؛ فقط روی توکن‌های Sw و SwSpace سوار شده‌اند
 * (شیشه‌ی مایع آبی-سیان، گوشه‌های گرد، سایه‌ی نرم، فاصله‌های ۴/۸/۱۲/۱۶/۲۴).
 */

/* ═════════════════════════ Page scaffolding ═════════════════════════ */

/** فهرست صفحه‌ی استاندارد؛ پایین پر برای نوار شناور */
@Composable
internal fun SwList(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = SwTabListPad,
        verticalArrangement = Arrangement.spacedBy(SwSpace.Gap),
        content = content,
    )
}

/** بخش دارای تیتر + فاصله‌ی یکنواخت */
internal fun LazyListScope.swBlock(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.padding(top = SwSpace.Tight)) {
            SwSectionTitle(title, trailing)
            Spacer(Modifier.height(SwSpace.Gap))
            Column(verticalArrangement = Arrangement.spacedBy(SwSpace.Gap), content = content)
        }
    }
}

/** نوار بازگشت: کپسول شیشه‌ای کوچک با فلش و عنوان صفحه‌ی مبدأ */
@Composable
internal fun SwBackBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Tight)) {
        Row(
            Modifier.swGlass(SwShapePill, elevation = 0.dp).clickable(onClick = onBack)
                .heightIn(min = 40.dp)
                .padding(horizontal = SwSpace.Gap, vertical = SwSpace.Hair),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", tint = Sw.Accent, modifier = Modifier.size(18.dp))
            SwText(title, SwType.Label, Sw.Accent, maxLines = 1)
        }
    }
}

@Composable
internal fun SwConfirm(
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    onConfirm: () -> Unit,
) {
    SwAlertDialog(
        title = title,
        message = message,
        onDismiss = onDismiss,
        confirmLabel = confirm,
        onConfirm = { onConfirm(); onDismiss() },
        tone = if (danger) Tone.Negative else Tone.Accent,
        holdToConfirm = danger,
    )
}

/** وقتی کاربر بدون مجوز به صفحه‌ای رسیده (مثلاً لینک مستقیم) */
@Composable
internal fun SwNoAccess(needed: String) {
    SwCard(tint = true) {
        Column(Modifier.fillMaxWidth().padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
            SwStatus("دسترسی ندارید", Tone.Negative)
            SwText("برای این بخش مجوز «$needed» لازم است. اگر فکر می‌کنید باید دسترسی داشته باشید، به رییس یا مدیر اطلاع دهید.", SwType.Small, Sw.InkMuted)
        }
    }
}

/** ردیف خلاصه‌ی عددی (مقدار بالا، برچسب پایین) بدون کادر */
@Composable
internal fun SwMini(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
        items.forEach { (v, l) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText(v, SwType.Title, maxLines = 1, animateNumbers = true)
                SwText(l, SwType.Label, Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SwKv(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Sw.Ink,
    mono: Boolean = false,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap), verticalAlignment = Alignment.Top) {
        SwText(label, SwType.Small, Sw.InkMuted)
        SwText(
            value, if (mono) SwType.Mono else SwType.Small, valueColor,
            Modifier.weight(1f), align = TextAlign.End,
        )
    }
}

/* ═════════════════════════ Identity ═════════════════════════ */

internal fun initialsOf(name: String): String {
    val skip = setOf("دکتر", "مهندس", "استاد", "آقای", "خانم")
    val parts = name.trim().split(" ").filter { it.isNotEmpty() && it !in skip }
    val first = parts.firstOrNull()?.firstOrNull()?.toString() ?: "؟"
    val last = if (parts.size > 1) parts.last().first().toString() else ""
    return first + last
}

/** آواتار گرد با حروف اول نام */
@Composable
internal fun SwStaffAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp, filled: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape)
            .then(
                if (filled) Modifier.background(Sw.AccentBrush)
                else Modifier.background(Sw.AccentTint).border(1.dp, Sw.Hairline, CircleShape)
            ),
        contentAlignment = Alignment.Center,
    ) { SwText(initialsOf(name), SwType.Title, if (filled) Sw.OnAccent else Sw.Accent, maxLines = 1) }
}

/* ═════════════════════════ Inputs ═════════════════════════ */

@Composable
internal fun SwStepperNumber(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    min: Int = 0,
    max: Int = 9999,
    step: Int = 1,
    unit: String = "",
) {
    val tick = rememberTick()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SwSpace.Hair)) {
        SwText(label, SwType.Label, Sw.InkMuted)
        Row(
            Modifier.fillMaxWidth().swGlass(SwShapePill, elevation = 0.dp).padding(SwSpace.Hair),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepCell("−", value - step >= min) { tick(); onChange(value - step) }
            Box(Modifier.weight(1f).padding(vertical = SwSpace.Tight), contentAlignment = Alignment.Center) {
                SwText(value.fa() + if (unit.isEmpty()) "" else " $unit", SwType.Title, maxLines = 1)
            }
            StepCell("+", value + step <= max) { tick(); onChange(value + step) }
        }
    }
}

@Composable
private fun StepCell(glyph: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (enabled) Sw.AccentTint else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { SwText(glyph, SwType.Heading, if (enabled) Sw.Accent else Sw.InkMuted.copy(alpha = 0.4f)) }
}

/** کلید روشن/خاموش: ریل کپسولی با گرادیان آبی-سیان و دستگیره‌ی سفید متحرک */
@Composable
internal fun SwSwitchRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    helper: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val thumbX by animateDpAsState(if (checked) 20.dp else 0.dp, tween(200, easing = FastOutSlowInEasing), label = "swSwitchThumb")
    val track by animateColorAsState(if (checked) Sw.Accent else Sw.InkMuted.copy(alpha = 0.28f), label = "swSwitchTrack")
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = SwSpace.Hair),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SwText(label, SwType.Body, if (enabled) Sw.Ink else Sw.InkMuted)
            if (helper != null) SwText(helper, SwType.Label, Sw.InkMuted)
        }
        Box(
            Modifier.width(48.dp).height(28.dp).clip(SwShapePill).background(track),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.padding(3.dp).offset(x = thumbX).size(22.dp).clip(CircleShape).background(Color.White),
            )
        }
    }
}

/** فیلد فقط‌خواندنی که با لمس، یک انتخابگر باز می‌کند */
@Composable
internal fun SwSelectField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "انتخاب کنید",
    error: String? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SwSpace.Hair)) {
        SwText(label, SwType.Label, Sw.InkMuted)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(Sw.Paper)
                .border(1.dp, if (error != null) Sw.Negative else Sw.Hairline, shape)
                .clickable(onClick = onClick).padding(horizontal = SwSpace.Inset, vertical = SwSpace.Gap),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwText(
                value.ifBlank { placeholder }, SwType.Body,
                if (value.isBlank()) Sw.InkMuted.copy(alpha = 0.7f) else Sw.Ink,
                Modifier.weight(1f), maxLines = 1,
            )
            Icon(Icons.Default.KeyboardArrowDown, null, tint = Sw.InkMuted, modifier = Modifier.size(20.dp))
        }
        if (error != null) SwText(error, SwType.Label, Sw.Negative)
    }
}

internal data class PickItem(val id: String, val title: String, val subtitle: String = "")

/** انتخابگر تک‌گزینه‌ای در Bottom sheet (با جستجو برای فهرست‌های بلند) */
@Composable
internal fun SwPicker(
    title: String,
    items: List<PickItem>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    searchable: Boolean = items.size > 8,
) {
    var q by remember { mutableStateOf("") }
    SwSheet(onDismiss, title = title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
            if (searchable) SwField("جستجو", q, { q = it })
            val needle = normalizeFa(q).trim()
            val shown = items.filter { needle.isEmpty() || normalizeFa(it.title + " " + it.subtitle).contains(needle) }
            if (shown.isEmpty()) SwText("موردی پیدا نشد", SwType.Small, Sw.InkMuted)
            Column(
                Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SwSpace.Hair),
            ) {
                shown.forEach { item ->
                    val sel = item.id == selectedId
                    Row(
                        Modifier.fillMaxWidth().clip(SwShape)
                            .background(if (sel) Sw.AccentTint else Color.Transparent)
                            .clickable { onSelect(item.id); onDismiss() }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Gap),
                        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(item.title, SwType.Title, if (sel) Sw.Accent else Sw.Ink, maxLines = 1)
                            if (item.subtitle.isNotEmpty()) SwText(item.subtitle, SwType.Label, Sw.InkMuted, maxLines = 1)
                        }
                        if (sel) Icon(Icons.Default.Check, null, tint = Sw.Accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/* ═════════════════════════ Feedback ═════════════════════════ */

/** لرزش کوتاه برای تأیید لمس (تغییر وضعیت حضور، شمارنده و …) */
@Composable
internal fun rememberTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

/* ═════════════════════════ Data viz (بدون کتابخانه) ═════════════════════════ */

/** نوار تقسیم‌شده؛ هر بخش (وزن، رنگ) */
@Composable
internal fun SwSegBar(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val total = parts.sumOf { it.first.toDouble() }.toFloat()
    Row(modifier.fillMaxWidth().height(height).clip(SwShapePill).background(Sw.AccentSoft)) {
        if (total > 0f) {
            parts.forEach { (w, c) ->
                if (w > 0f) Box(Modifier.weight(w).fillMaxHeight().background(c))
            }
        }
    }
}

/** مراحل یک گردش‌کار؛ مراحل گذشته آبی کمرنگ، مرحله‌ی فعلی آبی پررنگ */
@Composable
internal fun SwSteps(steps: List<String>, current: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        steps.forEachIndexed { i, s ->
            val now = i == current
            val done = i < current
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(SwShapePill)
                        .background(if (i <= current) (if (now) Sw.Accent else Sw.AccentDeep.copy(alpha = 0.55f)) else Sw.Hairline)
                )
                SwText(s, SwType.Label, if (now) Sw.Accent else if (done) Sw.Ink else Sw.InkMuted, maxLines = 1)
            }
            if (i != steps.lastIndex) Spacer(Modifier.width(SwSpace.Hair))
        }
    }
}

/** ستون‌های ساده (مقدار روی هر ستون، آخرین ستون پررنگ) */
@Composable
internal fun SwBars(values: List<Int>, labels: List<String>, modifier: Modifier = Modifier) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(
        modifier.fillMaxWidth().height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                SwText(if (v == 0) "" else v.fa(), SwType.Label, Sw.InkMuted, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                val h = if (v == 0) 2.dp else (60.dp * (v.toFloat() / max)).coerceAtLeast(4.dp)
                Box(
                    Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(if (i == values.lastIndex) Sw.Accent else Sw.AccentSoft)
                )
                Spacer(Modifier.height(SwSpace.Hair))
                SwText(labels.getOrElse(i) { "" }, SwType.Label, Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

/** حلقه‌ی درصد با متن وسط */
@Composable
internal fun SwRing(ratio: Float, label: String, modifier: Modifier = Modifier, size: Dp = 72.dp, color: Color = Sw.Accent) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 6.dp.toPx()
            val inset = w / 2f
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(Sw.AccentSoft, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(width = w))
            drawArc(
                color, -90f, 360f * ratio.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize,
                style = Stroke(width = w, cap = StrokeCap.Round),
            )
        }
        SwText(label, SwType.Title, maxLines = 1, animateNumbers = true)
    }
}

/* ═════════════════════════ Agenda row ═════════════════════════ */

/** ردیف خط زمان: ساعت (ثابت‌عرض) | نقطه‌ی رنگی روی خط عمودی | محتوا */
@Composable
internal fun SwAgendaRow(
    time: String,
    title: String,
    subtitle: String,
    tone: Tone,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .clip(SwShape)
            .then(if (highlight) Modifier.background(Sw.AccentTint) else Modifier)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = SwSpace.Gap, horizontal = SwSpace.Hair),
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
        verticalAlignment = Alignment.Top,
    ) {
        SwText(time, SwType.Mono, Sw.InkMuted, Modifier.width(48.dp), maxLines = 1)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(tone.color))
            Box(Modifier.width(1.dp).height(28.dp).background(Sw.Hairline))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SwText(title, SwType.Title, maxLines = 1)
            SwText(subtitle, SwType.Label, Sw.InkMuted, maxLines = 2)
        }
        if (trailing != null) SwText(trailing, SwType.Label, tone.color, maxLines = 1)
    }
}

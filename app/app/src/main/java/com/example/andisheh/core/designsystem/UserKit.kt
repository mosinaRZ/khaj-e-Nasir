package com.example.andisheh.core.designsystem

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.andisheh.core.common.Severity
import com.example.andisheh.core.common.initialsOf
import kotlinx.coroutines.delay

/* ═════════════════════════ User-app design kit ═════════════════════════
 * اتم‌ها و الگوهای مشترک صفحه‌های کاربر عادی (دانشجو/والد)، روی همان تم شیشه‌ی مایع (Sw*):
 * زمینه‌ی aurora آبی-سیان، سطح‌های شفاف، گوشه‌های گرد و سایه‌ی نرم؛ سازگار با حالت روشن و تاریک.
 * «پریمیوم» از حرکت و ریزه‌کاری می‌آید: حلقه‌های پیشرفت انیمیتد، شمارنده‌ی بالا‌رونده،
 * اسکلت بارگذاری، ورود پله‌ای، فشار فنری و بازخورد لمسی.
 */

internal fun Severity.tone(): Tone = when (this) {
    Severity.NEUTRAL -> Tone.Neutral
    Severity.ACCENT -> Tone.Accent
    Severity.POSITIVE -> Tone.Positive
    Severity.CAUTION -> Tone.Caution
    Severity.NEGATIVE -> Tone.Negative
}

/** فاصله‌ی انتهایی محتوای صفحه‌های تبِ اصلی تا زیر نوار شناور */
internal val SwTabBottomPad = 128.dp

/** حاشیه‌ی پیش‌فرض فهرست‌ها در صفحه‌های داخلی (بدون نوار شناور) */
internal val SwListPad = PaddingValues(start = SwSpace.Screen, top = SwSpace.Screen, end = SwSpace.Screen, bottom = SwSpace.Section + SwSpace.Gap)

/** حاشیه‌ی پیش‌فرض فهرست‌ها در صفحه‌های تبِ اصلی */
internal val SwTabListPad = PaddingValues(start = SwSpace.Screen, top = SwSpace.Screen, end = SwSpace.Screen, bottom = SwTabBottomPad)

/* ═════════════════════════ Top bar ═════════════════════════ */

/** نوار بالای صفحه: دکمه‌ی بازگشت گرد (اختیاری)، عنوان درشت و کنش‌ها؛ روی زمینه‌ی aurora شناور است */
@Composable
internal fun SwTopBar(
    title: String,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Gap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
        ) {
            if (onBack != null) SwIconButton(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", onBack)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (kicker != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Sw.AccentBrush))
                        SwText(kicker, SwType.Label, Sw.InkMuted, maxLines = 1)
                    }
                }
                SwText(title, if (onBack == null) SwType.Display else SwType.Heading, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight), content = actions)
        }
    }
}

/** اسکلت یک صفحه: نوار بالا + محتوا (زمینه از SwBackdrop می‌آید) */
@Composable
internal fun SwScreen(
    title: String,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        SwTopBar(title, kicker = kicker, onBack = onBack, actions = actions)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize(), content = content)
        }
    }
}

/* ═════════════════════════ Motion ═════════════════════════ */

/** ورود پله‌ای: شفافیت + کمی جابه‌جایی عمودی؛ فقط برای چند آیتم‌ی اول هر صفحه */
@Composable
internal fun SwEnter(index: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index * 45L).coerceAtMost(360L))
        progress.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
    }
    Box(
        modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 24.dp.toPx()
        },
    ) { content() }
}

/** ظرف قابل‌فشار با مقیاس فنری (بدون موج Material، هماهنگ با سبک سوئیسی) */
@Composable
internal fun SwPress(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .let { if (onClick != null) it.clickable(interactionSource = source, indication = null, onClick = onClick) else it },
        content = content,
    )
}

/** بازخورد لمسی سبک؛ نتیجه را در onClick ها صدا بزنید */
@Composable
internal fun rememberHaptic(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

/** عدد با انیمیشن بالا‌رفتن */
@Composable
internal fun SwCountUp(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = SwType.Display,
    color: Color = Sw.Ink,
    format: (Int) -> String = { it.fa() },
) {
    // هر رقم چرخ مخصوص خودش را دارد (SwRollingText)؛ از صفر یا مقدار قبلی تا مقدار جدید
    SwText(format(value), style, color, modifier, maxLines = 1, animateNumbers = true)
}

/* ═════════════════════════ Loading / states ═════════════════════════ */

@Composable
internal fun SwSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val x by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "skeleton-x",
    )
    Box(
        modifier.clip(SwShapeSm).drawBehind {
            val w = size.width.coerceAtLeast(1f)
            val start = -w + 2f * w * x
            drawRect(
                Brush.horizontalGradient(
                    colors = listOf(Sw.AccentTint, Sw.AccentSoft, Sw.AccentTint),
                    startX = start,
                    endX = start + w,
                ),
            )
        },
    )
}

/** اسکلت فهرست: چند ردیف کارت‌مانند */
@Composable
internal fun SwSkeletonList(rows: Int = 4, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(SwSpace.Screen), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
        repeat(rows) {
            SwCard {
                Column(Modifier.padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
                    SwSkeleton(Modifier.fillMaxWidth(0.5f).height(14.dp))
                    SwSkeleton(Modifier.fillMaxWidth(0.85f).height(10.dp))
                    SwSkeleton(Modifier.fillMaxWidth(0.35f).height(10.dp))
                }
            }
        }
    }
}

@Composable
internal fun SwErrorState(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(SwSpace.Screen)) {
        SwCard {
            Column(
                Modifier.fillMaxWidth().padding(SwSpace.Section),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SwSpace.Gap),
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Sw.Negative))
                SwText("مشکلی پیش آمد", SwType.Title)
                SwText(message, SwType.Small, Sw.InkMuted, align = TextAlign.Center)
                if (onRetry != null) SwButton("تلاش دوباره", onRetry, kind = BtnKind.Secondary)
            }
        }
    }
}

/** نوار اطلاع: کپسول/کارت نرم با زمینه‌ی کم‌رنگ هم‌رنگ لحن و نقطه‌ی نشانگر */
@Composable
internal fun SwBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Caution,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Tight)
            .clip(SwShape).background(tone.color.copy(alpha = 0.12f))
            .border(1.dp, tone.color.copy(alpha = 0.30f), SwShape)
            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tone.color))
        SwText(text, SwType.Small, Sw.Ink, Modifier.weight(1f))
        if (action != null) {
            SwText(action, SwType.Label, tone.color, Modifier.clip(SwShapePill).clickable(onClick = onAction).padding(horizontal = SwSpace.Gap, vertical = SwSpace.Tight))
        }
    }
}

/* ═════════════════════════ Identity ═════════════════════════ */

@Composable
internal fun SwAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp, accent: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape).background(if (accent) Sw.AccentBrush else Sw.HeroBrush),
        contentAlignment = Alignment.Center,
    ) {
        SwText(initialsOf(name), if (size >= 56.dp) SwType.Heading else SwType.Label, if (accent) Sw.OnAccent else Color.White, maxLines = 1)
    }
}

@Composable
internal fun SwBadge(count: Int, modifier: Modifier = Modifier, tone: Tone = Tone.Accent) {
    if (count <= 0) return
    Box(
        modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).clip(SwShapePill).background(tone.color).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        SwText(if (count > 99) "۹۹+" else count.fa(), SwType.Label, if (tone == Tone.Accent) Sw.OnAccent else Color.White, maxLines = 1, animateNumbers = true)
    }
}

/* ═════════════════════════ Rows & tiles ═════════════════════════ */

/** ردیف استاندارد فهرست: پیشوند، عنوان/زیرعنوان، متای کوچک، پسوند و فلش */
@Composable
internal fun SwListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    meta: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
    ) {
        if (leading != null) leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SwText(title, SwType.Title, maxLines = 2)
            if (subtitle != null) SwText(subtitle, SwType.Small, Sw.InkMuted, maxLines = 2)
            if (meta != null) SwText(meta, SwType.Label, Sw.InkMuted, maxLines = 1)
        }
        if (trailing != null) trailing()
        if (onClick != null && chevron) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Sw.InkMuted, modifier = Modifier.size(20.dp))
        }
    }
}

/** کاشی آماری: عدد درشت + برچسب (برای ردیف‌های ۲ یا ۳ ستونه داخل SwCard) */
@Composable
internal fun SwStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Neutral,
    hint: String? = null,
) {
    Column(modifier.padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SwText(value, SwType.Display.copy(fontSize = 24.sp), if (tone == Tone.Neutral) Sw.Ink else tone.color, maxLines = 1)
        SwText(label, SwType.Label, Sw.InkMuted, maxLines = 1)
        if (hint != null) SwText(hint, SwType.Label, tone.color, maxLines = 1)
    }
}

/** کارت «قهرمان» (گرادیان آبی عمیق با درخشش سیان) برای هر صفحه؛ متن‌ها را سفید بدهید */
@Composable
internal fun SwInkCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SwPress(onClick, modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .shadow(SwElevation.Bar, SwShape, clip = false, ambientColor = Sw.palette.accent.copy(alpha = 0.25f), spotColor = Sw.palette.accent.copy(alpha = 0.35f))
                .clip(SwShape)
                .background(Sw.HeroBrush)
                .drawBehind {
                    // درخشش سیان گوشه‌ی بالا
                    val r = size.width * 0.75f
                    val c = Offset(size.width * 0.9f, 0f)
                    drawCircle(Brush.radialGradient(listOf(Sw.AccentGlow.copy(alpha = 0.45f), Color.Transparent), center = c, radius = r), r, c)
                }
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.04f))), SwShape),
            content = content,
        )
    }
}

/** جفت «برچسب ← مقدار» برای صفحه‌های جزئیات */
@Composable
internal fun SwKeyValue(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Sw.Ink) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        SwText(label, SwType.Small, Sw.InkMuted, Modifier.weight(0.4f))
        SwText(value, SwType.Small, valueColor, Modifier.weight(0.6f), align = TextAlign.End)
    }
}

/* ═════════════════════════ Charts (Canvas) ═════════════════════════ */

/** حلقه‌ی پیشرفت انیمیتد؛ محتوای وسط را خودتان بدهید */
@Composable
internal fun SwRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    stroke: Dp = 10.dp,
    color: Color = Sw.Accent,
    track: Color = Sw.AccentSoft,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "ring",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val topLeft = Offset(s / 2f, s / 2f)
            val arc = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(s))
            if (animated > 0f) drawArc(color, -90f, 360f * animated, false, topLeft, arc, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** خط روند کوچک (sparkline) */
@Composable
internal fun SwSparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = Sw.Accent,
    fill: Boolean = true,
) {
    val progress by animateFloatAsState(1f, tween(900, easing = FastOutSlowInEasing), label = "spark")
    Canvas(modifier.fillMaxWidth().height(48.dp)) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val stepX = size.width / (values.size - 1)
        fun y(v: Float) = size.height - ((v - min) / range) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
        val line = Path()
        values.forEachIndexed { i, v ->
            val px = size.width - i * stepX   // راست‌به‌چپ: قدیمی‌ترین در راست
            if (i == 0) line.moveTo(px, y(v) * progress + size.height * (1f - progress)) else line.lineTo(px, y(v) * progress + size.height * (1f - progress))
        }
        if (fill) {
            val area = Path().apply {
                addPath(line)
                lineTo(size.width - (values.size - 1) * stepX, size.height)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.14f))
        }
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lastX = size.width - (values.size - 1) * stepX
        drawCircle(color, 4.dp.toPx(), Offset(lastX, y(values.last()) * progress + size.height * (1f - progress)))
    }
}

/** شبکه‌ی خانه‌های رنگی (مثلاً حضور هر جلسه)؛ اولین خانه در راست */
@Composable
internal fun SwHeatGrid(
    cells: List<Color>,
    modifier: Modifier = Modifier,
    columns: Int = 10,
    cell: Dp = 20.dp,
    gap: Dp = 4.dp,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        cells.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { c -> Box(Modifier.size(cell).clip(RoundedCornerShape(6.dp)).background(c)) }
            }
        }
    }
}

/** میله‌ی افقی با مقدار فعلی و نشانگر «میانگین» */
@Composable
internal fun SwCompareBar(
    label: String,
    value: Float,
    marker: Float?,
    valueText: String,
    modifier: Modifier = Modifier,
    color: Color = Sw.Accent,
) {
    val animated by animateFloatAsState(value.coerceIn(0f, 1f), tween(800, easing = FastOutSlowInEasing), label = "cmp")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SwText(label, SwType.Label, Sw.InkMuted)
            SwText(valueText, SwType.Label)
        }
        Box(Modifier.fillMaxWidth().height(10.dp)) {
            Box(Modifier.fillMaxSize().clip(SwShapePill).background(Sw.AccentSoft))
            Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(SwShapePill).background(color))
            if (marker != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width - size.width * marker.coerceIn(0f, 1f)
                    drawRoundRect(Sw.Ink, Offset(x - 1.dp.toPx(), -3.dp.toPx()), Size(2.dp.toPx(), size.height + 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
                }
            }
        }
    }
}

/* ═════════════════════════ Inputs ═════════════════════════ */

/** ورودی کد یک‌بارمصرف: خانه‌های جدا، ارقام لاتین→فارسی، چیدمان LTR */
@Composable
internal fun SwCodeField(
    value: String,
    length: Int,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                val digits = normalizeFa(raw).filter { it in '0'..'9' }.take(length)
                onChange(digits)
            },
            modifier = modifier,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            cursorBrush = SolidColor(Color.Transparent),
            decorationBox = {
                // عرض خانه‌ها با عرض در دسترس تنظیم می‌شود تا روی گوشی‌های کوچک سرریز نکند
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val gap = SwSpace.Tight
                    val cellW = min(48.dp, (maxWidth - gap * (length - 1)) / length)
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(length) { i ->
                            val focused = i == value.length
                            val borderColor = when {
                                error -> Sw.Negative
                                focused -> Sw.Accent
                                i < value.length -> Sw.AccentDeep.copy(alpha = 0.6f)
                                else -> Sw.Hairline
                            }
                            Box(
                                Modifier.width(cellW).height(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (i < value.length) Sw.AccentTint else Sw.Paper)
                                    .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SwText(value.getOrNull(i)?.toString()?.toFa() ?: "", SwType.Heading)
                            }
                        }
                    }
                }
            },
        )
    }
}

/* ═════════════════════════ Intents ═════════════════════════ */

internal fun dialPhone(context: Context, phone: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${normalizeFa(phone)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

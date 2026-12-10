package com.example.andisheh.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.isSpecified
import kotlin.math.abs
import kotlin.math.roundToInt

/* ═════════════════════════ Rolling numbers ═════════════════════════
 * هر رقم چرخ مخصوص خودش را دارد. با ورود به صفحه از صفر و با هر تغییر از مقدار قبلی به مقدار تازه می‌چرخد.
 * همه‌ی چرخ‌ها هم‌زمان شروع و هم‌زمان تمام می‌شوند؛ پس چرخی که اختلاف بیشتری دارد (مثلاً ۶ ← ۲)
 * تندتر از چرخ با اختلاف کم (مثلاً ۴ ← ۳) می‌گردد. مسیر مستقیم است (بدون دور زدن از ۹ به ۰):
 * ۴۵۶ ← ۱۹۲ یعنی ۴ پایین می‌آید تا ۱، ۵ بالا می‌رود تا ۹ و ۶ پایین می‌آید تا ۲.
 */

private const val ROLL_MS = 1000
private val RollEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val NumRun = Regex("[+\\-−]?[0-9۰-۹٠-٩]+(?:[,٬.:/،][0-9۰-۹٠-٩]+)*[%٪]?")

private fun digitValue(c: Char): Int? = when (c) {
    in '0'..'9' -> c - '0'
    in '۰'..'۹' -> c - '۰'
    in '٠'..'٩' -> c - '٠'
    else -> null
}

private fun digitBase(c: Char): Char = when (c) {
    in '۰'..'۹' -> '۰'
    in '٠'..'٩' -> '٠'
    else -> '0'
}

private fun zeroed(s: String): String = buildString {
    for (c in s) append(if (digitValue(c) != null) digitBase(c) else c)
}

/** فقط متن‌های کوتاه و تک‌خطی که رقم دارند چرخانده می‌شوند؛ بقیه عادی نمایش داده می‌شوند */
internal fun canRollNumbers(text: String): Boolean =
    text.length <= 32 && '\n' !in text && text.any { digitValue(it) != null }

private sealed interface RollPart {
    data class Plain(val text: String) : RollPart
    /** یک عدد کامل؛ هر نویسه یا رقم چرخ‌دار است یا جداکننده */
    data class Number(val chars: List<RollChar>) : RollPart
}

private data class RollChar(val ch: Char, val from: Int, val to: Int, val isDigit: Boolean)

private fun buildParts(from: String, to: String): List<RollPart> {
    val fromDigits = from.mapNotNull { digitValue(it) }
    val toDigitCount = to.count { digitValue(it) != null }
    var seen = 0
    val parts = mutableListOf<RollPart>()
    var cursor = 0
    fun addPlain(end: Int) {
        if (end > cursor) parts += RollPart.Plain(to.substring(cursor, end))
    }
    for (m in NumRun.findAll(to)) {
        addPlain(m.range.first)
        val chars = m.value.map { c ->
            val d = digitValue(c)
            if (d == null) RollChar(c, 0, 0, false)
            else {
                val idx = fromDigits.size - toDigitCount + seen
                seen++
                RollChar(digitBase(c), fromDigits.getOrNull(idx) ?: 0, d, true)
            }
        }
        parts += RollPart.Number(chars)
        cursor = m.range.last + 1
    }
    addPlain(to.length)
    return parts
}

@Composable
internal fun SwRollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
) {
    var fromText by remember { mutableStateOf(zeroed(text)) }
    var toText by remember { mutableStateOf(text) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(text) {
        if (text != toText) {
            fromText = toText
            toText = text
            progress.snapTo(0f)
        }
        progress.animateTo(1f, tween(ROLL_MS, easing = RollEasing))
    }

    val density = LocalDensity.current
    val rowH: Dp = with(density) {
        (if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.3f).toDp()
    }
    val parts = remember(fromText, toText) { buildParts(fromText, toText) }
    val shown = toText

    val contentAlignment = when (align) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    Box(modifier.clearAndSetSemantics { contentDescription = shown }, contentAlignment = contentAlignment) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            parts.forEach { part ->
                when (part) {
                    is RollPart.Plain -> Text(part.text, style = style, color = color, maxLines = 1, softWrap = false)
                    is RollPart.Number -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                            part.chars.forEach { c ->
                                if (c.isDigit) DigitWheel(c, progress, style, color, rowH)
                                else Text(c.ch.toString(), style = style, color = color, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitWheel(
    c: RollChar,
    progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    style: TextStyle,
    color: Color,
    rowH: Dp,
) {
    if (c.from == c.to) {
        Text((c.ch + c.to).toString(), style = style, color = color, maxLines = 1, softWrap = false, modifier = Modifier.height(rowH))
        return
    }
    val up = c.from < c.to                       // رقم بزرگ‌تر می‌شود: چرخ بالا می‌رود
    val lo = minOf(c.from, c.to)
    val hi = maxOf(c.from, c.to)
    val steps = hi - lo                          // اختلاف = تعداد گام‌های چرخ
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    Box(Modifier.height(rowH).clipToBounds()) {
        Column(
            Modifier
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset {
                    val p = progress.value
                    val index = if (up) p * steps else (1f - p) * steps
                    IntOffset(0, -(index * rowPx).roundToInt())
                },
        ) {
            for (d in lo..hi) {
                Text((c.ch + d).toString(), style = style, color = color, maxLines = 1, softWrap = false, modifier = Modifier.height(rowH))
            }
        }
    }
}

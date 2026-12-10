package com.example.andisheh.core.designsystem

import android.app.Activity
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat

/* ═════════════════════════ Tokens ═════════════════════════
 * Liquid-glass minimalism: زمینه‌ی aurora آبی-سیان، سطح‌های شفاف و آبکی، لبه‌های گرد،
 * درخشش ظریف روی لبه و سایه‌ی نرم. رنگ‌ها از Color.kt (SwPalette) می‌آیند و با تغییر
 * حالت روشن/تاریک خودکار بازترسیم می‌شوند.
 */

internal object Sw {
    /** پالت فعال؛ فقط SwissTheme آن را تغییر می‌دهد. خواندنش در composition/draw ردیابی می‌شود. */
    var palette: SwPalette by mutableStateOf(SwLightPalette)
        private set

    fun apply(p: SwPalette) {
        if (palette !== p) palette = p
    }

    val Accent: Color get() = palette.accent
    val AccentDeep: Color get() = palette.accentDeep
    val AccentGlow: Color get() = palette.accentGlow
    val OnAccent: Color get() = palette.onAccent
    val AccentTint: Color get() = palette.accentTint
    val AccentSoft: Color get() = palette.accentSoft

    /** سطح شیشه‌ای (کارت‌ها)؛ شفاف است و زمینه‌ی aurora از پشتش دیده می‌شود */
    val Paper: Color get() = palette.glassTop
    /** زمینه‌ی کاملاً مات صفحه */
    val Base: Color get() = palette.base
    val Ink: Color get() = palette.ink
    val InkMuted: Color get() = palette.inkMuted
    val Hairline: Color get() = palette.hairline

    /** سطح «قهرمان»؛ همیشه تیره، متن رویش سفید است */
    val Hero: Color get() = palette.heroStart
    val HeroEnd: Color get() = palette.heroEnd
    /** متن ثانویه‌ی روی سطح قهرمان (تیره در هر دو حالت) */
    val OnHeroSoft: Color = Color(0xFFCDEBFF)
    val Sheet: Color get() = palette.sheet

    val Positive: Color get() = palette.positive
    val Caution: Color get() = palette.caution
    val Negative: Color get() = palette.negative

    val AccentBrush: Brush
        get() = Brush.horizontalGradient(listOf(palette.accent, lerp(palette.accent, palette.accentGlow, 0.35f)))
    val HeroBrush: Brush
        get() = Brush.linearGradient(listOf(palette.heroStart, palette.heroEnd))
    val BorderBrush: Brush
        get() = Brush.linearGradient(listOf(palette.borderStart, palette.borderEnd))
}

/** مقیاس فاصله‌ها: همه‌ی صفحه‌ها فقط از همین مقدارها استفاده می‌کنند */
internal object SwSpace {
    /** حاشیه‌ی کناری صفحه */
    val Screen = 16.dp
    /** padding درونی کارت‌ها و پنل‌ها */
    val Inset = 16.dp
    /** فاصله‌ی بین کارت‌ها و آیتم‌های هم‌رده */
    val Gap = 12.dp
    /** فاصله‌ی درون یک گروه */
    val Tight = 8.dp
    val Hair = 4.dp
    /** فاصله‌ی بین بخش‌ها */
    val Section = 24.dp
    /** ارتفاع نوار ناوبری شناور */
    val NavHeight = 68.dp
}

internal object SwElevation {
    val Card = 4.dp
    val Bar = 12.dp
    val Overlay = 24.dp
}

/** گوشه‌ی هوشمند: شعاع ثابت تا جایی که المان اجازه دهد، بعد به‌صورت کپسول/دایره می‌شود */
internal class SwSoftShape(private val max: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = minOf(with(density) { max.toPx() }, size.minDimension / 2f)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
    }
}

/** شکل پیش‌فرض کارت‌ها و کانتینرها */
internal val SwShape: Shape = SwSoftShape(20.dp)
/** المان‌های کوچک (سلول تقویم، چک‌باکس، تگ‌های مربعی) */
internal val SwShapeSm: Shape = SwSoftShape(12.dp)
/** کپسول کامل: دکمه‌ها، تگ‌ها، نوارها */
internal val SwShapePill: Shape = SwSoftShape(1000.dp)
internal val SwShapeSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
internal val SwShapeDialog = RoundedCornerShape(28.dp)

/** TODO: جایگزین با Vazirmatn:  FontFamily(Font(R.font.vazirmatn_regular), Font(R.font.vazirmatn_bold, FontWeight.Bold)) */
internal val Vazir: FontFamily = FontFamily.Default

internal object SwType {
    val Display = TextStyle(fontFamily = Vazir, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold)
    val Heading = TextStyle(fontFamily = Vazir, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    val Title = TextStyle(fontFamily = Vazir, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontFamily = Vazir, fontSize = 14.sp, lineHeight = 22.sp)
    val Small = TextStyle(fontFamily = Vazir, fontSize = 12.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = Vazir, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
    val Button = TextStyle(fontFamily = Vazir, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

internal enum class Tone {
    Neutral, Accent, Positive, Caution, Negative;

    val color: Color
        get() = when (this) {
            Neutral -> Sw.InkMuted
            Accent -> Sw.Accent
            Positive -> Sw.Positive
            Caution -> Sw.Caution
            Negative -> Sw.Negative
        }
}

/* ═════════════════════════ Helpers ═════════════════════════ */

internal fun String.toFa(): String = map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
internal fun Int.fa(): String = toString().toFa()

internal fun normalizeFa(s: String): String = buildString {
    for (ch in s) append(
        when (ch) {
            'ي' -> 'ی'
            'ك' -> 'ک'
            in '۰'..'۹' -> '0' + (ch - '۰')
            in '٠'..'٩' -> '0' + (ch - '٠')
            else -> ch
        }
    )
}.lowercase()

/** پیام کوتاه (Snackbar) که از SchoolApp تأمین می‌شود */
internal val LocalToast = staticCompositionLocalOf<(String) -> Unit> { {} }

/* ═════════════════════════ Theme mode ═════════════════════════ */

internal enum class SwThemeMode(val label: String) {
    System("خودکار"), Light("روشن"), Dark("تاریک")
}

/** ذخیره‌ی انتخاب کاربر برای ظاهر برنامه (SharedPreferences) */
internal object SwThemeStore {
    var mode: SwThemeMode by mutableStateOf(SwThemeMode.System)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.applicationContext.getSharedPreferences("sw_theme", Context.MODE_PRIVATE).getString("mode", null)
        mode = SwThemeMode.entries.firstOrNull { it.name == saved } ?: SwThemeMode.System
    }

    fun set(context: Context, value: SwThemeMode) {
        mode = value
        context.applicationContext.getSharedPreferences("sw_theme", Context.MODE_PRIVATE).edit().putString("mode", value.name).apply()
    }
}

/* ═════════════════════════ Responsive ═════════════════════════ */

internal enum class SwWindowClass { Compact, Medium, Expanded }

internal val LocalSwWindow = staticCompositionLocalOf { SwWindowClass.Compact }

/** بیشینه‌ی عرض محتوا؛ در تبلت و صفحه‌ی افقی محتوا وسط و خوانا می‌ماند */
internal val SwContentMaxWidth = 720.dp

/* ═════════════════════════ Theme ═════════════════════════ */

@Composable
internal fun SwissTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { SwThemeStore.load(context); SwFontStore.load(context); true }
    val dark = when (SwThemeStore.mode) {
        SwThemeMode.System -> isSystemInDarkTheme()
        SwThemeMode.Light -> false
        SwThemeMode.Dark -> true
    }
    val palette = if (dark) SwDarkPalette else SwLightPalette
    // قبل از ساخت فرزندان؛ تا فریم اول هم با پالت درست رسم شود
    Sw.apply(palette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    val density = LocalDensity.current
    // ضریب سیستم (حداکثر ۱.۳) × اندازه‌ی نوشته‌ای که کاربر با نوار تنظیمات انتخاب کرده؛ روی همه‌ی صفحه‌ها اعمال می‌شود
    val cappedDensity = Density(density.density, swEffectiveFontScale(density.fontScale, SwFontStore.scale))
    val soft = RoundedCornerShape(16.dp)

    MaterialTheme(
        colorScheme = palette.scheme,
        shapes = Shapes(extraSmall = soft, small = soft, medium = soft, large = soft, extraLarge = soft),
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalDensity provides cappedDensity,
            LocalContentColor provides palette.ink,
        ) {
            Box(Modifier.fillMaxSize()) {
                SwBackdrop()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val cls = when {
                        maxWidth < 600.dp -> SwWindowClass.Compact
                        maxWidth < 840.dp -> SwWindowClass.Medium
                        else -> SwWindowClass.Expanded
                    }
                    CompositionLocalProvider(LocalSwWindow provides cls) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.fillMaxHeight().widthIn(max = SwContentMaxWidth).fillMaxWidth()) { content() }
                        }
                    }
                }
            }
        }
    }
}

/** زمینه‌ی aurora: گرادیان عمودی + سه درخشش شعاعی آبی/سیان */
@Composable
internal fun SwBackdrop(modifier: Modifier = Modifier) {
    val p = Sw.palette
    Box(
        modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(p.auroraTop, p.auroraBottom)))
            val w = size.width
            val h = size.height
            fun glow(color: Color, cx: Float, cy: Float, r: Float) =
                drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
            glow(p.glowA, w * 0.95f, h * 0.02f, w * 1.0f)
            glow(p.glowB, w * 0.02f, h * 0.55f, w * 0.95f)
            glow(p.glowC, w * 0.85f, h * 0.98f, w * 0.9f)
        },
    )
}

/* ═════════════════════════ Glass modifiers ═════════════════════════ */

/**
 * سطح شیشه‌ای: سایه‌ی نرم + گرادیان شفاف + لبه‌ی درخشان.
 * strong = شیشه‌ی غلیظ‌تر برای نوارها/منوها که روی محتوای در حال اسکرول می‌نشینند.
 */
internal fun Modifier.swGlass(
    shape: Shape = SwShape,
    strong: Boolean = false,
    elevation: Dp = SwElevation.Card,
    selected: Boolean = false,
    tint: Boolean = false,
): Modifier {
    val p = Sw.palette
    val top = if (strong) p.glassStrongTop else p.glassTop
    val bottom = if (strong) p.glassStrongBottom else p.glassBottom
    val shadowed = if (elevation > 0.dp) {
        this.shadow(elevation, shape, clip = false, ambientColor = p.shadow.copy(alpha = 0.14f), spotColor = p.shadow.copy(alpha = 0.22f))
    } else this
    return shadowed
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .then(if (selected || tint) Modifier.background(p.accentTint) else Modifier)
        .border(
            width = if (selected) 1.5.dp else 1.dp,
            brush = if (selected) SolidColor(p.accent) else Brush.linearGradient(listOf(p.borderStart, p.borderEnd)),
            shape = shape,
        )
}

/** پنل تقریباً مات برای دیالوگ و منو (خوانایی بالا + درخشش آبی از بالا) */
internal fun Modifier.swPanel(shape: Shape = SwShapeDialog, elevation: Dp = SwElevation.Overlay): Modifier {
    val p = Sw.palette
    return this
        .shadow(elevation, shape, clip = false, ambientColor = p.shadow.copy(alpha = 0.25f), spotColor = p.shadow.copy(alpha = 0.35f))
        .clip(shape)
        .background(p.sheet)
        .background(Brush.verticalGradient(listOf(p.accent.copy(alpha = if (p.dark) 0.16f else 0.10f), Color.Transparent), endY = 420f))
        .border(1.dp, Brush.linearGradient(listOf(p.borderStart, p.borderEnd)), shape)
}

/** پس‌زمینه‌ی رنگی با گوشه‌ی هوشمند؛ جایگزین Modifier.background در صفحه‌ها */
internal fun Modifier.swBg(color: Color, shape: Shape = SwShape): Modifier = this.clip(shape).background(color)

/* ═════════════════════════ Press feedback ═════════════════════════ */

@Stable
internal class SwPressState(val source: MutableInteractionSource, private val scaleState: State<Float>) {
    val scale: Float get() = scaleState.value
}

@Composable
internal fun rememberSwPress(enabled: Boolean = true, target: Float = 0.97f): SwPressState {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed && enabled) target else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "swPress",
    )
    return remember(source, scale) { SwPressState(source, scale) }
}

internal fun Modifier.swScale(press: SwPressState): Modifier = graphicsLayer {
    scaleX = press.scale
    scaleY = press.scale
}

/* ═════════════════════════ Atoms ═════════════════════════ */

@Composable
internal fun SwText(
    text: String,
    style: TextStyle = SwType.Body,
    color: Color = Sw.Ink,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    /** null = خودکار: عددهای درون متن‌های درشت (Display/Heading) چرخ‌دار نمایش داده می‌شوند */
    animateNumbers: Boolean? = null,
) {
    val roll = animateNumbers ?: ((style.fontWeight?.weight ?: 400) >= 700)
    if (roll && canRollNumbers(text)) {
        SwRollingText(text, style, color, modifier, align)
    } else {
        Text(text, modifier = modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)
    }
}

@Composable
internal fun SwDivider(modifier: Modifier = Modifier) =
    HorizontalDivider(modifier, thickness = 1.dp, color = Sw.Hairline)

/** برچسب کپسولی؛ در حالت selected با گرادیان رنگ تأکید پر می‌شود */
@Composable
internal fun SwTag(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val fg by animateColorAsState(
        when {
            selected -> Sw.OnAccent
            !enabled -> Sw.InkMuted.copy(alpha = 0.5f)
            else -> Sw.Ink
        },
        label = "tagFg",
    )
    Box(
        modifier
            .clip(SwShapePill)
            .then(
                if (selected) Modifier.background(Sw.AccentBrush)
                else Modifier.background(Sw.AccentTint).border(1.dp, Sw.Hairline, SwShapePill)
            )
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = SwSpace.Gap, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { SwText(text, SwType.Label, fg, maxLines = 1) }
}

/** وضعیت: نقطه‌ی رنگی گرد + متن */
@Composable
internal fun SwStatus(text: String, tone: Tone) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tone.color))
        SwText(text, SwType.Label, Sw.Ink, maxLines = 1)
    }
}

internal enum class BtnKind { Primary, Secondary, Danger, Text }

@Composable
internal fun SwButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.Primary,
    enabled: Boolean = true,
) {
    val press = rememberSwPress(enabled)
    val p = Sw.palette
    val fg = when {
        !enabled -> Sw.InkMuted.copy(alpha = 0.6f)
        kind == BtnKind.Primary -> Sw.OnAccent
        kind == BtnKind.Secondary -> Sw.Ink
        kind == BtnKind.Danger -> Sw.Negative
        else -> Sw.Accent
    }
    val base = modifier
        .swScale(press)
        .heightIn(min = 44.dp)
    val surface = when {
        !enabled -> base.clip(SwShapePill).background(Sw.AccentTint).border(1.dp, Sw.Hairline, SwShapePill)
        kind == BtnKind.Primary -> base
            .shadow(8.dp, SwShapePill, clip = false, ambientColor = p.accent.copy(alpha = 0.25f), spotColor = p.accent.copy(alpha = 0.45f))
            .clip(SwShapePill)
            .background(Sw.AccentBrush)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)), SwShapePill)
        kind == BtnKind.Secondary -> base.swGlass(SwShapePill, elevation = 0.dp)
        kind == BtnKind.Danger -> base.clip(SwShapePill).background(Sw.Negative.copy(alpha = 0.10f)).border(1.dp, Sw.Negative.copy(alpha = 0.55f), SwShapePill)
        else -> base.clip(SwShapePill)
    }
    Box(
        surface
            .clickable(interactionSource = press.source, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Tight),
        contentAlignment = Alignment.Center,
    ) { SwText(text, SwType.Button, fg, maxLines = 1) }
}

@Composable
internal fun SwIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val press = rememberSwPress()
    Box(
        Modifier.size(44.dp).swScale(press).swGlass(CircleShape, elevation = 0.dp)
            .clickable(interactionSource = press.source, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = Sw.Ink, modifier = Modifier.size(22.dp)) }
}

/** نسخه‌ی مخصوص lambda انتهایی: SwCheckRow("برچسب", value) { value = it } */
@Composable
internal fun SwCheckRow(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) =
    SwCheckRow(label, checked, onChange, modifier)

@Composable
internal fun SwCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val box by animateColorAsState(if (checked) Sw.Accent else Color.Transparent, label = "checkBox")
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onChange(!checked) }.padding(vertical = SwSpace.Hair),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(box)
                .border(1.5.dp, if (checked) Sw.Accent else Sw.InkMuted.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Icons.Default.Check, null, tint = Sw.OnAccent, modifier = Modifier.size(16.dp)) }
        SwText(label, SwType.Body)
    }
}

@Composable
internal fun SwField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    mono: Boolean = false,
    error: String? = null,
    helper: String? = null,
    singleLine: Boolean = true,
    /** دکمه‌ی گفتار به متن؛ فقط برای ورودی‌های متنی (نه عددی، نه رمز/کد) نمایش داده می‌شود */
    voice: Boolean = true,
) {
    val showVoice = voice && !mono && keyboard == KeyboardType.Text
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SwSpace.Hair)) {
        SwText(label, SwType.Label, Sw.InkMuted)
        CompositionLocalProvider(LocalLayoutDirection provides if (mono) LayoutDirection.Ltr else LayoutDirection.Rtl) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = singleLine,
                shape = RoundedCornerShape(16.dp),
                isError = error != null,
                textStyle = (if (mono) SwType.Mono else SwType.Body).copy(color = Sw.Ink),
                placeholder = { SwText(placeholder, if (mono) SwType.Mono else SwType.Body, Sw.InkMuted.copy(alpha = 0.6f)) },
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                trailingIcon = if (showVoice) ({
                    SwVoiceButton(onResult = { spoken -> onChange(if (value.isBlank()) spoken else value.trimEnd() + " " + spoken) })
                }) else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Sw.Ink,
                    unfocusedTextColor = Sw.Ink,
                    errorTextColor = Sw.Ink,
                    focusedContainerColor = Sw.AccentTint,
                    unfocusedContainerColor = Sw.Paper,
                    errorContainerColor = Sw.Negative.copy(alpha = 0.08f),
                    focusedBorderColor = Sw.Accent,
                    unfocusedBorderColor = Sw.Hairline,
                    errorBorderColor = Sw.Negative,
                    cursorColor = Sw.Accent,
                ),
            )
        }
        if (error != null) SwText(error, SwType.Label, Sw.Negative)
        else if (helper != null) SwText(helper, SwType.Label, Sw.InkMuted)
    }
}

@Composable
internal fun SwProgress(ratio: Float, modifier: Modifier = Modifier, color: Color = Sw.Accent) {
    val animated by animateFloatAsState(ratio.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing), label = "swProgress")
    Box(modifier.fillMaxWidth().height(6.dp).clip(SwShapePill).background(Sw.AccentSoft)) {
        if (animated > 0f) {
            Box(
                Modifier.fillMaxWidth(animated).fillMaxHeight().clip(SwShapePill)
                    .background(if (color == Sw.Accent) Sw.AccentBrush else Brush.horizontalGradient(listOf(color, color)))
            )
        }
    }
}

@Composable
internal fun SwProgressRow(label: String, value: String, ratio: Float, color: Color = Sw.Accent) {
    Column(verticalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SwText(label, SwType.Label, Sw.InkMuted)
            SwText(value, SwType.Label, animateNumbers = true)
        }
        SwProgress(ratio, color = color)
    }
}

@Composable
internal fun SwTagRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/* ═════════════════════════ Containers ═════════════════════════ */

@Composable
internal fun SwCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tint: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val press = rememberSwPress(onClick != null, 0.985f)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.swScale(press) else Modifier)
            .swGlass(SwShape, selected = selected, tint = tint)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = press.source, indication = LocalIndication.current, onClick = onClick)
                else Modifier
            ),
        content = content,
    )
}

@Composable
internal fun SwHeader(kicker: String, title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen, vertical = SwSpace.Inset),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Sw.AccentBrush))
                    SwText(kicker, SwType.Label, Sw.InkMuted)
                }
                SwText(title, SwType.Display)
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
internal fun SwSectionTitle(title: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(vertical = SwSpace.Tight),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
            Box(Modifier.width(4.dp).height(18.dp).clip(SwShapePill).background(Sw.AccentBrush))
            SwText(title, SwType.Heading)
        }
        if (trailing != null) {
            Box(Modifier.clip(SwShapePill).background(Sw.AccentTint).padding(horizontal = SwSpace.Gap, vertical = 2.dp)) {
                SwText(trailing, SwType.Label, Sw.AccentDeep)
            }
        }
    }
}

@Composable
internal fun SwStatRow(items: List<Pair<String, String>>) {
    SwCard {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            items.forEachIndexed { i, (value, label) ->
                if (i > 0) Box(Modifier.padding(vertical = SwSpace.Gap).width(1.dp).fillMaxHeight().background(Sw.Hairline))
                Column(Modifier.weight(1f).padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText(value, SwType.Heading)
                    SwText(label, SwType.Label, Sw.InkMuted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SwEmpty(title: String, subtitle: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    SwCard(tint = true) {
        Column(
            Modifier.fillMaxWidth().padding(SwSpace.Section),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SwSpace.Tight),
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Sw.AccentTint), contentAlignment = Alignment.Center) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(Sw.AccentBrush))
            }
            SwText(title, SwType.Title, align = TextAlign.Center)
            SwText(subtitle, SwType.Small, Sw.InkMuted, align = TextAlign.Center)
            if (actionLabel != null) SwButton(actionLabel, onAction, kind = BtnKind.Secondary)
        }
    }
}

@Composable
internal fun SwFab(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = rememberSwPress()
    val p = Sw.palette
    Row(
        modifier.swScale(press)
            .shadow(12.dp, SwShapePill, clip = false, ambientColor = p.accent.copy(alpha = 0.3f), spotColor = p.accent.copy(alpha = 0.5f))
            .clip(SwShapePill).background(Sw.AccentBrush)
            .clickable(interactionSource = press.source, indication = LocalIndication.current, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Tight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight),
    ) {
        Icon(icon, null, tint = Sw.OnAccent, modifier = Modifier.size(20.dp))
        SwText(text, SwType.Button, Sw.OnAccent)
    }
}

@Composable
internal fun SwSegmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .swGlass(SwShapePill, elevation = 0.dp).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            val fg by animateColorAsState(if (sel) Sw.OnAccent else Sw.InkMuted, label = "segFg")
            Box(
                Modifier.then(if (fill) Modifier.weight(1f) else Modifier)
                    .heightIn(min = 36.dp)
                    .clip(SwShapePill)
                    .then(if (sel) Modifier.background(Sw.AccentBrush) else Modifier)
                    .clickable { onSelect(i) }
                    .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Tight),
                contentAlignment = Alignment.Center,
            ) { SwText(o, SwType.Label, fg, maxLines = 1) }
        }
    }
}

/** نسخه‌ی کوتاه: SwSegmented(options, selected) { index -> … } یا با تابع به‌عنوان آرگومان سوم */
@Composable
internal fun SwSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    SwSegmented(options, selected, Modifier, false, onSelect)

@Composable
internal fun SwTabs(tabs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SwSpace.Screen, vertical = SwSpace.Tight),
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { (id, label) ->
            val sel = id == selected
            val fg by animateColorAsState(if (sel) Sw.OnAccent else Sw.InkMuted, label = "tabFg")
            Box(
                Modifier.heightIn(min = 36.dp)
                    .clip(SwShapePill)
                    .then(if (sel) Modifier.background(Sw.AccentBrush) else Modifier.background(Sw.AccentTint))
                    .clickable { onSelect(id) }
                    .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Tight),
                contentAlignment = Alignment.Center,
            ) { SwText(label, SwType.Label, fg, maxLines = 1) }
        }
    }
}

internal data class NavItem(val label: String, val icon: ImageVector)

@Composable
internal fun SwBottomNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    SwNavBar(
        entries = items.mapIndexed { i, it -> SwNavEntry(i.toString(), it.label, it.icon) },
        selectedId = selected.toString(),
        onSelect = { onSelect(it.toInt()) },
        modifier = modifier,
    )
}

/* ═════════════════════════ Floating navigation (مشترک بین هر سه پنل) ═════════════════════════ */

internal data class SwNavEntry(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badge: Int = 0,
    /** تب اصلی (مثلاً «خانه»): نشانگر انتخاب‌شده با گرادیان پر می‌شود */
    val emphasized: Boolean = false,
)

@Composable
internal fun SwNavBar(
    entries: List<SwNavEntry>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = SwSpace.Screen, vertical = SwSpace.Gap)
            .fillMaxWidth()
            .height(SwSpace.NavHeight)
            .swGlass(SwShapePill, strong = true, elevation = SwElevation.Bar)
            .padding(horizontal = SwSpace.Tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEach { e ->
            val sel = e.id == selectedId
            val fg by animateColorAsState(
                when {
                    sel && e.emphasized -> Sw.OnAccent
                    sel -> Sw.Accent
                    else -> Sw.InkMuted
                },
                label = "navFg",
            )
            val press = rememberSwPress(true, 0.94f)
            Column(
                Modifier.weight(1f).fillMaxHeight().swScale(press)
                    .clip(SwShapePill)
                    .clickable(interactionSource = press.source, indication = LocalIndication.current) { onSelect(e.id) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box {
                    Box(
                        Modifier.width(56.dp).height(30.dp).clip(SwShapePill)
                            .then(
                                when {
                                    sel && e.emphasized -> Modifier.background(Sw.AccentBrush)
                                    sel -> Modifier.background(Sw.AccentSoft)
                                    else -> Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(e.icon, e.label, tint = fg, modifier = Modifier.size(22.dp))
                    }
                    if (e.badge > 0) SwBadge(e.badge, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-4).dp))
                }
                SwText(e.label, SwType.Label, if (sel) Sw.Accent else Sw.InkMuted, maxLines = 1)
            }
        }
    }
}

/* ═════════════════════════ Overlays ═════════════════════════ */

/**
 * باتم‌شیت شناور: از چپ، راست و پایین به لبه‌ی صفحه نمی‌چسبد و کاملاً معلق است.
 * کانتینر خود شیت شفاف است و پنل شیشه‌ای ۲۸dp با حاشیه‌ی ۱۶dp از هر سه طرف (بالاتر از نوار ناوبری/کیبورد) می‌نشیند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        scrimColor = Sw.palette.scrim,
        shape = RoundedCornerShape(0.dp),
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val maxPanel = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
            Box(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = SwSpace.Screen)
                    .padding(bottom = SwSpace.Screen),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = maxPanel).swPanel(SwShapeDialog)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Box(Modifier.fillMaxWidth().padding(top = SwSpace.Gap, bottom = SwSpace.Tight), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(40.dp).height(5.dp).clip(SwShapePill).background(Sw.AccentBrush))
                    }
                    if (title != null) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = SwSpace.Screen).padding(bottom = SwSpace.Gap),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SwText(title, SwType.Heading)
                            if (subtitle != null) SwText(subtitle, SwType.Label, Sw.Accent)
                        }
                    }
                    content()
                    Spacer(Modifier.height(SwSpace.Inset))
                }
            }
        }
    }
}

/**
 * دیالوگ سفارشی: پنل شیشه‌ای ۲۸dp، ورود با مقیاس+محوشدگی، سرتیتر با دکمه‌ی بستن گرد،
 * بدنه‌ی اسکرول‌پذیر با سقف ارتفاع ۷۰٪ صفحه.
 */
@Composable
internal fun SwDialog(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) { appear.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
            val maxBody = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
            Box(Modifier.fillMaxWidth().imePadding(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .graphicsLayer {
                            alpha = appear.value
                            val s = 0.92f + 0.08f * appear.value
                            scaleX = s
                            scaleY = s
                        }
                        .padding(SwSpace.Section)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .swPanel(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = SwSpace.Inset + 4.dp, end = SwSpace.Gap, top = SwSpace.Gap, bottom = SwSpace.Tight),
                        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SwText(title, SwType.Heading)
                            if (subtitle != null) SwText(subtitle, SwType.Label, Sw.Accent)
                        }
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Sw.AccentTint).clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Close, "بستن", tint = Sw.Ink, modifier = Modifier.size(18.dp)) }
                    }
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = maxBody).verticalScroll(rememberScrollState())
                            .padding(horizontal = SwSpace.Inset + 4.dp).padding(top = SwSpace.Tight, bottom = SwSpace.Inset + 4.dp),
                        verticalArrangement = Arrangement.spacedBy(SwSpace.Gap),
                        content = content,
                    )
                }
            }
        }
    }
}

/**
 * دیالوگ هشدار/تأیید: نشان گرد بالا، عنوان و پیام وسط‌چین، دو دکمه‌ی هم‌عرض.
 * holdToConfirm = دکمه‌ی تأیید «نگه‌داشتنی» است: با نگه داشتن، دکمه‌ی انصراف نرم محو و جمع می‌شود و
 * دکمه‌ی تأیید در لحظه‌ی آخر کل نوار را پر می‌کند؛ رها کردن زودهنگام همه‌چیز را به حالت اول برمی‌گرداند.
 */
@Composable
internal fun SwAlertDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = "انصراف",
    tone: Tone = Tone.Negative,
    icon: ImageVector = Icons.Default.Warning,
    holdToConfirm: Boolean = false,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val appear = remember { Animatable(0f) }
            LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 380f)) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .graphicsLayer {
                            alpha = appear.value.coerceIn(0f, 1f)
                            val s = 0.85f + 0.15f * appear.value
                            scaleX = s
                            scaleY = s
                        }
                        .padding(SwSpace.Section)
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .swPanel()
                        .padding(SwSpace.Inset + 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SwSpace.Gap),
                ) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(tone.color.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(tone.color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = tone.color, modifier = Modifier.size(24.dp))
                        }
                    }
                    SwText(title, SwType.Heading, align = TextAlign.Center)
                    SwText(message, SwType.Body, Sw.InkMuted, align = TextAlign.Center)
                    if (holdToConfirm) {
                        SwText("برای تأیید، دکمه‌ی «$confirmLabel» را نگه دارید", SwType.Label, tone.color, align = TextAlign.Center)
                    }
                    Spacer(Modifier.height(SwSpace.Hair))
                    if (holdToConfirm) {
                        SwHoldActionRow(confirmLabel, dismissLabel, onDismiss, onConfirm, tone)
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                            if (dismissLabel != null) SwButton(dismissLabel, onDismiss, Modifier.weight(1f), BtnKind.Secondary)
                            SwButton(confirmLabel, onConfirm, Modifier.weight(1f), if (tone == Tone.Negative) BtnKind.Danger else BtnKind.Primary)
                        }
                    }
                }
            }
        }
    }
}

private const val HOLD_MS = 1100

/**
 * ردیف دکمه‌ها برای تأیید با نگه‌داشتن. پیشرفت p از ۰ تا ۱:
 * - دکمه‌ی انصراف با وزن (۱−p) کوچک و با محوشدگی ناپدید می‌شود،
 * - دکمه‌ی تأیید با رنگ لحن از ابتدای نوار پر می‌شود و در p=۱ کل عرض را گرفته است.
 */
@Composable
private fun SwHoldActionRow(
    confirmLabel: String,
    dismissLabel: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    tone: Tone,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var done by remember { mutableStateOf(false) }
    val p = progress.value
    val color = tone.color
    val pill = SwShapePill
    val textColor = lerp(color, Color.White, ((p - 0.25f) / 0.5f).coerceIn(0f, 1f))

    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        if (dismissLabel != null) {
            val w = (1f - p).coerceAtLeast(0.0001f)
            Box(
                Modifier.weight(w).graphicsLayer { alpha = (1f - p * 1.8f).coerceIn(0f, 1f) }.clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                SwButton(dismissLabel, { if (p == 0f) onDismiss() }, Modifier.fillMaxWidth(), BtnKind.Secondary, enabled = p == 0f)
            }
            Spacer(Modifier.width(SwSpace.Tight * (1f - p)))
        }
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .graphicsLayer {
                    val s = 1f + 0.02f * p
                    scaleX = s
                    scaleY = s
                }
                .clip(pill)
                .background(color.copy(alpha = 0.10f))
                .border(1.dp, color.copy(alpha = 0.55f), pill)
                .semantics { onClick(label = confirmLabel) { if (!done) { done = true; onConfirm() }; true } }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            if (done) return@detectTapGestures
                            val job = scope.launch {
                                progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                                if (!done) {
                                    done = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConfirm()
                                }
                            }
                            tryAwaitRelease()
                            if (!done) {
                                job.cancel()
                                scope.launch { progress.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // پرشدن از ابتدای نوار
            Box(
                Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(p.coerceIn(0f, 1f)).background(color),
            )
            SwText(confirmLabel, SwType.Button, textColor, maxLines = 1, animateNumbers = false)
        }
    }
}

/* ═════════════════════════ Menu ═════════════════════════ */

/** منوی کشویی شیشه‌ای (جایگزین DropdownMenu خام) */
@Composable
internal fun SwMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier.widthIn(min = 200.dp),
        shape = RoundedCornerShape(20.dp),
        containerColor = Sw.Sheet,
        tonalElevation = 0.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, Sw.BorderBrush),
        content = content,
    )
}

@Composable
internal fun SwMenuItem(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val color = when {
        danger -> Sw.Negative
        selected -> Sw.Accent
        else -> Sw.Ink
    }
    DropdownMenuItem(
        text = { SwText(label, SwType.Body, color, maxLines = 1) },
        onClick = onClick,
        trailingIcon = if (selected) ({ Icon(Icons.Default.Check, null, tint = Sw.Accent, modifier = Modifier.size(18.dp)) }) else null,
        modifier = Modifier.padding(horizontal = SwSpace.Hair),
    )
}

/* ═════════════════════════ Toast ═════════════════════════ */

/** میزبان پیام کوتاه با ظاهر شیشه‌ای (جایگزین Snackbar پیش‌فرض) */
@Composable
internal fun SwToastHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data -> SwToast(data.visuals.message) }
}

@Composable
private fun SwToast(message: String) {
    Row(
        Modifier.padding(horizontal = SwSpace.Screen).widthIn(max = 480.dp)
            .swGlass(SwShapePill, strong = true, elevation = SwElevation.Bar)
            .padding(horizontal = SwSpace.Inset, vertical = SwSpace.Gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SwSpace.Gap),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Sw.AccentBrush))
        SwText(message, SwType.Small, Sw.Ink, Modifier.weight(1f, fill = false))
    }
}

/* ═════════════════════════ Appearance picker ═════════════════════════ */

/** انتخاب ظاهر برنامه (خودکار / روشن / تاریک)؛ در صفحه‌ی تنظیمات/حساب هر سه پنل استفاده می‌شود */
@Composable
internal fun SwThemeModeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    SwCard(modifier) {
        Column(Modifier.padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwText("ظاهر برنامه", SwType.Title)
                SwText("روشن، تاریک یا هماهنگ با تنظیم گوشی", SwType.Small, Sw.InkMuted)
            }
            SwSegmented(
                options = SwThemeMode.entries.map { it.label },
                selected = SwThemeStore.mode.ordinal,
                onSelect = { SwThemeStore.set(context, SwThemeMode.entries[it]) },
                fill = true,
            )
        }
    }
}

/** قرار دادن فرزند در نقطه‌ای نسبی (۰..۱) از والد؛ برای گراف شعاعی */
internal fun Modifier.centerAt(fx: Float, fy: Float) = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        p.place(
            (constraints.maxWidth * fx - p.width / 2f).toInt(),
            (constraints.maxHeight * fy - p.height / 2f).toInt(),
        )
    }
}

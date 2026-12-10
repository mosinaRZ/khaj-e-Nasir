package com.example.andisheh.core.designsystem

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/* ═════════════════════════ اندازه‌ی فونت ═════════════════════════
 * کاربر با یک نوار، اندازه‌ی نوشته‌ی کل برنامه را تغییر می‌دهد. SwissTheme این ضریب را روی fontScale
 * همه‌ی صفحه‌ها (شامل دیالوگ و شیت) اعمال می‌کند؛ پس تغییر در همه‌جا دیده می‌شود.
 */

internal object SwFontStore {
    const val MIN = 0.85f
    const val MAX = 1.35f
    const val STEPS = 9          // ۱۱ حالت: ۸۵٪ تا ۱۳۵٪ با گام ۵٪
    const val BASE_SP = 14       // اندازه‌ی متن اصلی در ۱۰۰٪

    var scale: Float by mutableFloatStateOf(1f)
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.applicationContext.getSharedPreferences("sw_theme", Context.MODE_PRIVATE).getFloat("font_scale", 1f)
        scale = snap(saved)
    }

    fun set(context: Context, value: Float) {
        scale = snap(value)
        context.applicationContext.getSharedPreferences("sw_theme", Context.MODE_PRIVATE).edit().putFloat("font_scale", scale).apply()
    }

    fun snap(v: Float): Float = ((v.coerceIn(MIN, MAX) * 20f).roundToInt() / 20f)
}

/** ضریب نهایی: ضریب سیستم (حداکثر ۱.۳) × انتخاب کاربر */
internal fun swEffectiveFontScale(systemScale: Float, user: Float): Float =
    (systemScale.coerceAtMost(1.3f) * user).coerceIn(0.7f, 1.7f)

/** کارت اندازه‌ی فونت: نوار، عدد اندازه و پیش‌نمایش زنده */
@Composable
internal fun SwFontSizeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val systemScale = context.resources.configuration.fontScale
    val committed = SwFontStore.scale
    var pending by remember { mutableFloatStateOf(committed) }
    LaunchedEffect(committed) { pending = committed }

    val sizeNumber = (SwFontStore.BASE_SP * pending).roundToInt()
    val percent = (pending * 100).roundToInt()
    val base = LocalDensity.current
    val previewDensity = Density(base.density, swEffectiveFontScale(systemScale, pending))

    SwCard(modifier) {
        Column(Modifier.padding(SwSpace.Inset), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SwText("اندازه‌ی نوشته", SwType.Title)
                    SwText("نوار را بکشید؛ پیش‌نمایش همان لحظه تغییر می‌کند", SwType.Small, Sw.InkMuted)
                }
                Column(horizontalAlignment = Alignment.End) {
                    SwText(sizeNumber.fa(), SwType.Display.copy(fontSize = 26.sp), Sw.Accent, animateNumbers = false)
                    SwText("${percent.fa()}٪", SwType.Label, Sw.InkMuted, animateNumbers = false)
                }
            }

            // نوار: «آ» کوچک در ابتدا، «آ» بزرگ در انتها
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight)) {
                SwText("آ", SwType.Label, Sw.InkMuted, animateNumbers = false)
                Slider(
                    value = pending,
                    onValueChange = { pending = SwFontStore.snap(it) },
                    onValueChangeFinished = { SwFontStore.set(context, pending) },
                    valueRange = SwFontStore.MIN..SwFontStore.MAX,
                    steps = SwFontStore.STEPS,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Sw.Accent,
                        activeTrackColor = Sw.Accent,
                        inactiveTrackColor = Sw.AccentSoft,
                        activeTickColor = Sw.OnAccent.copy(alpha = 0.6f),
                        inactiveTickColor = Sw.Accent.copy(alpha = 0.45f),
                    ),
                )
                SwText("آ", SwType.Heading, Sw.InkMuted, animateNumbers = false)
            }

            // پیش‌نمایش زنده: فقط این بخش با مقدار در حال کشیدن مقیاس می‌شود
            CompositionLocalProvider(LocalDensity provides previewDensity) {
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape).swBg(Sw.AccentTint).border(1.dp, Sw.Hairline, shape).padding(SwSpace.Inset),
                    verticalArrangement = Arrangement.spacedBy(SwSpace.Tight),
                ) {
                    SwText("پیش‌نمایش", SwType.Label, Sw.Accent, animateNumbers = false)
                    SwText("نمره‌ی میانگین شما", SwType.Heading, animateNumbers = false)
                    SwText("امروز ۳ کلاس دارید و ۱۲۸ نمره ثبت شده است. این متن نشان می‌دهد نوشته‌های برنامه با این اندازه چگونه دیده می‌شوند.", SwType.Body, animateNumbers = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(SwSpace.Tight), verticalAlignment = Alignment.CenterVertically) {
                        SwTag("۱۸٫۵", selected = true)
                        SwTag("حضور ۹۶٪")
                        SwText("۱۴۰۵/۰۹/۱۹", SwType.Small, Sw.InkMuted, animateNumbers = false)
                    }
                }
            }

            if (percent != 100) {
                Box(
                    Modifier.clip(SwShapePill).clickable {
                        pending = 1f
                        SwFontStore.set(context, 1f)
                    }.padding(horizontal = SwSpace.Gap, vertical = SwSpace.Tight)
                ) { SwText("بازگشت به اندازه‌ی پیش‌فرض", SwType.Label, Sw.Accent, animateNumbers = false) }
            }
        }
    }
}

/** بخش «ظاهر» تنظیمات: حالت روشن/تاریک + اندازه‌ی فونت */
@Composable
internal fun SwAppearanceSection(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SwSpace.Gap)) {
        SwThemeModeCard()
        SwFontSizeCard()
    }
}

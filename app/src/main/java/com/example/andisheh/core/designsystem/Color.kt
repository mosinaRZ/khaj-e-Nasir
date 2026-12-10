package com.example.andisheh.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/* ═════════════════════════ رنگ‌های برنامه ═════════════════════════
 * هویت رنگی: «آبی الکتریسیته‌ی مایل به سیان» برای هر دو حالت روشن و تاریک.
 * - Light: آبی الکتریکی (۰۰۶۹D4) با کانتینرهای یخیِ سیانی روی زمینه‌ی روشن آبی‌سفید
 * - Dark : سیان-آبی نئونی (۴DC8FF) روی زمینه‌ی نیمه‌شب آبی-سیان
 * تمام رنگ‌های اپ از همین‌جا می‌آیند: ColorScheme متریال برای کامپوننت‌های سیستمی و
 * SwPalette (توکن‌های Sw) برای کامپوننت‌های سفارشی شیشه‌ای.
 */

/* ───────────── Light ───────────── */
val LightColorScheme = lightColorScheme(
    // 🔵 اصلی: آبی الکتریکی
    primary = Color(0xFF0069D4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE9FF),   // کانتینر یخیِ مایل به سیان
    onPrimaryContainer = Color(0xFF001D36),

    // 🩵 دوم: سیان عمیق (برای هایلایت‌ها و گرادیان)
    secondary = Color(0xFF00829B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBDF1FF),
    onSecondaryContainer = Color(0xFF001F28),

    // 🟠 سوم: رنگ مکمل برای هشدار
    tertiary = Color(0xFFA85B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB8),
    onTertiaryContainer = Color(0xFF2C1600),

    // 🔴 خطا
    error = Color(0xFFD92D20),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    // 📱 پس‌زمینه و سطح: سفیدِ یخی با ته‌رنگ آبی
    background = Color(0xFFEAF6FF),
    onBackground = Color(0xFF06182B),
    surface = Color(0xFFF3FAFF),
    onSurface = Color(0xFF06182B),
    surfaceVariant = Color(0xFFD9E8F4),
    onSurfaceVariant = Color(0xFF3D5469),

    outline = Color(0xFF6B8296),
    outlineVariant = Color(0xFFBCD2E2),

    inverseSurface = Color(0xFF10283B),
    inverseOnSurface = Color(0xFFE8F3FC),
    inversePrimary = Color(0xFF8FD0FF),

    surfaceDim = Color(0xFFD3E3EE),
    surfaceBright = Color(0xFFF3FAFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF6FC),
    surfaceContainer = Color(0xFFE6F1F9),
    surfaceContainerHigh = Color(0xFFDFEBF4),
    surfaceContainerHighest = Color(0xFFD8E5EF),
)

/* ───────────── Dark ───────────── */
val DarkColorScheme = darkColorScheme(
    // 🔵 اصلی: سیان-آبی نئونی
    primary = Color(0xFF4DC8FF),
    onPrimary = Color(0xFF00344D),
    primaryContainer = Color(0xFF004C70),
    onPrimaryContainer = Color(0xFFC6E9FF),

    secondary = Color(0xFF5FE1F2),
    onSecondary = Color(0xFF00363E),
    secondaryContainer = Color(0xFF004F5B),
    onSecondaryContainer = Color(0xFFBDF3FF),

    tertiary = Color(0xFFFFB86B),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3B00),
    onTertiaryContainer = Color(0xFFFFDDB8),

    error = Color(0xFFFF8A7E),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    // 🌌 زمینه‌ی نیمه‌شب آبی-سیان
    background = Color(0xFF050E18),
    onBackground = Color(0xFFE2EEF8),
    surface = Color(0xFF0A1826),
    onSurface = Color(0xFFE2EEF8),
    surfaceVariant = Color(0xFF1D3346),
    onSurfaceVariant = Color(0xFFA9BFD1),

    outline = Color(0xFF6F879A),
    outlineVariant = Color(0xFF2A4256),

    inverseSurface = Color(0xFFE2EEF8),
    inverseOnSurface = Color(0xFF10283B),
    inversePrimary = Color(0xFF0069D4),

    surfaceDim = Color(0xFF050E18),
    surfaceBright = Color(0xFF1A2F42),
    surfaceContainerLowest = Color(0xFF030A12),
    surfaceContainerLow = Color(0xFF0A1826),
    surfaceContainer = Color(0xFF0F2030),
    surfaceContainerHigh = Color(0xFF152A3C),
    surfaceContainerHighest = Color(0xFF1C3347),
)

/* ═════════════════════════ توکن‌های Sw (شیشه‌ی مایع) ═════════════════════════ */

@Immutable
internal class SwPalette(
    val dark: Boolean,
    // برند
    val accent: Color,          // آبی الکتریکی / سیان نئونی (متن، آیکون، پر)
    val accentDeep: Color,      // نسخه‌ی عمیق‌تر برای متن روی تینت
    val accentGlow: Color,      // سیان روشن برای گرادیان و درخشش
    val onAccent: Color,
    val accentTint: Color,      // زمینه‌ی کم‌رنگ شفاف
    val accentSoft: Color,      // مسیر (track) و پرکننده‌ی نرم
    // متن و خط
    val ink: Color,
    val inkMuted: Color,
    val hairline: Color,
    // سطح‌ها
    val base: Color,            // زمینه‌ی کاملاً مات صفحه
    val glassTop: Color,        // سطح شیشه‌ای (کارت)
    val glassBottom: Color,
    val glassStrongTop: Color,  // شیشه‌ی غلیظ‌تر (نوارها، منو، شیت)
    val glassStrongBottom: Color,
    val sheet: Color,           // پس‌زمینه‌ی تقریباً مات شیت/دیالوگ
    val borderStart: Color,     // درخشش لبه‌ی شیشه
    val borderEnd: Color,
    val shadow: Color,
    val scrim: Color,
    // «قهرمان»: سطح همیشه تیره با متن سفید
    val heroStart: Color,
    val heroEnd: Color,
    // معنایی
    val positive: Color,
    val caution: Color,
    val negative: Color,
    // زمینه‌ی aurora
    val auroraTop: Color,
    val auroraBottom: Color,
    val glowA: Color,
    val glowB: Color,
    val glowC: Color,
    val scheme: androidx.compose.material3.ColorScheme,
)

internal val SwLightPalette = SwPalette(
    dark = false,
    accent = Color(0xFF0069D4),
    accentDeep = Color(0xFF00468F),
    accentGlow = Color(0xFF00B8E6),
    onAccent = Color.White,
    accentTint = Color(0xFF0069D4).copy(alpha = 0.09f),
    accentSoft = Color(0xFF0069D4).copy(alpha = 0.18f),
    ink = Color(0xFF06182B),
    inkMuted = Color(0xFF4A6176),
    hairline = Color(0xFF0B3A66).copy(alpha = 0.14f),
    base = Color(0xFFEAF6FF),
    glassTop = Color.White.copy(alpha = 0.74f),
    glassBottom = Color.White.copy(alpha = 0.52f),
    glassStrongTop = Color.White.copy(alpha = 0.92f),
    glassStrongBottom = Color(0xFFF1F9FF).copy(alpha = 0.86f),
    sheet = Color(0xFFF4FAFF).copy(alpha = 0.97f),
    borderStart = Color.White.copy(alpha = 0.95f),
    borderEnd = Color(0xFF0069D4).copy(alpha = 0.16f),
    shadow = Color(0xFF0A4A8C),
    scrim = Color(0xFF021223).copy(alpha = 0.42f),
    heroStart = Color(0xFF0B2E57),
    heroEnd = Color(0xFF065A86),
    positive = Color(0xFF0B8A62),
    caution = Color(0xFFB45309),
    negative = Color(0xFFD92D20),
    auroraTop = Color(0xFFE4F4FF),
    auroraBottom = Color(0xFFF2F8FF),
    glowA = Color(0xFF00C2FF).copy(alpha = 0.34f),
    glowB = Color(0xFF2F6BFF).copy(alpha = 0.22f),
    glowC = Color(0xFF00E0D0).copy(alpha = 0.18f),
    scheme = LightColorScheme,
)

internal val SwDarkPalette = SwPalette(
    dark = true,
    accent = Color(0xFF4DC8FF),
    accentDeep = Color(0xFF8FDBFF),
    accentGlow = Color(0xFF1FA2FF),
    onAccent = Color(0xFF00283D),
    accentTint = Color(0xFF4DC8FF).copy(alpha = 0.12f),
    accentSoft = Color(0xFF4DC8FF).copy(alpha = 0.22f),
    ink = Color(0xFFE6F1FA),
    inkMuted = Color(0xFF9DB4C6),
    hairline = Color.White.copy(alpha = 0.13f),
    base = Color(0xFF050E18),
    glassTop = Color.White.copy(alpha = 0.11f),
    glassBottom = Color.White.copy(alpha = 0.055f),
    glassStrongTop = Color(0xFF16293B).copy(alpha = 0.94f),
    glassStrongBottom = Color(0xFF0E1E2E).copy(alpha = 0.92f),
    sheet = Color(0xFF0C1B2A).copy(alpha = 0.98f),
    borderStart = Color.White.copy(alpha = 0.26f),
    borderEnd = Color(0xFF4DC8FF).copy(alpha = 0.10f),
    shadow = Color.Black,
    scrim = Color.Black.copy(alpha = 0.6f),
    heroStart = Color(0xFF0D3F6B),
    heroEnd = Color(0xFF0A6C94),
    positive = Color(0xFF3DDC97),
    caution = Color(0xFFFFB454),
    negative = Color(0xFFFF7A6E),
    auroraTop = Color(0xFF061523),
    auroraBottom = Color(0xFF040C15),
    glowA = Color(0xFF00B8FF).copy(alpha = 0.26f),
    glowB = Color(0xFF2F6BFF).copy(alpha = 0.22f),
    glowC = Color(0xFF00E0D0).copy(alpha = 0.10f),
    scheme = DarkColorScheme,
)

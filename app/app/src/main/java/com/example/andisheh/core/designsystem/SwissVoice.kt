package com.example.andisheh.core.designsystem

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* ═════════════════════════ Voice input (گفتار به متن) ═════════════════════════
 * از RecognizerIntent سیستم استفاده می‌کند: نیازی به مجوز میکروفون در برنامه نیست و
 * اگر سرویس تشخیص گفتار روی گوشی نباشد، دکمه اصلاً نمایش داده نمی‌شود.
 */

/** آیکون میکروفون (بدون وابستگی به material-icons-extended) */
@Composable
internal fun SwMicIcon(tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        // بدنه‌ی کپسولی
        drawRoundRect(
            tint,
            topLeft = Offset(w * 0.37f, h * 0.06f),
            size = Size(w * 0.26f, h * 0.5f),
            cornerRadius = CornerRadius(w * 0.13f),
        )
        // قاب U شکل
        drawArc(
            tint, 0f, 180f, false,
            topLeft = Offset(w * 0.22f, h * 0.24f),
            size = Size(w * 0.56f, h * 0.5f),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        // پایه
        drawLine(tint, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.92f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.92f), Offset(w * 0.64f, h * 0.92f), stroke, StrokeCap.Round)
    }
}

/**
 * دکمه‌ی گفتار به متن. با لمس، پنجره‌ی تشخیص گفتار سیستم باز می‌شود و متن شنیده‌شده به onResult می‌رسد.
 * برای ورودی‌های عددی/رمز استفاده نکنید.
 */
@Composable
internal fun SwVoiceButton(
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier,
    language: String = "fa-IR",
) {
    val context = LocalContext.current
    val intent = remember(language) {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "صحبت کنید…")
        }
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) onResult(spoken.trim())
        }
    }
    if (!available) return
    val press = rememberSwPress(true, 0.9f)
    Box(
        modifier.size(40.dp).swScale(press).clip(CircleShape).background(Sw.AccentTint)
            .clickable(
                interactionSource = press.source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "ورود متن با صدا",
            ) { launcher.launch(intent) },
        contentAlignment = Alignment.Center,
    ) { SwMicIcon(Sw.Accent) }
}

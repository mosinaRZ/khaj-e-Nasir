package com.example.andisheh.feature.comms.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwCard
import com.example.andisheh.core.designsystem.SwDivider
import com.example.andisheh.core.designsystem.SwEmpty
import com.example.andisheh.core.designsystem.SwField
import com.example.andisheh.core.designsystem.SwHeader
import com.example.andisheh.core.designsystem.SwSegmented
import com.example.andisheh.core.designsystem.SwStatRow
import com.example.andisheh.core.designsystem.SwStatus
import com.example.andisheh.core.designsystem.SwTag
import com.example.andisheh.core.designsystem.SwTagRow
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.Tone
import com.example.andisheh.core.designsystem.fa
import com.example.andisheh.core.designsystem.normalizeFa
import com.example.andisheh.core.model.log
import com.example.andisheh.feature.comms.model.ChatMessage
import com.example.andisheh.feature.comms.model.ChatThread
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.ThreadKind
import com.example.andisheh.feature.security.model.agoLabel
import com.example.andisheh.feature.security.model.fmtWhen
import com.example.andisheh.navigation.FeatureCatalog
import com.example.andisheh.core.designsystem.swBg

/* ═════════════════════════ نظارت بر گفتگوها ═════════════════════════
 * (FeatureCatalog: m.monitor — روی نوار شناور، تب «گفتگو»)
 * ─ فقط‌خواندنی است؛ اقدام‌ها: پنهان‌کردن پیام، هشدار به فرستنده، بی‌صدا کردن گفتگو، بازبینی
 * ─ هر بار باز شدن یک گفتگو و هر اقدام، در Audit log (دسته‌ی «ارتباطات») ثبت می‌شود
 */

@Composable
internal fun ChatMonitorScreen(comms: CommsStore, modifier: Modifier = Modifier) {
    var openId by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = openId != null) { openId = null }
    val thread = comms.threads.firstOrNull { it.id == openId }
    Box(modifier.fillMaxSize()) {
        if (thread != null) ThreadView(comms, thread) { openId = null }
        else ThreadList(comms) { openId = it }
    }
}

/* ═════════════════════════ فهرست ═════════════════════════ */

@Composable
private fun ThreadList(comms: CommsStore, onOpen: (String) -> Unit) {
    val toast = LocalToast.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var newWord by remember { mutableStateOf("") }
    var wordError by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }

    val q = normalizeFa(query).trim()
    val list = comms.threads.filter { t ->
        val kindOk = when (filter) {
            1 -> comms.needsReview(t)
            2 -> t.kind == ThreadKind.COURSE
            3 -> t.kind == ThreadKind.DIRECT
            else -> true
        }
        val textOk = q.isEmpty() ||
            normalizeFa(comms.titleOf(t)).contains(q) ||
            t.messages.any { normalizeFa(it.text).contains(q) }
        kindOk && textOk
    }.sortedWith(compareByDescending<ChatThread> { comms.needsReview(it) }.thenByDescending { it.last?.time })

    Column(Modifier.fillMaxSize()) {
        SwHeader("ارتباطات", "نظارت بر گفتگوها")
        Box(Modifier.weight(1f)) {
            CmList {
                item {
                    SwStatRow(
                        listOf(
                            comms.threads.size.fa() to "گفتگو",
                            comms.reviewCount.fa() to "نیازمند بازبینی",
                            comms.threads.sumOf { t -> t.messages.count { it.hidden } }.fa() to "پیام پنهان‌شده",
                        )
                    )
                }
                item {
                    SwCard(tint = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SwStatus("نظارت فقط‌خواندنی و ثبت‌شده", Tone.Accent)
                            SwText(
                                "مشاهده‌ی هر گفتگو و اقدام‌های شما (پنهان‌کردن، هشدار، بی‌صدا) در گزارش تغییرات ثبت می‌شود.",
                                SwType.Small, Sw.InkMuted,
                            )
                        }
                    }
                }
                item { SwField("جستجو در گفتگوها", query, { query = it }, placeholder = "نام، دوره یا بخشی از متن") }
                item { SwSegmented(listOf("همه", "نیازمند بازبینی", "گروه دوره", "خصوصی"), filter) { filter = it } }
                if (list.isEmpty()) item { SwEmpty("گفتگویی پیدا نشد", "فیلتر یا عبارت جستجو را تغییر دهید.") }
                items(list, key = { it.id }) { t ->
                    val last = t.last
                    val flagged = comms.flaggedCount(t)
                    val review = comms.needsReview(t)
                    SwCard(selected = review, onClick = { onOpen(t.id) }) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    SwText(comms.titleOf(t), SwType.Title, maxLines = 1)
                                    SwText("${t.kind.label} · ${t.memberIds.size.fa()} عضو", SwType.Small, Sw.InkMuted)
                                }
                                when {
                                    review -> SwStatus("نیازمند بازبینی", Tone.Negative)
                                    t.muted -> SwStatus("بی‌صدا", Tone.Caution)
                                    t.reviewed -> SwStatus("بازبینی‌شده", Tone.Positive)
                                    else -> SwStatus("بدون مورد", Tone.Neutral)
                                }
                            }
                            if (last != null) SwText(
                                "${comms.nameOf(last.senderId)}: " + if (last.hidden) "پیام پنهان شده است" else last.text,
                                SwType.Small, Sw.InkMuted, maxLines = 2,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                SwText(last?.let { agoLabel(it.time) } ?: "—", SwType.Label, Sw.InkMuted)
                                if (flagged > 0) SwText("${flagged.fa()} پیام نشان‌دار", SwType.Label, Sw.Negative)
                            }
                        }
                    }
                }

                cmBlock("کلمات نشان‌دار", "${comms.blockedWords.size.fa()} کلمه") {
                    SwText("پیام‌هایی که این کلمات را دارند خودکار نشان‌دار می‌شوند. برای حذف، روی کلمه بزنید.", SwType.Label, Sw.InkMuted)
                    if (comms.blockedWords.isEmpty()) SwText("کلمه‌ای تعریف نشده است.", SwType.Label, Sw.InkMuted)
                    else SwTagRow { comms.blockedWords.forEach { w -> SwTag(w) { removing = w } } }
                    SwField("افزودن کلمه", newWord, { newWord = it; wordError = null }, error = wordError, placeholder = "مثلاً شماره حساب")
                    SwButton(
                        "افزودن",
                        {
                            val err = comms.addBlockedWord(newWord)
                            if (err != null) wordError = err else { toast("کلمه اضافه شد"); newWord = "" }
                        },
                        Modifier.fillMaxWidth(), BtnKind.Secondary, enabled = newWord.isNotBlank(),
                    )
                }
            }
        }
    }

    removing?.let { w ->
        CmConfirm("حذف کلمه", "کلمه‌ی «$w» از فهرست نشان‌دار حذف شود؟", "حذف", { removing = null }) {
            comms.removeBlockedWord(w)
            toast("کلمه حذف شد")
        }
    }
}

/* ═════════════════════════ جزئیات گفتگو ═════════════════════════ */

@Composable
private fun ThreadView(comms: CommsStore, t: ChatThread, onBack: () -> Unit) {
    val toast = LocalToast.current
    var warning by remember { mutableStateOf<ChatMessage?>(null) }
    LaunchedEffect(t.id) { comms.logView(t) }

    val flagged = comms.flaggedCount(t)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().swBg(Sw.AccentTint).clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", tint = Sw.Accent, modifier = Modifier.size(18.dp))
            SwText("گفتگوها  ·  ${comms.titleOf(t)}", SwType.Label, Sw.Accent, maxLines = 1)
        }
        SwDivider()
        Box(Modifier.weight(1f)) {
            CmList {
                item {
                    SwStatRow(
                        listOf(
                            t.messages.size.fa() to "پیام",
                            flagged.fa() to "نشان‌دار",
                            t.messages.count { it.hidden }.fa() to "پنهان‌شده",
                        )
                    )
                }
                item {
                    SwCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SwText(comms.titleOf(t), SwType.Title)
                            SwText(t.kind.label, SwType.Small, Sw.InkMuted)
                            SwText(
                                "اعضا: " + t.memberIds.joinToString("، ") { id ->
                                    comms.nameOf(id) + comms.roleOf(id).let { if (it.isEmpty()) "" else " ($it)" }
                                },
                                SwType.Small, Sw.InkMuted,
                            )
                            if (t.muted) SwStatus("این گفتگو بی‌صدا شده و اعضا نمی‌توانند پیام جدید بفرستند", Tone.Caution)
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwButton(
                            if (t.reviewed) "بازگرداندن به صف بازبینی" else "علامت‌گذاری به‌عنوان بازبینی‌شده",
                            {
                                comms.markReviewed(t.id, !t.reviewed)
                                toast(if (t.reviewed) "به صف بازبینی برگشت" else "گفتگو بازبینی‌شده شد")
                            },
                            Modifier.fillMaxWidth(), if (t.reviewed) BtnKind.Secondary else BtnKind.Primary,
                        )
                        SwButton(
                            if (t.muted) "فعال‌سازی دوباره‌ی گفتگو" else "بی‌صدا کردن گفتگو",
                            {
                                comms.toggleMute(t.id)
                                toast(if (t.muted) "گفتگو فعال شد" else "گفتگو بی‌صدا شد")
                            },
                            Modifier.fillMaxWidth(), if (t.muted) BtnKind.Secondary else BtnKind.Danger,
                        )
                    }
                }

                cmBlock("پیام‌ها", "قدیمی‌ترین ابتدا") {
                    t.messages.forEach { m ->
                        val flags = comms.flagsOf(m)
                        SwCard(selected = flags.isNotEmpty() && !m.hidden) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(32.dp).swBg(Sw.AccentTint), contentAlignment = Alignment.Center) {
                                        SwText(comms.nameOf(m.senderId).take(1), SwType.Title, Sw.Accent)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        SwText(comms.nameOf(m.senderId), SwType.Small, maxLines = 1)
                                        SwText("${comms.roleOf(m.senderId)} · ${fmtWhen(m.time)}", SwType.Label, Sw.InkMuted, maxLines = 1)
                                    }
                                    if (m.hidden) SwTag("پنهان")
                                }
                                SwText(m.text, SwType.Body, if (m.hidden) Sw.InkMuted else Sw.Ink)
                                if (m.hidden) SwText("این پیام برای اعضای گفتگو پنهان شده است؛ فقط شما آن را می‌بینید.", SwType.Label, Sw.InkMuted)
                                if (flags.isNotEmpty()) SwStatus("کلمه‌ی نشان‌دار: ${flags.joinToString("، ")}", Tone.Negative)
                                SwTagRow {
                                    SwButton(
                                        if (m.hidden) "نمایش دوباره" else "پنهان‌کردن",
                                        { comms.toggleHidden(t.id, m.id); toast(if (m.hidden) "پیام دوباره نمایش داده می‌شود" else "پیام پنهان شد") },
                                        kind = BtnKind.Secondary,
                                    )
                                    SwButton("هشدار به فرستنده", { warning = m }, kind = BtnKind.Text)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    warning?.let { m ->
        CmConfirm(
            "هشدار به ${comms.nameOf(m.senderId)}",
            "هشدار در پرونده‌ی کاربر و گزارش تغییرات ثبت می‌شود. ادامه می‌دهید؟",
            "ثبت هشدار", { warning = null }, danger = false,
        ) {
            comms.warnSender(t.id, m.id)
            toast("هشدار ثبت شد")
        }
    }
}

package com.example.andisheh.feature.comms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.andisheh.core.designsystem.BtnKind
import com.example.andisheh.core.designsystem.Sw
import com.example.andisheh.core.designsystem.SwButton
import com.example.andisheh.core.designsystem.SwShape
import com.example.andisheh.core.designsystem.SwText
import com.example.andisheh.core.designsystem.SwType
import com.example.andisheh.core.designsystem.dialPhone
import com.example.andisheh.feature.comms.domain.model.AdPoster
import com.example.andisheh.feature.comms.domain.model.PosterTone
import com.example.andisheh.core.designsystem.SwSpace
import androidx.compose.ui.draw.clip
import com.example.andisheh.core.designsystem.swBg

/** پوسترهای تبلیغ دوره؛ بدون ثبت‌نام آنلاین، فقط تماس با آموزشگاه (spec §۵.۹) */
@Composable
internal fun PosterCarousel(posters: List<AdPoster>, modifier: Modifier = Modifier) {
    if (posters.isEmpty()) return
    val pager = rememberPagerState { posters.size }
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 12.dp) { page ->
            val p = posters[page]
            val bg = when (p.tone) { PosterTone.BLUE -> Sw.Accent; PosterTone.INK -> Sw.Hero; PosterTone.PAPER -> Sw.Paper }
            val fg = when (p.tone) { PosterTone.PAPER -> Sw.Ink; PosterTone.BLUE -> Sw.OnAccent; else -> Color.White }
            Column(
                Modifier.fillMaxWidth().clip(SwShape).swBg(bg).border(1.dp, if (p.tone == PosterTone.PAPER) Sw.Hairline else bg, SwShape).padding(SwSpace.Inset),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SwText(p.headline, SwType.Heading, fg, maxLines = 2)
                SwText(p.subtitle, SwType.Body, fg.copy(alpha = 0.9f), maxLines = 2)
                if (p.details.isNotBlank()) SwText(p.details, SwType.Small, fg.copy(alpha = 0.75f), maxLines = 2)
                Box(Modifier.padding(top = 6.dp)) {
                    SwButton(
                        p.cta.ifBlank { "تماس با آموزشگاه" }, { dialPhone(context, p.phone) },
                        kind = if (p.tone == PosterTone.PAPER) BtnKind.Primary else BtnKind.Secondary,
                    )
                }
            }
        }
        if (posters.size > 1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                posters.indices.forEach { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 10.dp else 6.dp).swBg(if (i == pager.currentPage) Sw.Accent else Sw.Hairline))
                }
            }
        }
    }
}

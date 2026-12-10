package com.example.andisheh.feature.comms.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.feature.comms.domain.model.AdPoster
import com.example.andisheh.feature.comms.domain.model.PosterTone
import com.example.andisheh.feature.comms.domain.repository.PosterRepository
import com.example.andisheh.feature.comms.model.CommsStore
import com.example.andisheh.feature.comms.model.PosterStyle
import com.example.andisheh.feature.settings.model.SettingsStore
import kotlinx.coroutines.flow.Flow

/** پوسترهای تبلیغ از همان CommsStore پنل مدیریت (فقط «در حال نمایش» امروز) */
internal class FakePosterRepository(
    private val comms: CommsStore,
    private val settings: SettingsStore,
    private val clock: AppClock,
) : PosterRepository {

    override fun observeActive(): Flow<List<AdPoster>> = snapshotFlow {
        val today = clock.today()
        val phone = settings.prefs.phone.ifBlank { "02112345678" }
        comms.posters.filter { it.showing(today) }.map {
            AdPoster(
                id = it.id,
                headline = it.headline,
                subtitle = it.subtitle,
                details = it.details,
                cta = it.cta.ifBlank { "تماس با آموزشگاه" },
                tone = when (it.style) {
                    PosterStyle.BLUE -> PosterTone.BLUE
                    PosterStyle.INK -> PosterTone.INK
                    PosterStyle.PAPER -> PosterTone.PAPER
                },
                phone = phone,
            )
        }
    }
}

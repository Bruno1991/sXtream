package com.saile.sxtream.feature.series

import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Series
import com.saile.sxtream.feature.onboarding.CategoryGridViewModel
import com.saile.sxtream.feature.onboarding.SXtreamSession

class SeriesViewModel(session: SXtreamSession) : CategoryGridViewModel<Series>(
    session = session,
    kind = MediaKind.SERIES,
    viewMode = { it.seriesViewMode },
    withViewMode = { copy(seriesViewMode = it) },
)

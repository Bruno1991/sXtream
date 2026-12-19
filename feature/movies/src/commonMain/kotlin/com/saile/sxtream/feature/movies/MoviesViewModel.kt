package com.saile.sxtream.feature.movies

import com.saile.sxtream.core.model.MediaKind
import com.saile.sxtream.core.model.Movie
import com.saile.sxtream.feature.onboarding.CategoryGridViewModel
import com.saile.sxtream.feature.onboarding.SXtreamSession

class MoviesViewModel(session: SXtreamSession) : CategoryGridViewModel<Movie>(
    session = session,
    kind = MediaKind.VOD,
    viewMode = { it.vodViewMode },
    withViewMode = { copy(vodViewMode = it) },
)

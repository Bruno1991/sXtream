package com.saile.sxtream.desktop

import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.SystemAppClock
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.player.VlcjPlayerController
import com.saile.sxtream.core.security.DesktopSecretVault
import com.saile.sxtream.core.security.SecretVault
import com.saile.sxtream.core.xtream.XtreamClient
import com.saile.sxtream.feature.details.DetailsViewModel
import com.saile.sxtream.feature.home.HomeViewModel
import com.saile.sxtream.feature.live.LiveViewModel
import com.saile.sxtream.feature.movies.MoviesViewModel
import com.saile.sxtream.feature.onboarding.OnboardingViewModel
import com.saile.sxtream.feature.onboarding.SXtreamSession
import com.saile.sxtream.feature.player.PlayerViewModel
import com.saile.sxtream.feature.profiles.ProfilesViewModel
import com.saile.sxtream.feature.search.SearchViewModel
import com.saile.sxtream.feature.series.SeriesViewModel
import com.saile.sxtream.feature.settings.SettingsViewModel
import com.saile.sxtream.feature.sync.LanSyncController
import com.saile.sxtream.ui.adaptive.AdaptiveDependencies
import org.koin.dsl.module
import java.io.File

val desktopAppModule = module {
    single<AppClock> { SystemAppClock() }
    single { DesktopSecretVault.defaultDesktopDataDir().apply { mkdirs() } }
    single<SecretVault> { DesktopSecretVault(get()) }
    single {
        val dbFile = File(get<File>(), "sxtream.db")
        createDatabase(DatabaseDriverFactory(dbFile.absolutePath).createDriver())
    }
    single { CatalogStore(get()) }
    single { UserDataStore(get()) }
    single { XtreamClient() }
    single { SXtreamSession(get(), get(), get(), get(), get()) }
    single { LanSyncController(get()) }
    single { VlcjPlayerController() }
    single<PlayerController> { get<VlcjPlayerController>() }

    factory { OnboardingViewModel(get()) }
    factory { ProfilesViewModel(get()) }
    factory { HomeViewModel(get()) }
    factory { LiveViewModel(get()) }
    factory { MoviesViewModel(get()) }
    factory { SeriesViewModel(get()) }
    factory { DetailsViewModel(get()) }
    factory { SearchViewModel(get()) }
    factory { SettingsViewModel(get(), get()) }
    factory { PlayerViewModel(get(), get()) }

    factory {
        AdaptiveDependencies(
            session = get(),
            onboarding = get(),
            profiles = get(),
            home = get(),
            live = get(),
            movies = get(),
            series = get(),
            details = get(),
            search = get(),
            settings = get(),
            player = get(),
            playerController = get(),
        )
    }
}

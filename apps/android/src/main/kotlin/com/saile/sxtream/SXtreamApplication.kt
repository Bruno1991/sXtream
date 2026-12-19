package com.saile.sxtream

import android.app.Application
import android.net.ConnectivityManager
import com.saile.sxtream.core.common.AppClock
import com.saile.sxtream.core.common.SystemAppClock
import com.saile.sxtream.core.database.CatalogStore
import com.saile.sxtream.core.database.DatabaseDriverFactory
import com.saile.sxtream.core.database.UserDataStore
import com.saile.sxtream.core.database.createDatabase
import com.saile.sxtream.core.player.Media3PlayerController
import com.saile.sxtream.core.player.PlayerController
import com.saile.sxtream.core.security.AndroidSecretVault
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
import com.saile.sxtream.ui.tv.TvDependencies
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class SXtreamApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SXtreamApplication)
            modules(androidAppModule)
        }
    }
}

val androidAppModule = module {
    single<AppClock> { SystemAppClock() }
    single<SecretVault> { AndroidSecretVault(androidContext()) }
    single { createDatabase(DatabaseDriverFactory(androidContext()).createDriver()) }
    single { CatalogStore(get()) }
    single { UserDataStore(get()) }
    single { XtreamClient() }
    single {
        val connectivity = androidContext().getSystemService(ConnectivityManager::class.java)
        SXtreamSession(
            get(), get(), get(), get(), get(),
            // A lista inteira pesa vários MB: em dados móveis só pelo botão Atualizar.
            allowBackgroundRefresh = { connectivity?.isActiveNetworkMetered != true },
        )
    }
    single { LanSyncController(get()) }
    single { Media3PlayerController(androidContext()) }
    single<PlayerController> { get<Media3PlayerController>() }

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
        TvDependencies(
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
            media3 = get(),
        )
    }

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

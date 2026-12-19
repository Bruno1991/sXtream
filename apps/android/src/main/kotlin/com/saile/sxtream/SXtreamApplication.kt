package com.saile.sxtream

import android.app.Application
import android.net.ConnectivityManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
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
import com.saile.sxtream.core.update.AppUpdates
import com.saile.sxtream.core.update.ManifestVerifier
import com.saile.sxtream.core.update.ReleaseUpdater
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
import com.saile.sxtream.feature.settings.UpdateViewModel
import com.saile.sxtream.feature.sync.LanSyncController
import com.saile.sxtream.ui.adaptive.AdaptiveDependencies
import com.saile.sxtream.ui.tv.TvDependencies
import com.saile.sxtream.update.ApkInstaller
import com.saile.sxtream.update.UpdateNetwork
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class SXtreamApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SXtreamApplication)
            modules(androidAppModule)
        }
    }

    /** Capas: até 200 MB em disco para reabrir sem rede e RGB 565 para caber mais imagens na memória. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("capas")).maxSizeBytes(200L * 1024 * 1024).build() }
        .allowRgb565(true)
        .crossfade(120)
        .build()
}

/** Prévia e debug têm outra assinatura: o Android recusaria o APK da Release por cima delas. */
internal val UPDATES_ENABLED = BuildConfig.BUILD_TYPE == "release"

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
    single {
        val context = androidContext()
        val network = UpdateNetwork(context)
        val verifier = ManifestVerifier(BuildConfig.MANIFEST_PUBLIC_KEYS)
        AppUpdates(
            updater = { automatic ->
                ReleaseUpdater(
                    repo = BuildConfig.REPO,
                    currentVersion = BuildConfig.VERSION_CODE.toLong(),
                    verifier = verifier,
                    dir = context.filesDir.resolve("updates"),
                    open = { url -> network.open(url, automatic) },
                )
            },
            installer = ApkInstaller(context)::install,
        )
    }
    single { UpdateViewModel(get()) }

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
            updates = if (UPDATES_ENABLED) get() else null,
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
            updates = if (UPDATES_ENABLED) get() else null,
        )
    }
}

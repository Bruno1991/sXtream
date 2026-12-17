plugins {
    alias(libs.plugins.sxtream.android.app)
}

android {
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.security)
    implementation(projects.core.xtream)
    implementation(projects.core.player)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.profiles)
    implementation(projects.feature.home)
    implementation(projects.feature.live)
    implementation(projects.feature.movies)
    implementation(projects.feature.series)
    implementation(projects.feature.details)
    implementation(projects.feature.search)
    implementation(projects.feature.settings)
    implementation(projects.feature.sync)
    implementation(projects.feature.player)
    implementation(projects.ui.design)
    implementation(projects.ui.adaptive)
    implementation(projects.ui.tv)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    implementation(libs.ktor.client.okhttp)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}

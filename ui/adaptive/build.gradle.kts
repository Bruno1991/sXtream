plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.compose)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.ui.design)
            api(projects.core.model)
            api(projects.core.player)
            api(projects.feature.onboarding)
            api(projects.feature.profiles)
            api(projects.feature.home)
            api(projects.feature.live)
            api(projects.feature.movies)
            api(projects.feature.series)
            api(projects.feature.details)
            api(projects.feature.search)
            api(projects.feature.settings)
            api(projects.feature.player)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
    }
}

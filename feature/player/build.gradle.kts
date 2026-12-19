plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.feature.onboarding)
        api(projects.core.player)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.androidx.lifecycle.viewmodel)
    }
    sourceSets.named("desktopTest").dependencies {
        implementation(projects.tools.mockXtream)
        implementation(libs.ktor.server.core)
        implementation(libs.ktor.server.cio)
    }
}

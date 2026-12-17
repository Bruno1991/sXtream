plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.feature.onboarding)
        api(projects.core.syncLan)
        implementation(libs.kotlinx.coroutines.core)
    }
}

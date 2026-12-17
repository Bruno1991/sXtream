plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.feature.onboarding)
        api(projects.feature.sync)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.androidx.lifecycle.viewmodel)
    }
}

plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.model)
        implementation(projects.core.common)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.androidx.lifecycle.viewmodel)
    }
}

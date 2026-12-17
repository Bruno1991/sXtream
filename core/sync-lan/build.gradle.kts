plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.core.syncModel)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.json)
    }
}

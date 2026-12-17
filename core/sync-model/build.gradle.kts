plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.core.model)
        api(projects.core.common)
        implementation(libs.kotlinx.serialization.json)
    }
}

plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.model)
        implementation(projects.core.common)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.ktor.client.core)
        implementation(libs.ktor.client.okhttp)
        implementation(libs.ktor.client.content.negotiation)
        implementation(libs.ktor.serialization.json)
    }
    sourceSets.named("desktopTest").dependencies {
        implementation(projects.tools.mockXtream)
        implementation(libs.ktor.server.core)
        implementation(libs.ktor.server.cio)
    }
}

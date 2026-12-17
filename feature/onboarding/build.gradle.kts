plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.core.model)
        api(projects.core.common)
        api(projects.core.xtream)
        api(projects.core.database)
        api(projects.core.epg)
        api(projects.core.security)
        api(projects.core.parental)
        api(projects.core.player)
        api(projects.core.update)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.androidx.lifecycle.viewmodel)
    }
    sourceSets.named("desktopTest").dependencies {
        implementation(projects.tools.mockXtream)
        implementation(libs.ktor.server.core)
        implementation(libs.ktor.server.cio)
    }
}

plugins {
    alias(libs.plugins.sxtream.android.app)
}

// Chaves PÚBLICAS dos manifestos de atualização (uma por linha; "#" comenta): o app aceita qualquer uma.
val manifestKeys = rootDir.resolve("config/manifest_public_key.txt").readLines().map(String::trim)
    .filter { it.isNotEmpty() && !it.startsWith("#") }.joinToString(",")
    .also { require(it.isNotEmpty()) { "config/manifest_public_key.txt sem chave" } }

android {
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        buildConfigField("String", "REPO", "\"Bruno1991/sXtream\"")
        buildConfigField("String", "MANIFEST_PUBLIC_KEYS", "\"$manifestKeys\"")
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.security)
    implementation(projects.core.xtream)
    implementation(projects.core.player)
    implementation(projects.core.update)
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
    implementation(libs.androidx.work.runtime)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}

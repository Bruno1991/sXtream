import org.gradle.api.JavaVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.sxtream.compose)
}

android {
    namespace = "com.saile.sxtream.ui.tv"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
    jvmToolchain(17)
}

dependencies {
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

    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)

    testImplementation(libs.kotlin.test)
}

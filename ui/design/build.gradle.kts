plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.compose)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.saile.sxtream.ui.design.resources"
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(projects.core.model)
        api(compose.runtime)
        api(compose.foundation)
        api(compose.material3)
        api(compose.ui)
        api(compose.components.resources)
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.androidx.activity.compose)
    }
}

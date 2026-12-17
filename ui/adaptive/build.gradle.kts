plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.compose)
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.ui.design)
    }
}

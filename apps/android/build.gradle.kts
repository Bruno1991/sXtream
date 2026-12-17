plugins {
    alias(libs.plugins.sxtream.android.app)
}

android {
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.ui.design)
    implementation(projects.ui.adaptive)
    implementation(projects.ui.tv)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}

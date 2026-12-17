plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.model)
            implementation(projects.core.common)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            api(libs.media3.exoplayer)
            api(libs.media3.exoplayer.hls)
            api(libs.media3.ui)
            implementation(libs.media3.session)
            implementation(libs.kotlinx.coroutines.android)
        }
        desktopMain.dependencies {
            api(libs.vlcj)
        }
    }
}

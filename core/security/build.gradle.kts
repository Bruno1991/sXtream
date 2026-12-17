plugins {
    alias(libs.plugins.sxtream.kmp.library)
    alias(libs.plugins.sxtream.test)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.model)
            implementation(projects.core.common)
        }
        desktopMain.dependencies {
            implementation(libs.jna.platform)
        }
    }
}

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.sxtream.desktop.app)
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.ui.design)
    implementation(projects.ui.adaptive)
    implementation(compose.desktop.currentOs)
}

val appVersionName = providers.gradleProperty("versionName").orElse("1.0.0").get()

compose.desktop {
    application {
        mainClass = "com.saile.sxtream.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "sXtream"
            packageVersion = appVersionName
            description = "Player de listas Xtream Codes"
            vendor = "sXtream"
            windows {
                menuGroup = "sXtream"
                shortcut = true
            }
        }
    }
}

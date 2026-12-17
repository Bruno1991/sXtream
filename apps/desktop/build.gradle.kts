import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.sxtream.desktop.app)
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.security)
    implementation(projects.core.xtream)
    implementation(projects.core.player)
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

    implementation(compose.desktop.currentOs)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.koin.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    implementation(libs.ktor.client.okhttp)
}

val appVersionName = providers.gradleProperty("versionName").orElse("1.0.0").get()

compose.desktop {
    application {
        mainClass = "com.saile.sxtream.desktop.MainKt"
        jvmArgs("-Dsxtream.version=$appVersionName")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "sXtream"
            packageVersion = appVersionName
            description = "Player de listas Xtream Codes"
            vendor = "sXtream"
            modules("java.sql", "java.naming", "java.desktop", "jdk.unsupported")
            windows {
                menuGroup = "sXtream"
                shortcut = true
                upgradeUuid = "8d3e4f2a-91b7-4c12-b78c-2a9e5d10f4c1"
                iconFile.set(project.file("packaging/sxtream.ico"))
            }
            linux {
                iconFile.set(project.file("packaging/sxtream.png"))
            }
        }
    }
}

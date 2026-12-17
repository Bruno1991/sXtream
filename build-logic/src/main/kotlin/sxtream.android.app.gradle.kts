import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val minSdkVersion = libs.findVersion("android-minSdk").get().requiredVersion.toInt()
val compileSdkVersion = libs.findVersion("android-compileSdk").get().requiredVersion.toInt()
val targetSdkVersion = libs.findVersion("android-targetSdk").get().requiredVersion.toInt()

val appVersionName = providers.gradleProperty("versionName").orElse("1.0.0").get()
val appVersionCode = appVersionName.split(".").let { parts ->
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
    major * 10000 + minor * 100 + patch
}

extensions.configure<KotlinAndroidProjectExtension> {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
    jvmToolchain(17)
}

extensions.configure<ApplicationExtension> {
    namespace = "com.saile.sxtream"
    compileSdk = compileSdkVersion
    defaultConfig {
        applicationId = "com.saile.sxtream"
        minSdk = minSdkVersion
        targetSdk = targetSdkVersion
        versionName = appVersionName
        versionCode = appVersionCode
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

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
    // Chave de release: só pelas variáveis de ambiente (C:\dev\.env). Sem elas o APK release sai sem assinatura
    // e o scripts/publicar.py recusa publicar.
    val keystoreFile = providers.environmentVariable("SXTREAM_KEYSTORE_FILE").orNull
    if (!keystoreFile.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = providers.environmentVariable("SXTREAM_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("SXTREAM_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("SXTREAM_KEY_PASSWORD").orNull
            }
        }
    }
    buildTypes {
        getByName("release") {
            // R8 desligado até existirem regras para Koin, kotlinx.serialization e Ktor.
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Mesmo código da release (não depurável, com perfil de base do Compose), assinado com a chave de debug:
        // é o que se instala no aparelho para testar e medir fluidez. O APK debug é muito mais lento.
        create("previa") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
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

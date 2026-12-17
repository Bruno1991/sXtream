plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.detekt) apply false
}

// Tarefa agregada para validar compilação e testes da Fase 0+
tasks.register("verificarTudo") {
    group = "verification"
    description = "Roda testes comuns, mock-xtream e compila Android + Desktop."
    dependsOn(
        ":tools:mock-xtream:test",
        ":core:common:desktopTest",
        ":apps:android:assembleDebug",
        ":apps:desktop:compileKotlin",
    )
}

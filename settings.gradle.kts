pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "sXtream"

// Core
include(
    ":core:model",
    ":core:common",
    ":core:xtream",
    ":core:database",
    ":core:epg",
    ":core:security",
    ":core:parental",
    ":core:player",
    ":core:sync-model",
    ":core:sync-lan",
    ":core:update",
)

// Feature (ViewModels e casos de uso, sem Compose)
include(
    ":feature:onboarding",
    ":feature:profiles",
    ":feature:home",
    ":feature:live",
    ":feature:movies",
    ":feature:series",
    ":feature:details",
    ":feature:search",
    ":feature:player",
    ":feature:settings",
    ":feature:sync",
)

// UI
include(
    ":ui:design",
    ":ui:adaptive",
    ":ui:tv",
)

// Apps
include(
    ":apps:android",
    ":apps:desktop",
)

// Ferramentas
include(
    ":tools:mock-xtream",
)

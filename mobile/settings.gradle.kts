// La app se compila aparte porque necesita el SDK de Android y el repositorio de Google.
// Así el núcleo, el servidor y la web se construyen y prueban en cualquier equipo con Java y Node.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "chasqui-mobile"

includeBuild("..")
include(":ui", ":android")

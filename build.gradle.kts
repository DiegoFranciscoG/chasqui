plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.kover)
}

allprojects { group = "io.github.diegofranciscog.chasqui" }

dependencies {
    kover(project(":core"))
    kover(project(":data"))
    kover(project(":server"))
}

kover {
    reports {
        filters {
            excludes {
                // Código generado, arranque del servidor y lo que solo corre en JavaScript.
                classes("*.data.db.*", "*.CatalogData", "*\$\$serializer", "*.server.MainKt")
            }
        }
        verify {
            rule("Lógica de negocio") { minBound(85) }
        }
    }
}

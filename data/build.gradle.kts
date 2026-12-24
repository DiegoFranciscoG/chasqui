import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(21)

    // Java 17 es lo que aceptan todas las versiones de Android que usan esta biblioteca.
    jvm { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
    iosArm64()
    iosSimulatorArm64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.coroutines.core)
            implementation(libs.serialization.json)
            implementation(libs.cryptography.core)
            api(libs.ktor.client.core)
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native)
            implementation(libs.ktor.client.darwin)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.sqldelight.jvm)
            implementation(libs.sqlite.jdbc)
            implementation(libs.ktor.client.mock)
        }
    }
}

sqldelight {
    databases {
        create("ChasquiDatabase") {
            packageName = "io.github.diegofranciscog.chasqui.data.db"
            // El esquema sale de las migraciones .sqm: así no hay dos versiones de la verdad.
            deriveSchemaFromMigrations = true
            verifyMigrations = true
        }
    }
}

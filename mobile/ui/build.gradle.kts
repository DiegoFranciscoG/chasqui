import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.library)
}

/** Junta las letras de la app con el modelo de rxmodel/ y la lana de art/, para no tener dos copias en el repositorio. */
val sharedResources = tasks.register<Sync>("sharedResources") {
    from("src/commonMain/composeResources")
    from("../../rxmodel/weights/rxmodel.bin") { into("files") }
    from("../../art") {
        include("**/*.webp")
        eachFile { path = "drawable/$name" }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("sharedResources"))
}

/** Biblioteca de dibujo de este equipo, que solo usan las pruebas de pantalla. */
val desktop = System.getProperty("os.name").lowercase().let {
    when {
        "win" in it -> "windows-x64"
        "mac" in it -> "macos-arm64"
        else -> "linux-x64"
    }
}

compose.resources {
    packageOfResClass = "io.github.diegofranciscog.chasqui.app.resources"
    customDirectory("commonMain", layout.dir(sharedResources.map { it.destinationDir }))
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "io.github.diegofranciscog.chasqui.ui"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 28
        androidResources { enable = true }
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }

    // No es una app de escritorio: sirve para probar y dibujar las pantallas sin emulador.
    jvm()

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "ChasquiUi"
            isStatic = true
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api("io.github.diegofranciscog.chasqui:core")
            api("io.github.diegofranciscog.chasqui:data")
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.resources)
            implementation(libs.datetime)
        }
        androidMain.dependencies {
            api(libs.androidx.activity.compose)
            implementation(libs.androidx.core)
            implementation(libs.coroutines.play.services)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.mlkit.text)
            implementation(libs.sqldelight.android)
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.compose.ui.test.junit4)
            implementation("org.jetbrains.compose.desktop:desktop-jvm-$desktop:${libs.versions.compose.get()}")
            implementation(libs.coroutines.swing)
            implementation(libs.ktor.client.mock)
            implementation(libs.sqldelight.jvm)
            implementation(libs.sqlite.jdbc)
            implementation(libs.zxing.core)
        }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("java.awt.headless", "true")
    systemProperty("user.timezone", "America/Guayaquil")
    systemProperty("chasqui.shots", providers.gradleProperty("shots").orNull.orEmpty())
}

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

/** Turns the CSV files in catalogs/ into a Kotlin object, so app, web and server share one offline dictionary. */
abstract class GenerateCatalogs : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val csv: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val names = listOf("medicines", "conditions", "allergens", "labs", "vaccines")
        val body = names.joinToString("\n\n") { name ->
            val rows = csv.file("$name.csv").get().asFile.readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }
            rows.forEach { require('"' !in it && '$' !in it) { "$name.csv: comillas o signo de dólar en: $it" } }
            "    const val $name: String =\n" + rows.joinToString(" +\n") { "        \"$it\\n\"" }
        }
        val target = output.file("io/github/diegofranciscog/chasqui/catalog/CatalogData.kt").get().asFile
        target.parentFile.mkdirs()
        target.writeText(
            "package io.github.diegofranciscog.chasqui.catalog\n\n" +
                "/** Generado desde catalogs/ por la tarea generateCatalogs. No editar. */\n" +
                "internal object CatalogData {\n$body\n}\n",
        )
    }
}

val generateCatalogs = tasks.register<GenerateCatalogs>("generateCatalogs") {
    csv = rootProject.layout.projectDirectory.dir("catalogs")
    output = layout.buildDirectory.dir("generated/catalogs/kotlin")
}

kotlin {
    jvmToolchain(21)

    // Java 17 es lo que aceptan todas las versiones de Android que usan esta biblioteca.
    jvm { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
    js {
        outputModuleName = "chasqui-core"
        nodejs()
        useEsModules()
        generateTypeScriptDefinitions()
        binaries.library()
    }
    iosArm64()
    iosSimulatorArm64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            kotlin.srcDir(generateCatalogs)
            dependencies {
                implementation(libs.serialization.json)
                implementation(libs.cryptography.core)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        jvmMain.dependencies { implementation(libs.cryptography.jdk) }
        jsMain.dependencies { implementation(libs.cryptography.webcrypto) }
        iosMain.dependencies { implementation(libs.cryptography.cryptokit) }
        jvmTest.dependencies {
            implementation(libs.zxing.core)
            implementation(libs.kotlin.fhir.r4)
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation(project(":core"))
    testImplementation(libs.serialization.json)
    testImplementation(libs.hapi.validation)
    testImplementation(libs.hapi.structures.r4)
    testRuntimeOnly(libs.hapi.resources.r4)
    testRuntimeOnly(libs.hapi.caching)
}

val guide = rootProject.layout.projectDirectory.dir("ig")

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "4g"
    inputs.dir(guide.dir("fsh-generated/resources")).withPropertyName("guide")
    inputs.dir(guide.dir("input/examples")).withPropertyName("examples")
    systemProperty("chasqui.ig", guide.asFile.path)
    // SUSHI deja aquí los paquetes de HL7 que descarga al compilar la guía.
    systemProperty("chasqui.fhir.packages", providers.systemProperty("user.home").get() + "/.fhir/packages")
    // ./gradlew :conformance:test -PactualizarEjemplo vuelve a escribir el ejemplo de la guía.
    systemProperty("chasqui.update", providers.gradleProperty("actualizarEjemplo").isPresent)
}

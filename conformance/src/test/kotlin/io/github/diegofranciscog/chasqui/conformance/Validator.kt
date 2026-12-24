package io.github.diegofranciscog.chasqui.conformance

import ca.uhn.fhir.context.FhirContext
import ca.uhn.fhir.context.support.DefaultProfileValidationSupport
import ca.uhn.fhir.validation.FhirValidator
import ca.uhn.fhir.validation.ResultSeverityEnum
import org.hl7.fhir.common.hapi.validation.support.CommonCodeSystemsTerminologyService
import org.hl7.fhir.common.hapi.validation.support.InMemoryTerminologyServerValidationSupport
import org.hl7.fhir.common.hapi.validation.support.PrePopulatedValidationSupport
import org.hl7.fhir.common.hapi.validation.support.SnapshotGeneratingValidationSupport
import org.hl7.fhir.common.hapi.validation.support.ValidationSupportChain
import org.hl7.fhir.common.hapi.validation.validator.FhirInstanceValidator
import org.hl7.fhir.r4.model.Enumerations.FHIRVersion
import org.hl7.fhir.r4.model.MetadataResource
import org.hl7.fhir.r4.model.StructureDefinition
import java.io.File

/**
 * Validador de HL7 (a través de HAPI FHIR) con R4, el International Patient Summary y la guía recién compilada.
 * Trabaja sin servidor de terminología, así que el resultado no depende de la red: comprueba la estructura, las
 * reglas y los códigos de listas propias, pero no que un código LOINC o ATC exista.
 */
object Validator {
    private val kinds = Regex("(StructureDefinition|ValueSet|CodeSystem)-.*\\.json")
    private val context = FhirContext.forR4()

    private val validator: FhirValidator = run {
        val profiles = PrePopulatedValidationSupport(context)
        listOf(
            installed("hl7.fhir.uv.extensions.r4"),
            installed("hl7.terminology.r4"),
            installed("hl7.fhir.uv.ips"),
            File(System.getProperty("chasqui.ig"), "fsh-generated/resources"),
        ).forEach { load(it, profiles) }
        val chain = ValidationSupportChain(
            DefaultProfileValidationSupport(context),
            profiles,
            CommonCodeSystemsTerminologyService(context),
            InMemoryTerminologyServerValidationSupport(context),
            SnapshotGeneratingValidationSupport(context),
        )
        context.newValidator().registerValidatorModule(FhirInstanceValidator(chain))
    }

    /** SUSHI baja la última versión de las extensiones y la terminología, así que aquí no se fija el número. */
    private fun installed(name: String): File {
        val found = File(System.getProperty("chasqui.fhir.packages")).listFiles { file -> file.name.startsWith("$name#") }
        return File(checkNotNull(found?.maxByOrNull { it.name }) { "Falta el paquete $name: compila la guía antes" }, "package")
    }

    private fun load(folder: File, into: PrePopulatedValidationSupport) {
        val files = folder.listFiles { file -> kinds.matches(file.name) }
        check(!files.isNullOrEmpty()) { "Falta $folder: compila la guía antes, con npm run build en ig/" }
        for (file in files) {
            val resource = context.newJsonParser().parseResource(file.readText())
            if (resource is StructureDefinition && resource.fhirVersion != FHIRVersion._4_0_1) continue
            if (resource is MetadataResource) into.addResource(resource)
        }
    }

    fun errors(json: String): List<String> = validator.validateWithResult(json).messages
        .filter { it.severity == ResultSeverityEnum.ERROR || it.severity == ResultSeverityEnum.FATAL }
        .map { "${it.locationString}: ${it.message}" }
}

package io.github.diegofranciscog.chasqui.demo

import io.github.diegofranciscog.chasqui.model.Allergy
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Condition
import io.github.diegofranciscog.chasqui.model.EmergencyContact
import io.github.diegofranciscog.chasqui.model.Immunization
import io.github.diegofranciscog.chasqui.model.LabResult
import io.github.diegofranciscog.chasqui.model.Medication
import io.github.diegofranciscog.chasqui.model.PartialDate
import io.github.diegofranciscog.chasqui.model.PatientSummary
import io.github.diegofranciscog.chasqui.model.Person
import io.github.diegofranciscog.chasqui.model.Severity
import io.github.diegofranciscog.chasqui.model.Sex

/** Persona inventada para la demostración y las pruebas. El teléfono no está asignado a nadie. */
val DemoPatient = PatientSummary(
    person = Person(
        givenName = "Rosa Elena",
        familyName = "Paciente Ficticia",
        birthDate = PartialDate("1958-07-21"),
        sex = Sex.FEMALE,
        bloodType = "O+",
        emergencyContact = EmergencyContact("Marco (hijo)", "0900000000"),
    ),
    allergies = listOf(
        Allergy("a1", Concept("Penicilinas", CodeSystem.ATC, "J01C"), Severity.SEVERE, "Hinchazón de la cara"),
        Allergy("a2", Concept("Látex", CodeSystem.ALLERGEN, "latex"), Severity.MILD, "Ronchas"),
    ),
    medications = listOf(
        Medication("m1", atc("Losartán", "C09CA01"), "50 mg", "1 tableta cada mañana", PartialDate("2016")),
        Medication("m2", atc("Metformina", "A10BA02"), "850 mg", "1 tableta con el desayuno y la merienda", PartialDate("2014-05")),
        Medication("m3", atc("Atorvastatina", "C10AA05"), "20 mg", "1 tableta en la noche", PartialDate("2019")),
        Medication("m4", atc("Levotiroxina sódica", "H03AA01"), "75 mcg", "1 tableta en ayunas", PartialDate("2021-02")),
    ),
    conditions = listOf(
        Condition("c1", icd10("Hipertensión esencial", "I10"), PartialDate("2009")),
        Condition("c2", icd10("Diabetes mellitus tipo 2", "E11"), PartialDate("2014-05")),
        Condition("c3", icd10("Hipotiroidismo", "E03.9"), PartialDate("2021-02")),
    ),
    results = listOf(
        LabResult("r1", loinc("Hemoglobina glicosilada (HbA1c)", "4548-4"), "7.1", "%", PartialDate("2026-09-14")),
        LabResult("r2", loinc("Creatinina", "2160-0"), "0.90", "mg/dL", PartialDate("2026-09-14")),
        LabResult("r3", loinc("Colesterol LDL calculado", "13457-7"), "96", "mg/dL", PartialDate("2026-09-14")),
    ),
    immunizations = listOf(
        Immunization("v1", atc("Influenza estacional", "J07BB02"), PartialDate("2026-05-11")),
        Immunization("v2", atc("Neumococo conjugada", "J07AL02"), PartialDate("2024-10-03")),
    ),
)

private fun atc(name: String, code: String) = Concept(name, CodeSystem.ATC, code)

private fun icd10(name: String, code: String) = Concept(name, CodeSystem.ICD10, code)

private fun loinc(name: String, code: String) = Concept(name, CodeSystem.LOINC, code)

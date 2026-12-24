Profile: AlergiaEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/AllergyIntolerance-uv-ips
Id: alergia-ec
Title: "Alergia o intolerancia"
Description: "Una alergia que declara el paciente. Los medicamentos se codifican por grupo ATC, porque quien receta necesita saber qué familia evitar y no solo qué producto causó la reacción."
* ^status = #draft
* code from AlergenosEc (preferred)
* code ^short = "A qué es alérgico"
* code.text 1..1 MS
* code.text ^short = "Nombre en español, tal como lo entiende el paciente"
* criticality MS
* criticality ^short = "high si fue grave: hinchazón, ahogo o desmayo"
* patient only Reference(PacienteEc)
* patient ^short = "La persona dueña del resumen"
* reaction.manifestation.text MS
* reaction.manifestation.text ^short = "Qué le pasó, en sus palabras"

Profile: MedicacionEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/MedicationStatement-uv-ips
Id: medicacion-ec
Title: "Medicina que toma"
Description: "Lo que el paciente dice que toma, por principio activo. No es una receta ni autoriza a entregar el medicamento."
* ^status = #draft
* status from EstadoMedicacionEc (required)
* status ^short = "La toma o ya no la toma"
* medication[x] only http://hl7.org/fhir/uv/ips/StructureDefinition/CodeableConcept-uv-ips
* medicationCodeableConcept from MedicinasEc (preferred)
* medicationCodeableConcept ^short = "Qué toma"
* medicationCodeableConcept.text 1..1 MS
* medicationCodeableConcept.text ^short = "Principio activo en español"
* subject only Reference(PacienteEc)
* subject ^short = "La persona dueña del resumen"
* dosage 0..1
* dosage ^short = "Una sola indicación por medicina"
* dosage.text 1..1 MS
* dosage.text ^short = "Concentración e indicación, por ejemplo: 850 mg, 1 tableta con el desayuno"

Profile: ProblemaEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Condition-uv-ips
Id: problema-ec
Title: "Problema de salud"
Description: "Una enfermedad o antecedente que el paciente conoce, en CIE-10, la clasificación que ya usa el sistema de salud del país."
* ^status = #draft
* code from ProblemasEc (preferred)
* code ^short = "Qué tiene o tuvo"
* code.text 1..1 MS
* code.text ^short = "Nombre en español"
* subject only Reference(PacienteEc)
* subject ^short = "La persona dueña del resumen"

Profile: ExamenEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Observation-results-laboratory-pathology-uv-ips
Id: examen-ec
Title: "Resultado de examen"
Description: "Un resultado que el paciente copia de su informe de laboratorio, en LOINC y con unidades UCUM. El valor conserva los decimales del informe."
* ^status = #draft
* status ^short = "Solo resultados ya entregados"
* status = #final
* code from ExamenesEc (preferred)
* code ^short = "Qué se midió"
* code.text 1..1 MS
* code.text ^short = "Nombre del examen en español"
* subject only Reference(PacienteEc)
* subject ^short = "La persona dueña del resumen"
* value[x] 1..1
* value[x] ^short = "Número con unidad, o texto si no es un número"
* value[x] only Quantity or string
* valueQuantity.unit 1..1 MS
* valueQuantity.unit ^short = "Unidad como aparece en el informe"

Profile: VacunaEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Immunization-uv-ips
Id: vacuna-ec
Title: "Vacuna"
Description: "Una dosis aplicada, por grupo ATC."
* ^status = #draft
* status ^short = "Solo dosis ya aplicadas"
* status = #completed
* vaccineCode from VacunasEc (preferred)
* vaccineCode ^short = "Qué vacuna"
* vaccineCode.text 1..1 MS
* vaccineCode.text ^short = "Nombre en español"
* patient only Reference(PacienteEc)
* patient ^short = "La persona dueña del resumen"
* occurrence[x] only dateTime
* occurrence[x] ^short = "Fecha de la dosis, aunque solo se recuerde el año"

ValueSet: EstadoMedicacionEc
Id: estado-medicacion-ec
Title: "Estado de una medicina"
Description: "En un resumen solo importa si la toma o si ya no."
* ^status = #draft
* http://hl7.org/fhir/CodeSystem/medication-statement-status#active "Active"
* http://hl7.org/fhir/CodeSystem/medication-statement-status#completed "Completed"

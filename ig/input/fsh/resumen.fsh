Profile: ResumenEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Composition-uv-ips
Id: resumen-ec
Title: "Resumen de salud"
Description: "La portada y el índice del documento: quién lo escribe, cuándo, y qué se sabe de cada tema."
* ^status = #draft
* obeys ec-sin-silencios
* language 1..1 MS
* language ^short = "es, de la lista de idiomas que recomienda FHIR"
* status ^short = "Cada ficha compartida es una versión terminada"
* status = #final
* subject only Reference(PacienteEc)
* subject ^short = "La persona dueña del resumen"
* author ^short = "El paciente cuando él mismo escribe la ficha"
* section[sectionProblems].entry[problem] only Reference(ProblemaEc)
* section[sectionAllergies].entry[allergyOrIntolerance] only Reference(AlergiaEc)
* section[sectionMedications].entry[medicationStatementOrRequest] only Reference(MedicacionEc)
* section[sectionImmunizations].entry[immunization] only Reference(VacunaEc)
* section[sectionResults].entry[results-observation-laboratory-pathology] only Reference(ExamenEc)

Invariant: ec-sin-silencios
Description: "Problemas, alergias y medicinas llevan datos o explican por qué no los llevan: nilknown si el paciente dice que no tiene, notasked si nadie le preguntó."
Severity: #error
Expression: "section.where(code.coding.where(system = 'http://loinc.org' and (code = '11450-4' or code = '48765-2' or code = '10160-0')).exists()).all(entry.exists() or emptyReason.coding.where(system = 'http://terminology.hl7.org/CodeSystem/list-empty-reason' and (code = 'nilknown' or code = 'notasked')).exists())"

Profile: DocumentoResumenEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Bundle-uv-ips
Id: documento-resumen-ec
Title: "Documento completo"
Description: "El archivo que se comparte: el resumen, el paciente y cada dato clínico, en un solo documento FHIR."
* ^status = #draft
* entry[composition].resource only ResumenEc
* entry[patient].resource only PacienteEc
* entry[allergyintolerance].resource only AlergiaEc
* entry[condition].resource only ProblemaEc
* entry[medicationstatement].resource only MedicacionEc
* entry[immunization].resource only VacunaEc
* entry[observation-results-laboratory-pathology].resource only ExamenEc

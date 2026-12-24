Ecuador todavía no tiene una guía nacional de FHIR publicada. Hay proyectos sueltos, y el Ministerio de Salud Pública empezó en 2026 a definir su modelo de interoperabilidad con el Banco Interamericano de Desarrollo. Mientras tanto, quien quiera intercambiar una ficha entre dos sistemas tiene que decidir solo cómo escribir una cédula, qué códigos usar o qué hacer cuando no sabe si alguien es alérgico.

Esta guía propone una respuesta corta a esas tres preguntas. No es una norma del Ministerio ni de HL7: es un borrador abierto, con código que la usa y pruebas que la comprueban, para que alguien la discuta, la corrija o la tome.

### Qué decide

**Parte del International Patient Summary.** Cada perfil restringe uno del IPS 2.0.0, así que un documento hecho aquí se puede leer en otro país sin conocer esta guía.

**La cédula se valida, pero no se exige.** El perfil de [paciente](StructureDefinition/paciente-ec/) comprueba provincia y dígito verificador. Es opcional porque para confirmar en persona que una ficha es de alguien basta su nombre y su fecha de nacimiento, y la ley de datos personales pide no llevar más de lo necesario.

**Los códigos son los que ya se usan en el país.** Medicinas en ATC, problemas en CIE-10 y exámenes en LOINC. SNOMED CT queda fuera porque Ecuador no es miembro de SNOMED International. Para alergias que no son a medicamentos hay una [lista propia](CodeSystem/alergenos-ec/) de 14 códigos.

**Ninguna sección obligatoria se queda en silencio.** "No tiene alergias" y "nadie le preguntó" son cosas distintas, y confundirlas es peligroso. El [resumen](StructureDefinition/resumen-ec/) obliga a decir cuál de las dos es.

### Qué deja fuera

Recetas, órdenes, atenciones y facturación. Tampoco cubre a los profesionales ni a los establecimientos: haría falta un registro nacional abierto para identificarlos.

### Cómo se comprueba

La aplicación chasqui escribe sus fichas con estos perfiles. En cada cambio, el validador de HL7 revisa la ficha de una paciente ficticia y comprueba también que las fichas mal hechas se rechacen. Ese validador trabaja sin servidor de terminología: revisa estructura y reglas, no que cada código exista en ATC, CIE-10 o LOINC.

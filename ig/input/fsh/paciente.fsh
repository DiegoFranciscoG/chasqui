Profile: PacienteEc
Parent: http://hl7.org/fhir/uv/ips/StructureDefinition/Patient-uv-ips
Id: paciente-ec
Title: "Paciente"
Description: "La persona dueña del resumen. El nombre y la fecha de nacimiento bastan para confirmar en persona que la ficha es suya. La cédula es opcional: la ley de datos personales pide usar solo lo necesario."
* ^status = #draft
* identifier ^slicing.discriminator.type = #value
* identifier ^slicing.discriminator.path = "system"
* identifier ^slicing.rules = #open
* identifier ^short = "Ninguno es obligatorio"
* identifier ^slicing.description = "Por el sistema que emite el número"
* identifier contains
    cedula 0..1 MS and
    pasaporte 0..* MS
* identifier[cedula] ^short = "Cédula ecuatoriana"
* identifier[cedula].type ^short = "Documento nacional de identidad"
* identifier[cedula].type = $tipoIdentificador#NI
* identifier[cedula].system 1..1 MS
* identifier[cedula].system ^short = "Dirección propuesta mientras el país no publique una oficial"
* identifier[cedula].system = $cedula
* identifier[cedula].value 1..1 MS
* identifier[cedula].value ^short = "Diez dígitos, sin guion"
* identifier[cedula].value obeys ec-cedula
* identifier[pasaporte] ^short = "Pasaporte, con el país que lo emite"
* identifier[pasaporte].type ^short = "Pasaporte"
* identifier[pasaporte].type = $tipoIdentificador#PPN
* identifier[pasaporte].system 1..1 MS
* identifier[pasaporte].system ^short = "El país emisor se escribe en assigner"
* identifier[pasaporte].system = $pasaporte
* identifier[pasaporte].value 1..1 MS
* identifier[pasaporte].value ^short = "Tal como está impreso"
* name.family MS
* name.family ^short = "Los dos apellidos, en una sola línea"
* name.given MS
* name.given ^short = "Un nombre en cada repetición"
* contact MS
* contact ^short = "A quién llamar en una emergencia"
* contact.name.text MS
* contact.name.text ^short = "Nombre y parentesco"
* contact.telecom MS
* contact.telecom ^short = "Teléfono"

Invariant: ec-cedula
Description: "La cédula tiene diez dígitos, una provincia del 01 al 24 o 30, un tercer dígito menor que 6 y un dígito verificador correcto (módulo 10)."
Severity: #error
Expression: "matches('^(0[1-9]|1[0-9]|2[0-4]|30)[0-5][0-9]{7}$') and (toChars().select(($this.toInteger() * (2 - $index mod 2)) mod 10 + ($this.toInteger() * (2 - $index mod 2)) div 10).aggregate($this + $total, 0) mod 10 = 0)"

Instance: cedula-ec
InstanceOf: NamingSystem
Usage: #definition
Title: "Cédula de identidad ecuatoriana"
Description: "Espacio de nombres propuesto para el número de cédula mientras el país no publique uno oficial."
* name = "CedulaEcuador"
* status = #draft
* kind = #identifier
* date = "2026-12-24"
* publisher = "Diego Francisco Granda Zhingre"
* responsible = "Dirección General de Registro Civil, Identificación y Cedulación"
* description = "Número de cédula que emite el Registro Civil de Ecuador. La dirección es una propuesta de esta guía, no una asignación oficial."
* jurisdiction = urn:iso:std:iso:3166#EC
* uniqueId.type = #uri
* uniqueId.value = $cedula
* uniqueId.preferred = true

Instance: pasaporte
InstanceOf: NamingSystem
Usage: #definition
Title: "Número de pasaporte"
Description: "Espacio de nombres propuesto para pasaportes de cualquier país. El país va en `assigner`."
* name = "Pasaporte"
* status = #draft
* kind = #identifier
* date = "2026-12-24"
* publisher = "Diego Francisco Granda Zhingre"
* description = "Número de pasaporte. El país emisor se escribe en assigner."
* uniqueId.type = #uri
* uniqueId.value = $pasaporte
* uniqueId.preferred = true

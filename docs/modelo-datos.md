# Modelo de datos

chasqui guarda datos en dos lugares que no comparten nada en claro: el teléfono del paciente y el servidor de enlaces.

## Ficha del paciente

La ficha es la misma en la app, en el QR y en la página para médicos. Está en [`PatientSummary.kt`](../core/src/commonMain/kotlin/io/github/diegofranciscog/chasqui/model/PatientSummary.kt).

```mermaid
erDiagram
    FICHA ||--|| PERSONA : describe
    FICHA ||--o{ ALERGIA : declara
    FICHA ||--o{ MEDICINA : declara
    FICHA ||--o{ PROBLEMA : declara
    FICHA ||--o{ EXAMEN : incluye
    FICHA ||--o{ VACUNA : incluye
    PERSONA ||--o| CONTACTO : "avisar a"
    ALERGIA }o--|| CONCEPTO : sustancia
    MEDICINA }o--|| CONCEPTO : "principio activo"
    PROBLEMA }o--|| CONCEPTO : diagnostico
    EXAMEN }o--|| CONCEPTO : prueba
    VACUNA }o--|| CONCEPTO : vacuna
    PERSONA {
        texto nombres
        texto apellidos
        fecha nacimiento
        enum sexo
        enum grupo_sanguineo
    }
    ALERGIA {
        enum gravedad
        texto reaccion
    }
    MEDICINA {
        texto concentracion
        texto indicacion
        fecha desde
        bool la_toma
    }
    EXAMEN {
        texto valor
        texto unidad
        fecha tomado
    }
    CONCEPTO {
        texto nombre
        enum sistema
        texto codigo
    }
```

| Campo | Tipo | Restricción | Regla o fuente |
|---|---|---|---|
| `person.givenName`, `person.familyName` | texto | obligatorios | El IPS exige nombre. |
| `person.birthDate` | fecha parcial | obligatoria | El IPS la exige. Con el nombre basta para confirmar la identidad en persona. |
| `person.sex` | `FEMALE`, `MALE`, `OTHER`, `UNKNOWN` | opcional | `administrative-gender` de FHIR. |
| `person.bloodType` | uno de ocho | opcional | LOINC 882-1. |
| `person.emergencyContact` | nombre y teléfono | opcional | Se puede quitar al compartir. |
| Fechas (`since`, `takenOn`, `givenOn`) | `AAAA`, `AAAA-MM` o `AAAA-MM-DD` | debe existir en el calendario | El paciente no siempre recuerda el día. FHIR admite la misma precisión. |
| `Concept.system` y `Concept.code` | ATC, CIE-10, LOINC o lista propia | van juntos o no van | Sin código, el nombre es texto libre. |
| `LabResult.value` | texto | obligatorio | Conserva los decimales del informe: `0.90` no es `0.9`. |
| `Medication.active` | sí o no | sí por defecto | Lo que ya no toma no entra en el QR. |
| `noKnownAllergies`, `noMedications`, `noConditions` | sí o no | no por defecto | "No tiene" no es lo mismo que "no se sabe" (`emptyReason` del IPS). |

La cédula no se guarda. La ley de datos personales pide usar solo lo necesario, y para esto no hace falta.

## En el teléfono

SQLite con el esquema en las migraciones [`1.sqm`, `2.sqm` y `3.sqm`](../data/src/commonMain/sqldelight/io/github/diegofranciscog/chasqui/data/db). Todo lo que habla de la persona va cifrado con AES-256-GCM, y la clave vive en Android Keystore o en el llavero de iOS.

```mermaid
erDiagram
    record {
        TEXT id PK
        TEXT kind "PERSON, ANSWERS, SETTINGS, ALLERGY, MEDICATION..."
        BLOB ciphertext
        INTEGER updated_at
    }
    signing_key {
        INTEGER id PK "siempre 1"
        BLOB private_ciphertext
        BLOB public_raw
    }
    share_event {
        TEXT id PK
        TEXT channel "QR o LINK"
        INTEGER created_at
        INTEGER expires_at
        INTEGER revoked_at
        BLOB ciphertext
    }
    official_catalog {
        INTEGER id PK "siempre 1"
        TEXT content "listas publicadas, en JSON"
        INTEGER fetched_at
    }
```

| Tabla | Para qué | Qué queda en claro |
|---|---|---|
| `record` | Una fila por dato de la ficha | El tipo y la fecha de cambio, para ordenar sin descifrar todo |
| `signing_key` | La clave que firma los QR; solo una fila | La clave pública |
| `share_event` | Con quién se compartió, y cómo anular un enlace | El canal y las fechas |
| `official_catalog` | Las últimas listas oficiales, para usarlas sin internet | Todo: son públicas y las mismas para cualquiera |

"Borrar todo" destruye la clave antes de borrar las filas: aunque quede una copia del archivo, ya no se puede leer.

## Listas oficiales

La corrida diaria publica un solo archivo, [`catalogos/v1.json`](https://diegofranciscog.github.io/chasqui/catalogos/v1.json). La app y la página lo comprueban completo antes de usarlo; si algo no cuadra, siguen con el anterior.

| Campo | Tipo | Regla |
|---|---|---|
| `version` | número | Siempre 1. Otro valor se rechaza. |
| `checkedOn` | fecha | Día de la última corrida. |
| `medicines.source`, `safetyReports.source` | nombre y dirección | Solo sitios `gob.ec`. |
| `medicines.readOn`, `safetyReports.readOn` | fecha | Día en que esa lista se leyó de verdad. Es anterior a `checkedOn` si la fuente no respondió. |
| `medicines.items` | código ATC, nombre y concentraciones | Al menos 300, y no menos del 85 % de la vez anterior. |
| `safetyReports.items` | número, título, fecha, dirección y códigos ATC | Al menos 80. Sin códigos si no se reconoció la medicina. |

## En el servidor de enlaces

PostgreSQL 18 con migraciones [Flyway](../server/src/main/resources/db/migration).

```mermaid
erDiagram
    health_link ||--o{ link_access : registra
    health_link {
        BYTEA id_hash PK "SHA-256 del identificador"
        BYTEA manage_hash UK "SHA-256 del código de control"
        TEXT content_type
        TEXT ciphertext "JWE, hasta 1 000 000 de caracteres"
        BYTEA passcode_salt
        BYTEA passcode_hash
        SMALLINT remaining_attempts "10 al crear"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ expires_at
    }
    link_access {
        BIGINT id PK
        BYTEA id_hash FK
        TEXT recipient "hasta 120 caracteres"
        BOOLEAN granted
        TIMESTAMPTZ accessed_at
    }
```

| Campo | Restricción | Regla |
|---|---|---|
| `id_hash`, `manage_hash` | 32 bytes, únicos | Quien robe la base no puede reconstruir los enlaces. |
| `ciphertext` | hasta 1 000 000 de caracteres | El servidor recibe el archivo cifrado y nunca la clave. |
| `passcode_salt`, `passcode_hash` | los dos o ninguno | El código de acceso no se guarda en claro. |
| `remaining_attempts` | 0 o más | Con 0 el enlace queda bloqueado, como pide SMART Health Links. |
| `expires_at` | después de `created_at`, entre 5 minutos y 30 días | Los vencidos se borran cada 10 minutos. |
| `link_access.id_hash` | `ON DELETE CASCADE` | Al anular un enlace también se borra quién lo abrió. |

## Correspondencia con FHIR

| Ficha | Recurso FHIR R4 | Perfil |
|---|---|---|
| Documento | `Bundle` y `Composition` | [`documento-resumen-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/documento-resumen-ec/), [`resumen-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/resumen-ec/) |
| Persona y contacto | `Patient` | [`paciente-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/paciente-ec/) |
| Alergia | `AllergyIntolerance` | [`alergia-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/alergia-ec/) |
| Medicina | `MedicationStatement` | [`medicacion-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/medicacion-ec/) |
| Problema | `Condition` | [`problema-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/problema-ec/) |
| Examen y grupo sanguíneo | `Observation` | [`examen-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/examen-ec/) |
| Vacuna | `Immunization` | [`vacuna-ec`](https://diegofranciscog.github.io/chasqui/fhir/StructureDefinition/vacuna-ec/) |

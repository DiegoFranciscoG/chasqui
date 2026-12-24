# chasqui

Tu resumen médico en el teléfono, listo para que cualquier médico lo lea con un código QR y sin internet.

[![CI](https://github.com/DiegoFranciscoG/chasqui/actions/workflows/ci.yml/badge.svg)](https://github.com/DiegoFranciscoG/chasqui/actions/workflows/ci.yml)
![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin_Multiplatform-2.5-7F52FF)
![Compose](https://img.shields.io/badge/Compose_Multiplatform-1.13-4285F4)
![FHIR](https://img.shields.io/badge/HL7_FHIR-R4_·_IPS_2.0-E31837)
![Svelte](https://img.shields.io/badge/Svelte-5-FF3E00)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1)
![JAX](https://img.shields.io/badge/JAX-0.12-A435F0)
![Licencia](https://img.shields.io/badge/licencia-MIT-blue)

**Demo:** [diegofranciscog.github.io/chasqui](https://diegofranciscog.github.io/chasqui/). No necesita cuenta. Toca "Escribir mi ficha", anota una alergia y una medicina, y guarda tu código. Otro teléfono con la misma página abierta lo lee. Lo que escribes no sale de tu navegador.
**Guía FHIR:** [diegofranciscog.github.io/chasqui/fhir](https://diegofranciscog.github.io/chasqui/fhir/)

> Lo que escribes se queda en tu teléfono o en tu navegador. chasqui es un proyecto de portafolio: no es un dispositivo médico, no reemplaza tu historia clínica y nadie externo ha revisado su seguridad. El servidor de enlaces es solo para pruebas con personas ficticias.

![Portada de la página para médicos: cinco cuerdas de lana con nudos sobre fondo amarillo y el titular "Lee los nudos"](docs/img/web-portada.webp)

![Ficha abierta en la computadora del médico: alergias, medicinas, problemas, exámenes y vacunas, cada una en su cuerda](docs/img/web-ficha.webp)

![Escribir la ficha en la página: los datos arriba, una cuerda por cada parte y el código que cambia a la derecha](docs/img/web-escribir.webp)

![Cuatro pantallas de la app: bienvenida, ficha, elegir qué mostrar y código QR](docs/img/app.webp)

![Otras cuatro pantallas: medicinas con el aviso de ARCSA, cambiar una medicina, ajustes con la fecha de las listas y modo oscuro](docs/img/app-2.webp)

Las pantallas de la app salen del mismo código que corre en Android y iPhone, dibujadas en una computadora con Compose. La persona de las capturas es ficticia: ninguna ficha real entra en este repositorio. Las medicinas y los reportes de ARCSA sí son verdaderos.

## Problema que resuelve

- En Ecuador cada red de salud guarda lo suyo. El Ministerio de Salud Pública reconoce sistemas aislados con registros duplicados, y calcula que el 76 % de sus sistemas informáticos es obsoleto y no interopera.
- En 2026 se contrató una plataforma para 1742 establecimientos públicos. Quien se atiende además en el IESS o en un consultorio privado sigue llevando sus papeles en una funda.
- En una emergencia el paciente llega solo, asustado o sin recordar el nombre de lo que toma. Y puede no haber señal.
- El país todavía no tiene una guía nacional de FHIR, el estándar con que los hospitales comparten fichas.

Fuentes y supuestos en [docs/investigacion.md](docs/investigacion.md).

## Funcionalidades

**App del paciente (Android y iPhone)**
- Guarda alergias, medicinas, problemas de salud, exámenes y vacunas, con códigos ATC, CIE-10 y LOINC elegidos por nombre.
- Muestra un QR firmado con lo que la persona decide mostrar. Funciona en modo avión.
- Crea un enlace que vence, con código de acceso. Permite ver quién lo abrió y anularlo.
- Lee recetas impresas con la cámara. La foto no sale del teléfono, y nada se guarda sin que la persona lo revise.
- Pone junto a cada medicina el último reporte de seguridad que ARCSA publicó sobre ella, con su fecha y el documento.
- Avisa si una medicina es del grupo al que declara alergia o si repite otra que ya toma.
- Distingue "no tiene alergias" de "no lo ha llenado".

**Listas oficiales que se actualizan solas**
- Cada madrugada una corrida programada lee el Cuadro Nacional de Medicamentos Básicos (CONASA) y los reportes de seguridad de ARCSA, y publica las dos listas con su origen y su fecha.
- La app y la página descargan la última una vez al día. Sin internet siguen con la que ya tenían.
- Si una página oficial no responde, o devuelve una lista incompleta, se conserva la anterior con la fecha de entonces.

**Página para pacientes**
- Cualquiera escribe su ficha en el navegador, ve el código cambiar con cada dato y lo guarda como imagen. No hay cuenta y no se envía nada.

**Página para médicos**
- Escanea el código con la cámara o desde una foto. Se instala y abre sin internet.
- Comprueba la firma. Si alguien cambió un solo carácter, no muestra ningún dato.
- Copia el resumen en texto, lo imprime o guarda el archivo FHIR. Se cierra sola a los diez minutos sin uso.

**Guía FHIR para Ecuador**
- Ocho perfiles basados en el International Patient Summary, escritos en FSH, con la cédula validada y listas de códigos de uso local.
- Es una propuesta abierta, no una norma del Ministerio ni de HL7.

![Página del perfil Paciente: cada elemento con su presencia, contenido y explicación en español](docs/img/guia-paciente.webp)

## Arquitectura

```mermaid
flowchart LR
    subgraph telefono["Teléfono del paciente"]
        app["App Compose<br/>Android y iPhone"]
        datos[("SQLite cifrado<br/>clave en Keystore o llavero")]
        lector["Lector de recetas<br/>modelo de 238 KB"]
        app --- datos
        app --- lector
    end
    subgraph nucleo["core: Kotlin compartido"]
        fhir["FHIR, firma, QR,<br/>avisos y catálogos"]
    end
    subgraph medico["Navegador del médico"]
        web["Página Svelte<br/>funciona sin internet"]
    end
    servidor["Servidor de enlaces<br/>Ktor"]
    bd[("PostgreSQL<br/>solo archivos cifrados")]
    guia["Guía FHIR en FSH"]
    oficial["CONASA y ARCSA<br/>páginas públicas"]
    listas["Corrida diaria en Python<br/>lista con origen y fecha"]

    app -- "QR firmado, sin internet" --> web
    app -- "ficha cifrada" --> servidor --- bd
    servidor -- "ficha cifrada" --> web
    app -. "la clave viaja en el enlace" .-> web
    oficial -- "cada madrugada" --> listas
    listas -- "una vez al día" --> app
    listas -- "al abrir" --> web
    fhir --- app
    fhir --- web
    guia -. "valida lo que escribe" .- fhir
```

| Carpeta | Qué contiene |
|---|---|
| [`core/`](core) | Modelo de la ficha, FHIR, firma, QR, enlaces, avisos y lector de recetas. Un solo código para Android, iOS, JVM y JavaScript. |
| [`sources/`](sources) | Lector del cuadro nacional de medicamentos y de los reportes de ARCSA. |
| [`data/`](data) | Guardado cifrado en el teléfono, descarga de las listas y cliente del servidor de enlaces. |
| [`mobile/`](mobile) | App en Compose Multiplatform. Es una compilación de Gradle aparte, porque necesita el SDK de Android. |
| [`viewer/`](viewer) | Página en Svelte para leer una ficha y para escribir la propia. |
| [`server/`](server) | Servidor de enlaces en Ktor. |
| [`ig/`](ig) y [`conformance/`](conformance) | Guía FHIR y las pruebas que pasan las fichas por el validador de HL7. |
| [`rxmodel/`](rxmodel) | Entrenamiento del modelo que separa medicina, dosis y frecuencia. |
| [`catalogs/`](catalogs) | Listas que viajan dentro de la app y la página, para que funcionen desde el primer día sin internet. |
| [`art/`](art) | Las cuerdas de lana, dibujadas hilo por hilo con Blender. |

## Stack y por qué

| Tecnología | Por qué |
|---|---|
| Kotlin Multiplatform 2.5 | La firma, el QR y las reglas médicas se escriben y se prueban una vez, y corren igual en Android, iPhone y el navegador. |
| Compose Multiplatform 1.13 | Una sola interfaz para los dos teléfonos, incluida la lana. |
| HL7 FHIR R4, IPS y FSH | Es lo que otros sistemas de salud ya entienden. FSH permite revisar los perfiles como código. |
| SMART Health Cards y Links | Formatos abiertos para QR y enlaces de salud. No hizo falta inventar uno. |
| Svelte 5 y WebAssembly | Página pequeña que abre rápido en computadoras viejas y sigue sin red. |
| Ktor 3 y PostgreSQL 18 | Servidor pequeño: cinco rutas y dos tablas. |
| Python y pdfplumber | El cuadro nacional se publica en PDF. pdfplumber lee las tablas por sus líneas, y las pruebas usan un documento con el mismo dibujo. |
| JAX | Red convolucional de una dimensión, exportada a 8 bits y ejecutada en Kotlin sin bibliotecas nativas. |

## Modelo de datos

La ficha, la base del teléfono y la del servidor están en [docs/modelo-datos.md](docs/modelo-datos.md), con diagramas y reglas.

## Ejecutar en local

### Con Docker

```bash
cp .env.example .env   # y cambia la contraseña
docker compose up --build
```

- Página para médicos: http://localhost:8081
- Servidor de enlaces: http://localhost:8080/health
- El servicio `demo` escribe en el registro un enlace con una ficha de prueba, de una persona ficticia. Su código de acceso es `capuli`.

### Sin Docker

Necesitas JDK 21 y Node 22.12 o superior.

```bash
./gradlew :core:jsNodeProductionLibraryDistribution   # el núcleo para la web
cd viewer && npm ci && npm run dev                    # http://localhost:5173
```

### La app

Con Android Studio, abre la carpeta `mobile/`. Desde la terminal, con el SDK de Android instalado:

```bash
./gradlew -p mobile :android:installDebug
```

Para iPhone hace falta una Mac con Xcode y [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```bash
cd mobile/ios && xcodegen generate && open Chasqui.xcodeproj
```

### Las listas oficiales

```bash
cd sources && pip install -e ".[dev]" && cd ..
python -m sources --out viewer/public/catalogos/v1.json   # lee CONASA y ARCSA ahora
python -m sources --out /tmp/v1.json --update-catalog      # y pone al día catalogs/medicines.csv
```

### La guía FHIR y el modelo

```bash
cd ig && npm ci && npm run build            # deja la guía en ig/sitio
./gradlew :conformance:test                 # valida las fichas contra la guía

cd rxmodel && pip install -e ".[dev]"
python -m rxmodel.train --out weights
```

## Variables de entorno

| Variable | Para qué | Obligatoria |
|---|---|---|
| `POSTGRES_PASSWORD` | Contraseña de la base en Docker Compose | Sí |
| `CHASQUI_DB_URL`, `CHASQUI_DB_USER`, `CHASQUI_DB_PASSWORD` | Conexión del servidor a PostgreSQL | Sí, sin Docker |
| `CHASQUI_PUBLIC_URL` | Dirección pública del servidor, con la que se arman los enlaces | Sí |
| `CHASQUI_VIEWER_ORIGINS` | Páginas que pueden leer enlaces, separadas por comas. No admite `*` | Sí |
| `CHASQUI_TRUST_PROXY` | `true` solo detrás de un proxy propio | No |
| `PORT` | Puerto del servidor, 8080 por defecto | No |

## API

| Ruta | Qué hace |
|---|---|
| `POST /api/links` | Guarda una ficha ya cifrada y devuelve su enlace y un código de control |
| `GET /api/links` | Muestra quién abrió el enlace |
| `DELETE /api/links` | Anula el enlace y borra el archivo |
| `POST /m/{id}` | Entrega la ficha cifrada, según SMART Health Links |
| `GET /health` | Estado del servidor y la base |

Especificación en [docs/openapi.yaml](docs/openapi.yaml) y peticiones de ejemplo en [docs/ejemplos.http](docs/ejemplos.http).

## Tests y cobertura

| Parte | Qué se prueba |
|---|---|
| Núcleo, datos y servidor | 97 % de líneas. El núcleo corre en JVM y en Node; el servidor, contra PostgreSQL real. |
| Listas oficiales | El lector completo contra copias con el mismo formato de las dos páginas; páginas caídas, listas cortas y archivos dañados. |
| App | Once recorridos completos en Compose, y un lector de QR independiente que lee el código desde los píxeles de la pantalla. |
| Página | En Chromium, en computadora y teléfono: escribir una ficha y volver a leerla desde la imagen guardada, foto del código, enlace con código de acceso, sin internet, cierre automático y accesibilidad con axe. |
| Guía | El validador de HL7 acepta las fichas de la app y rechaza las mal hechas. |
| Modelo | El archivo entregado da las mismas respuestas que en el entrenamiento, en Python y en Kotlin. |

```bash
./gradlew :core:jvmTest :core:jsNodeTest :data:jvmTest :server:test koverLog
cd sources && pytest
cd viewer && npm run check && npm test && npm run build && npm run e2e
./gradlew -p mobile :ui:jvmTest
```

### Qué tan bien lee recetas

Medido con recetas generadas por el propio proyecto. Una receta cuenta como perfecta si todos sus datos salieron bien.

| Prueba | F1 por dato | Recetas perfectas |
|---|---|---|
| Medicinas conocidas | 1,000 | 100 % |
| Medicinas que nunca vio | 0,991 | 91 % |
| Medicinas que nunca vio, con errores de cámara | 0,987 | 87 % |
| Un formato de receta que nunca vio | 0,958 | 47 % |

El último número es el que más importa: con un formato nuevo se equivoca en algo la mitad de las veces. No se probó con recetas reales ni con letra manuscrita. Por eso la app siempre pide revisar antes de guardar.

## Despliegue

- La página y la guía se publican en GitHub Pages después de cada CI en verde, y otra vez cada madrugada con las listas oficiales recién leídas ([publicar.yml](.github/workflows/publicar.yml)).
- GitHub apaga las corridas programadas de un repositorio que pasa 60 días sin cambios. Se vuelven a encender con un clic en la pestaña Actions.
- [fuentes.yml](.github/workflows/fuentes.yml) prueba el lector contra las páginas reales cuando cambia.
- El servidor de enlaces es una imagen de Docker sin estado. Necesita PostgreSQL y HTTPS por delante.
- El APK y la compilación para iPhone se lanzan a mano desde la pestaña Actions ([movil.yml](.github/workflows/movil.yml)).

## Seguridad aplicada

- Ficha cifrada en el teléfono con AES-256-GCM. La clave vive en Android Keystore o en el llavero de iOS, y "Borrar todo" la destruye.
- El servidor recibe archivos ya cifrados y nunca la clave. Los identificadores y códigos se guardan como hash, y diez códigos equivocados bloquean el enlace.
- El QR va firmado con ES256. Una clave que viaja dentro del código solo vale como "declarado por el paciente"; nadie puede hacerse pasar por un hospital.
- La lista oficial se descarga completa, así que la petición es igual para todos y no revela qué toma nadie. Un archivo dañado, o con enlaces fuera de `gob.ec`, se rechaza entero.
- Página sin rastreadores ni servicios externos, con política de contenido estricta. Lo que llega en un código se muestra siempre como texto.
- La app no pide permiso de cámara, bloquea las capturas de pantalla en Android y queda fuera de las copias de seguridad en la nube.
- Contenedores sin root, de solo lectura y sin privilegios. gitleaks y Trivy en cada cambio.

Modelo de amenazas en [SECURITY.md](SECURITY.md).

## Decisiones técnicas

- **El paciente firma, no una institución.** Es un desvío consciente de SMART Health Cards. La firma prueba que nadie cambió la ficha, no que un médico la revisara, y la página lo dice con esas palabras.
- **La ficha entera cabe en un QR.** La de prueba, con 14 datos, ocupa un código de 1693 caracteres. Se lee de la pantalla de un teléfono, así que se admite un código más denso que el que recomienda el estándar para papel.
- **Un modelo de 238 KB en lugar de un servicio en la nube.** Una receta es un dato de salud, y no debería salir del teléfono para que una máquina la lea.
- **Las listas se publican, no se confirman en el repositorio.** La corrida diaria no crea commits. La app lleva dentro una copia para el primer día y para cuando no hay señal.
- **Solo dos listas se actualizan solas.** Son las que tienen una página oficial que se puede leer sin cuenta. CIE-10, LOINC y las vacunas cambian poco o piden registro, así que se revisan a mano.
- **Ante la duda, un reporte no se pone junto a ninguna medicina.** El de gotas de diclofenaco no es el de las pastillas, y una nota sobre una crema con tres ingredientes no habla de cada uno por separado. Un cruce equivocado podría hacer que alguien deje su tratamiento.
- **Los reportes de más de tres años no se muestran junto a la medicina.** Siguen en la página de ARCSA, pero una alarma vieja en el teléfono asusta sin ayudar.
- **Sin SNOMED CT.** Ecuador no es miembro de SNOMED International. Las alergias que no son a medicamentos usan una lista propia de 14 códigos.
- **La cédula no se guarda.** Para confirmar en persona que la ficha es de alguien bastan su nombre y su fecha de nacimiento. La guía la define para quien sí la necesite.
- **Un quipu como interfaz.** Los chasquis llevaban noticias en cuerdas anudadas. Aquí cada parte de la ficha es una cuerda y cada dato es un nudo, con su nombre siempre escrito.

## Roadmap

- [ ] Probar la lectura con recetas reales donadas y anonimizadas
- [ ] Ficha de un familiar a cargo
- [ ] Textos en kichwa, revisados por hablantes

## Fuentes de datos y licencias

- Código bajo licencia [MIT](LICENSE).
- Letras: Atkinson Hyperlegible Next, del Braille Institute, y Special Gothic Expanded One, ambas con licencia [SIL OFL 1.1](docs/licencias).
- Medicinas: [Cuadro Nacional de Medicamentos Básicos](https://cnmb.gob.ec/es) del Consejo Nacional de Salud, catálogo de compras públicas de SERCOP y clasificación ATC de la OMS.
- Reportes de seguridad: [ARCSA](https://www.controlsanitario.gob.ec/reportes-de-farmacovigilancia/). chasqui enlaza el documento original y no lo copia.
- Exámenes: este material contiene contenido de LOINC (http://loinc.org). LOINC es copyright de Regenstrief Institute, Inc. y el LOINC Committee, y se distribuye sin costo bajo la licencia de http://loinc.org/license.
- La lista completa de fuentes está en [docs/investigacion.md](docs/investigacion.md).

## Autor

**Diego Francisco Granda Zhingre**. [GitHub](https://github.com/DiegoFranciscoG) y [LinkedIn](https://www.linkedin.com/in/diego-francisco-g-61b793254/).

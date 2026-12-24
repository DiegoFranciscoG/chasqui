# Investigación

Qué se consultó antes de diseñar chasqui y qué se tomó de cada fuente. Todas las consultas son del 24 de diciembre de 2026.

## El problema en Ecuador

| # | Fuente | Qué se tomó |
|---|---|---|
| 1 | [Política Nacional de Transformación Digital del Sector Salud, MSP, 14 nov 2024](https://www.salud.gob.ec/wp-content/uploads/2025/07/polItica_nacional_de_transformaciOn_digital_del_sector_salud_14nov2024___.pdf) | El propio Ministerio describe sistemas aislados con registros duplicados (p. 30) y calcula que el 76 % de sus sistemas informáticos es obsoleto y no interopera (p. 28). La red pública junta a MSP, IESS, Fuerzas Armadas y Policía, y aparte está la red privada (p. 9). |
| 2 | [Vistazo, 9 sep 2026](https://www.vistazo.com/actualidad/2026-09-09-ministerio-salud-apuesta-plataforma-240-millones-medicinas-hospitales-HD11216100) | El MSP adjudicó por siete años y 240 millones de dólares una plataforma con historia clínica para 1742 establecimientos públicos. La nota no menciona al IESS ni a los privados dentro del contrato. |
| 3 | [E-Health Reporter, 15 abr 2026](https://ehealthreporter.com/ecuador-define-su-modelo-nacional-de-interoperabilidad-en-salud/) | El MSP y el BID trabajan en el modelo nacional de interoperabilidad, dentro de la Ruta Panamericana de Salud Digital. |
| 4 | [Registro de paquetes FHIR, Ecuador](https://packages.fhir.org/jurisdictions/EC) | No hay guía nacional base publicada. La versión en uso es R4; hay 4 proyectos y 2 recursos registrados. |
| 5 | [Tibanquiza y Miranda, *Perfiles* 34 (2025)](https://scielo.senescyt.gob.ec/pdf/perfiles/v1n34/2477-9105-perfiles-1-34-00042.pdf) | En un hospital de Riobamba, el 14,21 % de 598 medicinas recetadas a adultos mayores era potencialmente inapropiado; la más frecuente, diclofenaco. Por eso la ficha avisa de alergias y duplicados. |

## Normas que condicionan el diseño

| # | Fuente | Qué se tomó |
|---|---|---|
| 6 | [Ley Orgánica de Protección de Datos Personales](https://www.gob.ec/regulaciones/ley-organica-proteccion-datos-personales), R. O. 459, 26 may 2021 ([texto](https://www.gob.ec/sites/default/files/regulations/2022-08/Ley-Org%C3%A1nica-Protecci%C3%B3n-Datos-Personales.pdf)) | Los datos de salud son de categoría especial (art. 25) y piden consentimiento expreso (art. 26). Minimización (art. 10 e), acceso (13), eliminación (15), portabilidad (17) y seguridad (37). |
| 7 | [Acuerdo Ministerial 5216](https://www.salud.gob.ec/wp-content/uploads/2022/09/A.M.-5216-Reglamento-de-informacion-confidencial-en-SNS.pdf), R. O. Supl. 427, 29 ene 2015 | Confidencialidad de la información de salud. chasqui no es una historia clínica ni la reemplaza: es un resumen que lleva el paciente. |
| 8 | [Acuerdo Ministerial 00115-2021, Historia Clínica Única](https://derechoecuador.com/registro-oficial-no378-martes-26-de-enero-de-2021/), R. O. 378, 26 ene 2021 | La historia clínica es del establecimiento y tiene su propio reglamento. La página para médicos deja copiar el resumen para pegarlo allí. |
| 9 | [Cuadro Nacional de Medicamentos Básicos, 12.ª revisión](https://cnmb.gob.ec/es), CONASA. A. M. 00007-2026, [R. O. 1.er Supl. 363, 7 sep 2026](https://www.lexis.com.ec/noticias/registro-oficial-del-dia-ecuador-publica-la-decimosegunda-revision-del-cuadro-de-medicamentos-basicos-1) | Los 512 principios activos con su código ATC y sus concentraciones. La página enlaza siempre el documento vigente, y de ahí lo toma la corrida diaria. |
| 10 | [Medicamentos vigentes en compras públicas, SERCOP, 22 may 2025](https://portal.compraspublicas.gob.ec/sercop/wp-content/uploads/2025/05/MEDICAMENTOS-VIGENTES_22_05_2025.pdf) | Sirvió para armar la primera lista. Todo lo que traía ya viene en el cuadro nacional; en `catalogs/`, lo que no está en el cuadro va marcado `atc`. |
| 17 | [Reportes de farmacovigilancia, ARCSA](https://www.controlsanitario.gob.ec/reportes-de-farmacovigilancia/) | 118 reportes numerados desde 2016, cada uno con su documento. Se leen cada madrugada y se unen a la medicina por nombre o por grupo ATC. Al probar el lector con la página real, el 24 dic 2026, se compararon 20 reportes con su documento: de ahí salió la regla de no mostrar junto a ninguna medicina los que dejan dudas. |
| 18 | [Reporte 117, progestágenos](https://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2026/07/REPORTE-DE-SEGURIDAD-No.-117-RIESGO-DE-MENINGIOMA-ASOCIADO-AL-USO-DE-ALGUNOS-PROGESTAGENOS-06-07-2026.pdf) y [reporte 99, ARA II](https://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2025/03/REPORTE-DE-SEGURIDAD-No.-099-Medicamentos-antagonistas-del-receptor-de-angiotensina-II-ARA-II.pdf) | Qué medicinas incluye cada familia. ARCSA pide no dejar el tratamiento por cuenta propia, y la app repite ese consejo junto al aviso. |

## Estándares

| # | Fuente | Qué se tomó |
|---|---|---|
| 11 | [International Patient Summary 2.0.0](https://hl7.org/fhir/uv/ips/) | Secciones obligatorias, códigos de cada sección y forma de decir "no tiene" o "no se sabe". |
| 12 | [SMART Health Cards](https://hl7.org/fhir/uv/smart-health-cards-and-links/cards-specification.html) | Formato del QR: JWS ES256 comprimido, escrito en números. |
| 13 | [SMART Health Links](https://hl7.org/fhir/uv/smart-health-cards-and-links/links-specification.html) | Enlace cifrado, código de acceso y respuestas del servidor. |
| 14 | [RFC 7515](https://www.rfc-editor.org/rfc/rfc7515), [7516](https://www.rfc-editor.org/rfc/rfc7516) y [7638](https://www.rfc-editor.org/rfc/rfc7638) | Firma, cifrado y huella de las claves. |
| 15 | [Miembros de SNOMED International](https://www.snomed.org/members) | Ecuador no aparece, así que SNOMED CT no se usa. |
| 16 | [LOINC](https://loinc.org/license/), [ATC de la OMS](https://www.whocc.no/atc_ddd_index/) y CIE-10 | Códigos de exámenes, medicinas y problemas. |

## Qué existe y qué aporta chasqui

Ya hay aplicaciones que muestran un historial médico con un código QR: QRmed, Sístole, MiSalut y ClinIQ son algunas. chasqui no inventa esa idea. Lo que agrega es:

1. **Una guía FHIR abierta para Ecuador**, con perfiles, reglas y ejemplos que cualquiera puede usar sin usar la app.
2. **Comprobación sin internet.** El QR lleva la ficha completa y su firma. No abre una página ni consulta un servidor.
3. **Lectura de recetas dentro del teléfono**, con un modelo propio de 238 KB. La foto no sale del equipo.
4. **Un servidor que no puede leer lo que guarda**, porque la clave viaja en el enlace y nunca llega a él.

## Qué se actualiza solo y qué no

| Lista | Origen | Cómo se pone al día |
|---|---|---|
| Medicinas | CONASA | Cada madrugada |
| Reportes de seguridad | ARCSA | Cada madrugada |
| Problemas de salud | CIE-10 de la OMS | A mano. El Ministerio anunció en [julio de 2026](https://www.salud.gob.ec/?p=112828) que pasará a CIE-11, sin publicar un catálogo ni una fecha. |
| Exámenes | LOINC | A mano. Descargar cada versión pide una cuenta. |
| Vacunas | [Calendario del Ministerio, julio de 2026](https://www.salud.gob.ec/wp-content/uploads/2026/07/INFOGRAFI%CC%81A-2026-07-VACUNACIO%CC%81N.pdf) | A mano. Es una infografía sin códigos. |
| Establecimientos | No se usan | La ficha no guarda dónde se atiende la persona, así que no hace falta la lista. |

## Supuestos

Lo que no se pudo confirmar en una fuente oficial. Conviene revisarlo antes de usar chasqui con personas reales.

- **Cédula.** La regla del dígito verificador (módulo 10) es de uso general, pero no se encontró una publicación del Registro Civil que la describa.
- **Medicinas marcadas `atc`.** Son de uso común y no están en el Cuadro Nacional de Medicamentos Básicos. Su código sale de la clasificación de la OMS.
- **Familias de medicinas en los reportes.** Cuando un título nombra una familia, como "estatinas", se une con su grupo ATC. Esa tabla se escribió a mano, y un reporte nuevo sobre otra familia queda sin unir hasta que se agregue.
- **Contenido de una receta.** El modelo de lectura sigue el formato habitual. No se pudo leer el texto vigente del acuerdo que lo regula (A. M. 00031-2020 y su reforma 00052-2022).
- **Lectura de recetas.** El modelo se entrenó y midió con recetas generadas por el propio proyecto. No se probó con recetas reales ni con letra manuscrita.
- **Firma del paciente.** SMART Health Cards supone que firma una institución. Aquí firma el teléfono del paciente y la clave pública viaja en la tarjeta. Otros lectores mostrarán los datos con emisor desconocido.
- **Tamaño del QR.** El estándar recomienda no pasar de 1195 caracteres por código. La ficha de prueba ocupa 1693, y chasqui admite hasta 2070 porque el código se lee de una pantalla y no de papel.

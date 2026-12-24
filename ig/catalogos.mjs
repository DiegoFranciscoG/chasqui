// Convierte catalogs/*.csv en CodeSystem y ValueSet, para que la app, la web y la guía usen los mismos códigos.
import { readFileSync, writeFileSync } from 'node:fs';

const rows = (name) =>
  readFileSync(new URL(`../catalogs/${name}.csv`, import.meta.url), 'utf8')
    .trim()
    .split('\n')
    .slice(1)
    .map((line) => line.split(','));

const valueSet = (name, id, title, description, codes) => `ValueSet: ${name}
Id: ${id}
Title: "${title}"
Description: "${description}"
* ^status = #draft
${codes.map(([system, code]) => `* ${system}#${code}`).join('\n')}
`;

const allergens = rows('allergens');
const own = allergens.filter(([system]) => system === 'local');

const codeSystem = `CodeSystem: AlergenosEcCS
Id: alergenos-ec
Title: "Alérgenos que no son medicamentos"
Description: "Alimentos, insectos y materiales frecuentes. Existe porque Ecuador no es miembro de SNOMED International y sus códigos no se pueden usar aquí sin licencia."
* ^url = "https://diegofranciscog.github.io/chasqui/fhir/CodeSystem/alergenos-ec"
* ^status = #draft
* ^caseSensitive = true
* ^content = #complete
${own.map(([, code, name]) => `* #${code} "${name}"`).join('\n')}
`;

const parts = [
  '// Generado desde catalogs/ con "npm run catalogos". No editar.\n',
  codeSystem,
  valueSet(
    'AlergenosEc',
    'alergenos-ec',
    'Alérgenos',
    'Grupos ATC para medicamentos y códigos propios para lo demás.',
    allergens.map(([system, code]) => [system === 'local' ? 'AlergenosEcCS' : '$atc', code]),
  ),
  valueSet(
    'MedicinasEc',
    'medicinas-ec',
    'Medicinas del cuadro nacional y otras de uso común',
    'Principios activos en ATC: los del Cuadro Nacional de Medicamentos Básicos, 12.ª revisión (CONASA, 2026), más otros de venta frecuente en el país.',
    rows('medicines').map(([code]) => ['$atc', code]),
  ),
  valueSet(
    'ProblemasEc',
    'problemas-ec',
    'Problemas de salud frecuentes',
    'Códigos CIE-10 que un paciente suele conocer de sí mismo.',
    rows('conditions').map(([code]) => ['$cie10', code]),
  ),
  valueSet(
    'ExamenesEc',
    'examenes-ec',
    'Exámenes frecuentes',
    'Códigos LOINC de control de enfermedades crónicas.',
    rows('labs').map(([code]) => ['$loinc', code]),
  ),
  valueSet(
    'VacunasEc',
    'vacunas-ec',
    'Vacunas',
    'Vacunas del esquema nacional, en grupos ATC.',
    rows('vaccines').map(([code]) => ['$atc', code]),
  ),
];
writeFileSync(new URL('input/fsh/catalogos.fsh', import.meta.url), parts.join('\n'));

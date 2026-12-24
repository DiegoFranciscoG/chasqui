// Arma la guía como sitio estático en sitio/: una página por perfil en su propia URL canónica, el JSON al lado
// y el paquete que instalan las herramientas FHIR.
import { execFileSync } from 'node:child_process';
import { cpSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { marked } from 'marked';

const here = fileURLToPath(new URL('.', import.meta.url));
const out = join(here, 'sitio');
const BASE = 'https://diegofranciscog.github.io/chasqui/fhir/';
const REPO = 'https://github.com/DiegoFranciscoG/chasqui';

const escape = (text) =>
  String(text ?? '').replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
const readJson = (path) => JSON.parse(readFileSync(path, 'utf8'));
const write = (path, text) => {
  mkdirSync(join(out, path, '..'), { recursive: true });
  writeFileSync(join(out, path), text);
};

const generated = join(here, 'fsh-generated/resources');
const guide = readJson(join(generated, 'ImplementationGuide-io.github.diegofranciscog.chasqui.json'));
const { version, publisher, jurisdiction } = guide;

/** SUSHI deja estos datos para la herramienta de publicación de HL7, que aquí no se usa. */
const resources = readdirSync(generated)
  .filter((name) => name.endsWith('.json') && !name.startsWith('ImplementationGuide'))
  .map((name) => readJson(join(generated, name)))
  .map((r) => (r.resourceType === 'NamingSystem' ? r : { ...r, version, experimental: true, publisher, jurisdiction }));

const pathOf = (r) => `${r.resourceType}/${r.id}`;
const titleOf = (r) => r.title ?? { 'cedula-ec': 'Cédula de identidad', pasaporte: 'Número de pasaporte' }[r.id];
const byUrl = new Map(resources.map((r) => [r.url ?? BASE + pathOf(r), r]));

/** Convierte una URL canónica en un enlace: a esta guía si es propia y a la fuente si no lo es. */
function link(url, root) {
  const own = byUrl.get(url);
  if (own) return `<a href="${root}${pathOf(own)}/">${escape(titleOf(own))}</a>`;
  const name = url.split('/').pop();
  const page = url.startsWith('http://hl7.org/fhir/uv/ips/StructureDefinition/')
    ? `https://hl7.org/fhir/uv/ips/STU2/StructureDefinition-${name}.html`
    : url;
  return `<a href="${escape(page)}">${escape(name)}</a>`;
}

const page = ({ title, lead, body, root, cord = 'principal' }) => `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escape(title)} | Guía FHIR de chasqui</title>
<meta name="description" content="${escape(lead)}">
<meta http-equiv="Content-Security-Policy" content="default-src 'self'; base-uri 'none'; form-action 'none'">
<link rel="icon" href="${root}../icono.png" type="image/png">
<link rel="stylesheet" href="${root}guia.css">
</head>
<body class="${cord}">
<header>
<nav aria-label="Guía"><a href="${root}../">chasqui</a><a href="${root}">Guía FHIR</a><a href="${REPO}">Código</a></nav>
<h1>${escape(title)}</h1>
<p>${escape(lead)}</p>
</header>
<main>
${body}
</main>
<footer><p>Borrador ${version}, 2026. Propuesta abierta de ${escape(publisher)}, bajo licencia MIT. No es una norma del Ministerio de Salud Pública ni de HL7.</p>
<p>Este material contiene contenido de LOINC (http://loinc.org). LOINC es copyright de Regenstrief Institute, Inc. y el LOINC Committee, y se distribuye sin costo bajo la licencia de http://loinc.org/license.</p></footer>
</body>
</html>
`;

const table = (head, rows) =>
  `<div class="tabla" tabindex="0" role="region" aria-label="${escape(head.join(', '))}"><table><thead><tr>${head.map((h) => `<th scope="col">${h}</th>`).join('')}</tr></thead>
<tbody>${rows.map(([first, ...rest]) => `<tr><th scope="row">${first}</th>${rest.map((c) => `<td>${c}</td>`).join('')}</tr>`).join('\n')}</tbody></table></div>`;

const code = (text) => `<code>${escape(text)}</code>`;

const STRENGTH = { required: 'obligatorio', extensible: 'ampliable', preferred: 'preferido', example: 'de ejemplo' };

function typeOf(element, root) {
  const parts = (element.type ?? []).map((type) => {
    const targets = (type.targetProfile ?? type.profile ?? []).map((url) => link(url, root));
    return targets.length ? targets.join(' o ') : escape(type.code);
  });
  const fixed = Object.entries(element).find(([key]) => /^(pattern|fixed)[A-Z]/.test(key));
  if (fixed) {
    const [, value] = fixed;
    const coding = value.coding?.[0];
    const own = byUrl.get(value);
    parts.push(`siempre ${own ? link(value, root) : code(coding ? `${coding.system.split('/').pop()}#${coding.code}` : value)}`);
  }
  if (element.binding?.valueSet) {
    parts.push(`lista ${link(element.binding.valueSet, root)} (${STRENGTH[element.binding.strength]})`);
  }
  return parts.join('<br>');
}

function amount({ min, max }) {
  if (max === '1') return min ? 'siempre' : 'opcional';
  return min ? `${min} o más` : 'los que haya';
}

function profile(r) {
  const root = '../../';
  const full = new Map(r.snapshot.element.map((e) => [e.id, e]));
  const rows = r.differential.element
    .filter((e) => e.path !== r.type)
    .map((e) => [code(e.id.slice(r.type.length + 1)), amount(full.get(e.id)), typeOf(e, root), escape(e.short ?? '')]);
  const rules = r.differential.element.flatMap((e) => (e.constraint ?? []).filter((c) => c.key.startsWith('ec-')));
  return page({
    title: r.title,
    lead: r.description,
    root,
    cord: CORDS[r.id],
    body: `<p>Restringe ${link(r.baseDefinition, root)}, del International Patient Summary. ${download(r)}</p>
<h2>Qué cambia</h2>
${table(['Elemento', 'Presencia', 'Contenido', 'Explicación'], rows)}
${rules.length ? '<h2>Reglas</h2>' : ''}
${rules.map((c) => `<section class="regla"><h3>${code(c.key)}</h3><p>${escape(c.human)}</p><pre tabindex="0">${escape(c.expression)}</pre></section>`).join('\n')}`,
  });
}

const download = (r) => `<a href="../${r.id}.json" download>Descargar en JSON</a>.`;

function valueSet(r) {
  const root = '../../';
  const names = catalogNames();
  const rows = r.compose.include.flatMap(({ system, concept }) =>
    concept.map((c) => [code(c.code), escape(names.get(c.code) ?? c.display ?? ''), escape(system)]),
  );
  return page({
    title: r.title,
    lead: r.description,
    root,
    body: `<p>${rows.length} códigos. ${download(r)}</p>${table(['Código', 'Nombre en la app', 'Sistema'], rows)}`,
  });
}

function catalogNames() {
  const names = new Map();
  for (const file of ['allergens', 'medicines', 'conditions', 'labs', 'vaccines']) {
    const [head, ...lines] = readFileSync(join(here, `../catalogs/${file}.csv`), 'utf8').trim().split('\n');
    const at = head.split(',').indexOf('name');
    for (const line of lines) names.set(line.split(',')[at - 1], line.split(',')[at]);
  }
  return names;
}

const codeSystem = (r) =>
  page({
    title: r.title,
    lead: r.description,
    root: '../../',
    cord: 'alergias',
    body: `<p>${download(r)}</p>${table(['Código', 'Nombre'], r.concept.map((c) => [code(c.code), escape(c.display)]))}`,
  });

const namingSystem = (r) =>
  page({
    title: titleOf(r),
    lead: r.description,
    root: '../../',
    body: `<p>En <code>identifier.system</code> se escribe:</p><pre tabindex="0">${escape(r.uniqueId[0].value)}</pre><p>${download(r)}</p>`,
  });

const RENDER = { StructureDefinition: profile, ValueSet: valueSet, CodeSystem: codeSystem, NamingSystem: namingSystem };
const CORDS = {
  'alergia-ec': 'alergias',
  'medicacion-ec': 'medicinas',
  'problema-ec': 'problemas',
  'examen-ec': 'examenes',
  'vacuna-ec': 'vacunas',
};
const ORDER = ['documento-resumen-ec', 'resumen-ec', 'paciente-ec', ...Object.keys(CORDS)];

function index() {
  const profiles = ORDER.map((id) => resources.find((r) => r.resourceType === 'StructureDefinition' && r.id === id));
  const others = resources.filter((r) => r.resourceType !== 'StructureDefinition');
  const list = (items) =>
    `<ul class="partes">${items.map((r) => `<li class="${CORDS[r.id] ?? 'principal'}"><a href="${pathOf(r)}/">${escape(titleOf(r))}</a><p>${escape(r.description)}</p></li>`).join('\n')}</ul>`;
  return page({
    title: 'Un resumen de salud que se entienda en Ecuador',
    lead: 'Cómo escribir en FHIR R4 la ficha que una persona lleva consigo: alergias, medicinas, enfermedades, exámenes y vacunas.',
    root: './',
    body: `${marked.parse(readFileSync(join(here, 'input/pagecontent/index.md'), 'utf8')).replaceAll('h3>', 'h2>')}
<h2>Los perfiles</h2>${list(profiles)}
<h2>Listas de códigos e identificadores</h2>${list(others)}
<h2>Para usarla</h2>
<p><a href="ejemplo/Bundle-ficha-rosa-elena.json" download>Ejemplo completo</a>, el documento de una paciente ficticia tal como lo escribe la app.</p>
<p><a href="package.tgz" download>Paquete FHIR</a>, para SUSHI, Firely, HAPI o el validador de HL7:</p>
<pre tabindex="0">java -jar validator_cli.jar ficha.json -version 4.0.1 -ig package.tgz \\
  -profile ${BASE}StructureDefinition/documento-resumen-ec</pre>`,
  });
}

/** Formato de paquete de FHIR: un tar.gz con package/package.json y los recursos. */
function pack() {
  const folder = mkdtempSync(join(tmpdir(), 'chasqui-fhir-'));
  const target = join(folder, 'package');
  mkdirSync(join(target, 'example'), { recursive: true });
  const manifest = {
    name: guide.packageId,
    version,
    canonical: guide.url.split('/ImplementationGuide')[0],
    url: BASE,
    title: guide.title,
    description: guide.description,
    fhirVersions: guide.fhirVersion,
    type: 'IG',
    author: publisher,
    license: 'MIT',
    dependencies: {
      'hl7.fhir.r4.core': '4.0.1',
      ...Object.fromEntries(guide.dependsOn.map((d) => [d.packageId, d.version])),
    },
  };
  const all = [guide, ...resources];
  const files = all.map((r) => ({
    filename: `${r.resourceType}-${r.id}.json`,
    resourceType: r.resourceType,
    id: r.id,
    url: r.url,
    version: r.version,
    kind: r.kind,
    type: r.type,
  }));
  writeFileSync(join(target, 'package.json'), JSON.stringify(manifest, null, 2));
  writeFileSync(join(target, '.index.json'), JSON.stringify({ 'index-version': 2, files }, null, 2));
  for (const r of all) writeFileSync(join(target, `${r.resourceType}-${r.id}.json`), JSON.stringify(r, null, 2));
  cpSync(join(here, 'input/examples'), join(target, 'example'), { recursive: true });
  execFileSync('tar', ['-czf', join(out, 'package.tgz'), '-C', folder, 'package']);
  rmSync(folder, { recursive: true });
}

rmSync(out, { recursive: true, force: true });
mkdirSync(join(out, 'letra'), { recursive: true });
write('index.html', index());
for (const r of resources) {
  write(`${pathOf(r)}/index.html`, RENDER[r.resourceType](r));
  write(`${pathOf(r)}.json`, JSON.stringify(r, null, 2));
}
cpSync(join(here, 'input/examples'), join(out, 'ejemplo'), { recursive: true });
cpSync(join(here, 'guia.css'), join(out, 'guia.css'));
for (const cord of Object.values(CORDS)) cpSync(join(here, `../art/piezas/${cord}_tramo.webp`), join(out, `lana/${cord}.webp`));
for (const cord of Object.values(CORDS)) cpSync(join(here, `../art/piezas/${cord}_punta.webp`), join(out, `lana/${cord}-punta.webp`));
cpSync(join(here, 'input/images/cuerda-principal.webp'), join(out, 'lana/principal.webp'));
cpSync(join(here, '../art/piezas/principal_tramo.webp'), join(out, 'lana/horizontal.webp'));
const fonts = join(here, 'node_modules/@fontsource');
cpSync(`${fonts}/special-gothic-expanded-one/files/special-gothic-expanded-one-latin-400-normal.woff2`, join(out, 'letra/titulo.woff2'));
cpSync(`${fonts}-variable/atkinson-hyperlegible-next/files/atkinson-hyperlegible-next-latin-wght-normal.woff2`, join(out, 'letra/texto.woff2'));
pack();
console.log(`Guía en ${out}: ${resources.length} recursos.`);

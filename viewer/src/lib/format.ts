import type {
  Allergy,
  Condition,
  Immunization,
  Knowledge,
  LabResult,
  Medication,
  Opened,
  Person,
  SafetyAlert,
  SafetyReport,
} from './core';

const MONTHS = [
  'enero',
  'febrero',
  'marzo',
  'abril',
  'mayo',
  'junio',
  'julio',
  'agosto',
  'septiembre',
  'octubre',
  'noviembre',
  'diciembre',
];

/** `2014`, `mayo de 2014` o `14 de mayo de 2014`, con la precisión que trae la ficha. */
export function spokenDate(iso: string): string {
  const [year, month, day] = iso.split('-');
  if (!month) return year ?? iso;
  const name = MONTHS[Number(month) - 1];
  return day ? `${Number(day)} de ${name} de ${year}` : `${name} de ${year}`;
}

/** `en 2014`, `en mayo de 2014` o `el 14 de mayo de 2014`. */
export const spokenWhen = (iso: string): string => `${iso.length === 10 ? 'el' : 'en'} ${spokenDate(iso)}`;

export function age(birthDate: string, today: Date): number {
  const [year = 0, month = 1, day = 1] = birthDate.split('-').map(Number);
  const before = today.getMonth() + 1 < month || (today.getMonth() + 1 === month && today.getDate() < day);
  return today.getFullYear() - year - (before && birthDate.length > 4 ? 1 : 0);
}

export const plural = (count: number, one: string, many: string): string => `${count} ${count === 1 ? one : many}`;

export function identity(person: Person, today: Date): string {
  const sex = { FEMALE: 'mujer', MALE: 'hombre', OTHER: null, UNKNOWN: null }[person.sex];
  const parts = [
    plural(age(person.birthDate, today), 'año', 'años'),
    sex,
    person.bloodType && `sangre ${person.bloodType}`,
  ];
  return parts.filter(Boolean).join(', ');
}

export type CategoryId = 'allergies' | 'medications' | 'conditions' | 'results' | 'immunizations';

export interface Line {
  id: string;
  title: string;
  detail: string;
  code: string | null;
  strong: boolean;
  past: boolean;
  report?: { text: string; url: string };
}

export interface Section {
  id: CategoryId;
  title: string;
  lines: Line[];
  /** Qué decir cuando no hay datos: "no tiene" y "no se sabe" son cosas distintas. */
  empty: string;
}

const join = (parts: (string | null | undefined | false)[], glue = ', '): string => parts.filter(Boolean).join(glue);

const allergyLine = ({ id, substance, severity, reaction }: Allergy): Line => ({
  id,
  title: substance.text,
  detail: join([{ SEVERE: 'Grave', MILD: 'Leve', UNKNOWN: 'No sabe si es grave' }[severity], reaction], '. '),
  code: substance.system === 'ATC' ? `ATC ${substance.code}` : null,
  strong: severity === 'SEVERE',
  past: false,
});

const medicationLine = (item: Medication): Line => ({
  id: item.id,
  title: join([item.medicine.text, item.strength?.replace(' ', '\u00a0')], ' '),
  detail: join([item.dosage, item.since && `desde ${spokenDate(item.since)}`]),
  code: item.medicine.code && `ATC ${item.medicine.code}`,
  strong: false,
  past: !item.active,
});

const reportOf = (report: SafetyReport | undefined): Pick<Line, 'report'> =>
  report
    ? {
        report: {
          text: `ARCSA publicó ${spokenWhen(report.date)} un reporte de seguridad: ${report.title}`,
          url: report.url,
        },
      }
    : {};

const conditionLine = (item: Condition): Line => ({
  id: item.id,
  title: item.problem.text,
  detail: join([!item.active && 'Ya no lo tiene', item.since && `Desde ${spokenDate(item.since)}`], '. '),
  code: item.problem.code && `CIE-10 ${item.problem.code}`,
  strong: false,
  past: !item.active,
});

const resultLine = (item: LabResult): Line => ({
  id: item.id,
  // Espacio duro: el valor y su unidad no se separan al final del renglón.
  title: `${item.test.text}: ${join([item.value, item.unit], '\u00a0')}`,
  detail: spokenDate(item.takenOn),
  code: item.test.code && `LOINC ${item.test.code}`,
  strong: false,
  past: false,
});

const immunizationLine = (item: Immunization): Line => ({
  id: item.id,
  title: item.vaccine.text,
  detail: join([item.dose ? `Dosis ${item.dose}` : null, spokenDate(item.givenOn)]),
  code: item.vaccine.code && `ATC ${item.vaccine.code}`,
  strong: false,
  past: false,
});

const newest = <T>(items: T[], date: (item: T) => string): T[] =>
  items.toSorted((a, b) => date(b).localeCompare(date(a)));

export function sections(opened: Opened): Section[] {
  const empty = (knowledge: Knowledge, none: string) =>
    knowledge === 'NONE_KNOWN' ? none : 'Sin información. Pregunta al paciente.';
  return [
    {
      id: 'allergies',
      title: 'Alergias',
      lines: opened.allergies.map(allergyLine).toSorted((a, b) => Number(b.strong) - Number(a.strong)),
      empty: empty(opened.allergyKnowledge, 'Dice que no tiene alergias conocidas.'),
    },
    {
      id: 'medications',
      title: 'Medicinas',
      lines: opened.medications
        .map((item) => ({ ...medicationLine(item), ...reportOf(opened.reports[item.id]) }))
        .toSorted((a, b) => Number(a.past) - Number(b.past)),
      empty: empty(opened.medicationKnowledge, 'Dice que no toma medicinas.'),
    },
    {
      id: 'conditions',
      title: 'Problemas de salud',
      lines: opened.conditions.map(conditionLine).toSorted((a, b) => Number(a.past) - Number(b.past)),
      empty: empty(opened.conditionKnowledge, 'Dice que no tiene problemas de salud.'),
    },
    {
      id: 'results',
      title: 'Exámenes',
      lines: newest(opened.results, (r) => r.takenOn).map(resultLine),
      empty: 'No trae exámenes.',
    },
    {
      id: 'immunizations',
      title: 'Vacunas',
      lines: newest(opened.immunizations, (v) => v.givenOn).map(immunizationLine),
      empty: 'No trae vacunas.',
    },
  ];
}

export function alertSentence({ kind, medicine, because }: SafetyAlert): string {
  return kind === 'ALLERGY'
    ? `${medicine} es del grupo al que declara alergia: ${because}.`
    : `${medicine} y ${because} son del mismo subgrupo químico.`;
}

export interface Trust {
  title: string;
  text: string;
  warn: boolean;
}

const OLD_CARD_DAYS = 30;

export function trust(opened: Opened, now: Date): Trust {
  const days = opened.issuedAt === null ? 0 : Math.floor((now.getTime() / 1000 - opened.issuedAt) / 86_400);
  const created = opened.issuedAt === null ? '' : ` Creada ${ago(days, new Date(opened.issuedAt * 1000))}.`;
  const old = days > OLD_CARD_DAYS ? ' Confirma con el paciente si algo cambió.' : '';
  switch (opened.origin) {
    case 'PATIENT':
      return {
        title: 'Anotada y firmada por el paciente',
        text: `Nadie la cambió desde que se creó. Ningún médico la revisó.${created}${old}`,
        warn: old !== '',
      };
    case 'TRUSTED_ISSUER':
      return { title: `Firmada por ${opened.issuer}`, text: `La firma es válida.${created}${old}`, warn: old !== '' };
    case 'UNVERIFIED':
      return {
        title: 'Firma sin comprobar',
        text: `Dice venir de ${opened.issuer}, pero aquí no se puede confirmar.${created}`,
        warn: true,
      };
    case 'LINK':
      return {
        title: 'Recibida por un enlace cifrado',
        text: 'Son datos anotados por el paciente, sin firma.',
        warn: false,
      };
  }
}

function ago(days: number, date: Date): string {
  if (days <= 0) return 'hoy';
  if (days === 1) return 'ayer';
  if (days <= OLD_CARD_DAYS) return `hace ${days} días`;
  return `el ${spokenDate(localIso(date))}`;
}

const localIso = (date: Date): string =>
  [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-');

/** Resumen en texto para pegar en la historia clínica. */
export function plainText(opened: Opened, now: Date): string {
  const { person } = opened;
  const header = [
    `${person.givenName} ${person.familyName}`,
    `${identity(person, now)}. Nacimiento: ${spokenDate(person.birthDate)}`,
    person.emergencyContact && `Contacto: ${person.emergencyContact.name}, ${person.emergencyContact.phone}`,
  ].filter(Boolean);
  const alerts = opened.alerts.map((alert) => `REVISAR: ${alertSentence(alert)}`);
  const body = sections(opened).map(({ title, lines, empty }) =>
    [`${title}:`, ...(lines.length ? lines.map(textLine) : [`- ${empty}`])].join('\n'),
  );
  const { title } = trust(opened, now);
  return [
    header.join('\n'),
    alerts.join('\n'),
    ...body,
    `Fuente: chasqui. ${title}. Leída el ${spokenDate(localIso(now))}.`,
  ]
    .filter(Boolean)
    .join('\n\n');
}

const textLine = ({ title, detail, code }: Line): string =>
  `- ${title}${detail && `. ${detail}`}${code ? ` (${code})` : ''}`;

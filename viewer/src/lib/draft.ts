import type { Allergy, Concept, Condition, Draft, Medication, Suggestion } from './core';
import { type Section, sections } from './format';

export const emptyDraft = (): Draft => ({
  person: { givenName: '', familyName: '', birthDate: '', sex: 'UNKNOWN', bloodType: null, emergencyContact: null },
  allergies: [],
  medications: [],
  conditions: [],
  noKnownAllergies: false,
  noMedications: false,
  noConditions: false,
});

export const isReady = ({ person }: Draft): boolean =>
  person.givenName.trim() !== '' && person.familyName.trim() !== '' && /^\d{4}-\d{2}-\d{2}$/.test(person.birthDate);

/** Lo que se envía al núcleo: sin espacios sobrantes ni un contacto a medias. */
export function tidy(draft: Draft): Draft {
  const { emergencyContact, givenName, familyName } = draft.person;
  const contact = emergencyContact && { name: emergencyContact.name.trim(), phone: emergencyContact.phone.trim() };
  return {
    ...draft,
    person: {
      ...draft.person,
      givenName: givenName.trim(),
      familyName: familyName.trim(),
      emergencyContact: contact?.name && contact.phone ? contact : null,
    },
  };
}

/** Las tres partes que se escriben en la página, con las mismas palabras que verá el médico. */
export function written(draft: Draft): Section[] {
  const knowledge = (items: unknown[], none: boolean) => (items.length ? 'LISTED' : none ? 'NONE_KNOWN' : 'NOT_ASKED');
  const all = sections({
    ...draft,
    origin: 'PATIENT',
    issuer: null,
    issuedAt: null,
    results: [],
    immunizations: [],
    allergyKnowledge: knowledge(draft.allergies, draft.noKnownAllergies),
    medicationKnowledge: knowledge(draft.medications, draft.noMedications),
    conditionKnowledge: knowledge(draft.conditions, draft.noConditions),
    alerts: [],
    reports: {},
    skipped: 0,
    fhir: '',
  });
  return all.slice(0, 3).map((section, i) => {
    const none = [draft.noKnownAllergies, draft.noMedications, draft.noConditions][i];
    const said = ['No tengo alergias.', 'No tomo medicinas.', 'No tengo enfermedades.'][i] ?? '';
    return { ...section, empty: none ? said : 'Vacío: el médico no sabrá si tienes o no.' };
  });
}

let count = 0;
const nextId = (letter: string): string => `${letter}${++count}`;
const orNull = (text: string): string | null => text.trim() || null;

export const newAllergy = (substance: Concept, severity: Allergy['severity'], reaction: string): Allergy => ({
  id: nextId('a'),
  substance,
  severity,
  reaction: orNull(reaction),
});

export const newMedication = ({ concept }: Suggestion, strength: string, dosage: string): Medication => ({
  id: nextId('m'),
  medicine: concept,
  strength: orNull(strength),
  dosage: orNull(dosage),
  since: null,
  active: true,
});

export const newCondition = (problem: Concept): Condition => ({
  id: nextId('c'),
  problem,
  since: null,
  active: true,
});

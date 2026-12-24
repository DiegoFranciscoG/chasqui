import * as kotlin from 'chasqui-core';

/** Contrato con el núcleo en Kotlin (`core/src/jsMain/.../web/Viewer.kt`). */
export interface Concept {
  text: string;
  system: 'ATC' | 'ICD10' | 'LOINC' | 'ALLERGEN' | null;
  code: string | null;
}

export type Knowledge = 'NOT_ASKED' | 'NONE_KNOWN' | 'LISTED';

export interface Person {
  givenName: string;
  familyName: string;
  birthDate: string;
  sex: 'FEMALE' | 'MALE' | 'OTHER' | 'UNKNOWN';
  bloodType: string | null;
  emergencyContact: { name: string; phone: string } | null;
}

export interface Allergy {
  id: string;
  substance: Concept;
  severity: 'MILD' | 'SEVERE' | 'UNKNOWN';
  reaction: string | null;
}

export interface Medication {
  id: string;
  medicine: Concept;
  strength: string | null;
  dosage: string | null;
  since: string | null;
  active: boolean;
}

export interface Condition {
  id: string;
  problem: Concept;
  since: string | null;
  active: boolean;
}

export interface LabResult {
  id: string;
  test: Concept;
  value: string;
  unit: string | null;
  takenOn: string;
}

export interface Immunization {
  id: string;
  vaccine: Concept;
  givenOn: string;
  dose: number | null;
}

export interface SafetyAlert {
  kind: 'ALLERGY' | 'DUPLICATE';
  medicine: string;
  because: string;
}

export interface SafetyReport {
  number: number | null;
  title: string;
  date: string;
  url: string;
  atc: string[];
}

export interface Opened {
  origin: 'PATIENT' | 'TRUSTED_ISSUER' | 'UNVERIFIED' | 'LINK';
  issuer: string | null;
  issuedAt: number | null;
  person: Person;
  allergies: Allergy[];
  medications: Medication[];
  conditions: Condition[];
  results: LabResult[];
  immunizations: Immunization[];
  allergyKnowledge: Knowledge;
  medicationKnowledge: Knowledge;
  conditionKnowledge: Knowledge;
  alerts: SafetyAlert[];
  /** Reporte de ARCSA por identificador de medicina. */
  reports: Record<string, SafetyReport>;
  skipped: number;
  fhir: string;
}

/** Ficha que una persona escribe en la página. */
export interface Draft {
  person: Person;
  allergies: Allergy[];
  medications: Medication[];
  conditions: Condition[];
  noKnownAllergies: boolean;
  noMedications: boolean;
  noConditions: boolean;
}

export interface Suggestion {
  concept: Concept;
  strengths: string[];
  /** Solo si otra medicina se llama igual. */
  presentation?: string | null;
}

interface Source {
  name: string;
  url: string;
}

export interface InstalledCatalog {
  medicines: { source: Source; readOn: string; count: number } | null;
  reports: { source: Source; readOn: string; items: SafetyReport[] } | null;
}

export interface LinkInfo {
  url: string;
  expiresAt: number | null;
  passcodeRequired: boolean;
  label: string | null;
}

export const nowSeconds = (): number => Math.floor(Date.now() / 1000);

export async function openCard(code: string): Promise<Opened> {
  return JSON.parse(await kotlin.openCard(code, nowSeconds()));
}

export function describeLink(text: string): LinkInfo {
  return JSON.parse(kotlin.describeLink(text));
}

export async function openLinkFile(text: string, jwe: string, contentType: string): Promise<Opened> {
  return JSON.parse(await kotlin.openLinkFile(text, jwe, contentType, nowSeconds()));
}

export interface Drawing {
  size: number;
  path: string;
}

export const demoCard = (): Promise<string> => kotlin.demoCard(nowSeconds());

/** Dibujo SVG de un código `shc:/`. */
export const drawCard = (code: string): Drawing => JSON.parse(kotlin.drawCard(code));

export const writeCard = (draft: Draft): Promise<string> => kotlin.writeCard(JSON.stringify(draft), nowSeconds());

export const suggest = (kind: 'medicine' | 'allergen' | 'condition', query: string): Suggestion[] =>
  JSON.parse(kotlin.suggest(kind, query));

export const installCatalog = (text: string): InstalledCatalog => JSON.parse(kotlin.installCatalog(text));

export const resetCatalog = (): void => kotlin.resetCatalog();

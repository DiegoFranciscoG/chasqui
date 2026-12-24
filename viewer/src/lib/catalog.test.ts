import { readFileSync } from 'node:fs';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { loadCatalog } from './catalog';
import { type Draft, openCard, resetCatalog, suggest, writeCard } from './core';
import { sections } from './format';

const published = readFileSync(new URL('../../tests/fixtures/catalogo.json', import.meta.url), 'utf8');
const answer = (body: string, status = 200) => vi.stubGlobal('fetch', async () => new Response(body, { status }));

afterEach(() => {
  vi.unstubAllGlobals();
  resetCatalog();
});

const draft = (change: Partial<Draft> = {}): Draft => ({
  person: {
    givenName: 'Ana',
    familyName: 'Prueba',
    birthDate: '1990-02-28',
    sex: 'UNKNOWN',
    bloodType: null,
    emergencyContact: null,
  },
  allergies: [],
  medications: [],
  conditions: [],
  noKnownAllergies: false,
  noMedications: false,
  noConditions: false,
  ...change,
});

describe('lista oficial', () => {
  it('dice de dónde salió, cuándo se leyó y qué avisó ARCSA', async () => {
    answer(published);
    const catalog = await loadCatalog();
    expect(catalog?.medicines).toMatchObject({ count: 3, readOn: '2026-12-24' });
    expect(catalog?.reports?.items.map(({ number }) => number)).toEqual([118, 102, 99]);
    expect(suggest('medicine', 'bupropi')).toEqual([
      {
        concept: { text: 'Bupropion', system: 'ATC', code: 'N06AX12' },
        strengths: ['150 mg', '300 mg'],
        presentation: null,
      },
    ]);
  });

  it.each([
    ['404', 404],
    ['<!doctype html><title>chasqui</title>', 200],
  ])('sigue con la lista propia si no llega una buena (%s)', async (body, status) => {
    answer(body, status);
    expect(await loadCatalog()).toBeNull();
    expect(suggest('medicine', 'losart')[0]?.concept.code).toBe('C09CA01');
  });

  it('sigue con la lista propia sin internet', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('sin red')));
    expect(await loadCatalog()).toBeNull();
  });
});

describe('ficha escrita en la página', () => {
  it('va y vuelve completa por el código', async () => {
    const [losartan] = suggest('medicine', 'losart');
    const [penicillin] = suggest('allergen', 'penici');
    const [pressure] = suggest('condition', 'hipertension');
    if (!losartan || !penicillin || !pressure) throw new Error('faltan sugerencias');
    const opened = await openCard(
      await writeCard(
        draft({
          allergies: [{ id: 'a1', substance: penicillin.concept, severity: 'SEVERE', reaction: 'Ronchas' }],
          medications: [
            {
              id: 'm1',
              medicine: losartan.concept,
              strength: '50 mg',
              dosage: '1 cada mañana',
              since: null,
              active: true,
            },
          ],
          conditions: [{ id: 'c1', problem: pressure.concept, since: null, active: true }],
        }),
      ),
    );
    expect(opened.origin).toBe('PATIENT');
    expect(opened.person.givenName).toBe('Ana');
    const [allergies, medications, conditions] = sections(opened);
    expect(allergies?.lines[0]).toMatchObject({ title: 'Penicilinas', detail: 'Grave. Ronchas' });
    expect(medications?.lines[0]).toMatchObject({ title: 'Losartán', detail: '50 mg, 1 cada mañana' });
    expect(conditions?.lines[0]?.title).toBe('Hipertensión esencial');
  });

  it('no confunde "no tengo" con lo que falta por llenar', async () => {
    const opened = await openCard(await writeCard(draft({ noKnownAllergies: true })));
    expect(opened.allergyKnowledge).toBe('NONE_KNOWN');
    expect(opened.medicationKnowledge).toBe('NOT_ASKED');
  });

  it('explica qué falta', async () => {
    await expect(writeCard(draft({ person: { ...draft().person, givenName: ' ' } }))).rejects.toThrow(
      'Faltan el nombre o el apellido',
    );
  });

  it('avisa junto a la medicina cuando ARCSA publicó un reporte reciente', async () => {
    answer(published);
    await loadCatalog();
    const [metformin] = suggest('medicine', 'metform');
    if (!metformin) throw new Error('falta metformina');
    const medications = [
      { id: 'm1', medicine: metformin.concept, strength: null, dosage: null, since: null, active: true },
    ];
    const opened = await openCard(await writeCard(draft({ medications })));
    expect(sections(opened)[1]?.lines[0]?.report).toMatchObject({
      text: 'ARCSA publicó el 2 de julio de 2025 un reporte de seguridad: Metformina',
      url: expect.stringContaining('102-METFORMINA'),
    });
  });
});

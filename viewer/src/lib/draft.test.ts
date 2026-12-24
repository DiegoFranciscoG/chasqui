import { describe, expect, it } from 'vitest';
import { emptyDraft, isReady, newAllergy, newMedication, tidy, written } from './draft';

const concept = (text: string) => ({ text, system: null, code: null });
const person = { ...emptyDraft().person, givenName: ' Ana ', familyName: 'Prueba', birthDate: '1990-02-28' };

describe('borrador', () => {
  it('está listo con nombre, apellido y fecha', () => {
    expect(isReady(emptyDraft())).toBe(false);
    expect(isReady({ ...emptyDraft(), person: { ...person, givenName: ' ' } })).toBe(false);
    expect(isReady({ ...emptyDraft(), person })).toBe(true);
  });

  it('no manda un contacto a medias', () => {
    const half = { ...person, emergencyContact: { name: 'Luis', phone: ' ' } };
    expect(tidy({ ...emptyDraft(), person: half }).person).toMatchObject({ givenName: 'Ana', emergencyContact: null });
    const whole = { ...person, emergencyContact: { name: 'Luis ', phone: '1234' } };
    expect(tidy({ ...emptyDraft(), person: whole }).person.emergencyContact).toEqual({ name: 'Luis', phone: '1234' });
  });

  it('dice lo que falta y lo que no hay', () => {
    const draft = { ...emptyDraft(), noMedications: true, allergies: [newAllergy(concept('Látex'), 'MILD', '')] };
    const [allergies, medications, conditions] = written(draft);
    expect(allergies?.lines).toMatchObject([{ title: 'Látex', detail: 'Leve' }]);
    expect(medications?.empty).toBe('No tomo medicinas.');
    expect(conditions?.empty).toBe('Vacío: el médico no sabrá si tienes o no.');
  });

  it('da a cada nudo su propio identificador', () => {
    const losartan = { concept: concept('Losartán'), strengths: [] };
    expect(newMedication(losartan, '50 mg', ' ')).toMatchObject({ strength: '50 mg', dosage: null });
    expect(newMedication(losartan, '', '').id).not.toBe(newMedication(losartan, '', '').id);
  });
});

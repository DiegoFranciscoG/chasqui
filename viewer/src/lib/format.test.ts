import { beforeAll, describe, expect, it } from 'vitest';
import { demoCard, drawCard, type Opened, openCard } from './core';
import { age, alertSentence, identity, plainText, sections, spokenDate, trust } from './format';

const now = new Date(2026, 11, 24, 10);
let demo: Opened;
beforeAll(async () => {
  demo = await openCard(await demoCard());
});

describe('fechas', () => {
  it('respeta la precisión que recuerda el paciente', () => {
    expect(['2014', '2014-05', '2014-05-09'].map(spokenDate)).toEqual(['2014', 'mayo de 2014', '9 de mayo de 2014']);
  });

  it('cuenta los años cumplidos', () => {
    expect(age('1958-12-24', now)).toBe(68);
    expect(age('1958-12-25', now)).toBe(67);
    expect(age('1958', now)).toBe(68);
  });
});

describe('ficha', () => {
  it('pone primero la alergia grave', () => {
    const [allergies] = sections(demo);
    expect(allergies?.lines.map(({ strong }) => strong)).toEqual([true, false]);
  });

  it('distingue "no tiene" de "no se sabe"', () => {
    const none = sections({ ...demo, allergies: [], allergyKnowledge: 'NONE_KNOWN' })[0];
    const unknown = sections({ ...demo, allergies: [], allergyKnowledge: 'NOT_ASKED' })[0];
    expect(none?.empty).toBe('Dice que no tiene alergias conocidas.');
    expect(unknown?.empty).toBe('Sin información. Pregunta al paciente.');
  });

  it('muestra lo que ya no toma después de lo que toma', () => {
    const [first, ...rest] = demo.medications;
    const medications = first ? [{ ...first, active: false }, ...rest] : [];
    expect(sections({ ...demo, medications })[1]?.lines.at(-1)?.past).toBe(true);
  });

  it('arma un resumen para pegar en la historia clínica', () => {
    const alerts = [{ kind: 'ALLERGY' as const, medicine: 'Amoxicilina', because: 'Penicilinas' }];
    const text = plainText({ ...demo, alerts }, now);
    expect(text).toContain('Rosa Elena Paciente Ficticia\n68 años, mujer, sangre O+. Nacimiento: 21 de julio de 1958');
    expect(text).toContain('REVISAR: Amoxicilina es del grupo al que declara alergia: Penicilinas.');
    expect(text).toContain('- Hipertensión esencial. Desde 2009 (CIE-10 I10)');
    expect(text).toContain('Leída el 24 de diciembre de 2026.');
  });

  it('no inventa el sexo ni la sangre si no vienen', () => {
    expect(identity({ ...demo.person, sex: 'UNKNOWN', bloodType: null }, now)).toBe('68 años');
  });

  it('nombra los duplicados', () => {
    expect(alertSentence({ kind: 'DUPLICATE', medicine: 'Ibuprofeno', because: 'Naproxeno' })).toBe(
      'Ibuprofeno y Naproxeno son del mismo subgrupo químico.',
    );
  });
});

describe('confianza', () => {
  const issuedDaysAgo = (days: number): Opened => ({ ...demo, issuedAt: now.getTime() / 1000 - days * 86_400 });

  it('dice cuándo se creó y avisa si es vieja', () => {
    expect(trust(issuedDaysAgo(0), now)).toMatchObject({ warn: false, text: expect.stringContaining('Creada hoy.') });
    expect(trust(issuedDaysAgo(1), now).text).toContain('Creada ayer.');
    expect(trust(issuedDaysAgo(12), now).text).toContain('Creada hace 12 días.');
    expect(trust(issuedDaysAgo(45), now)).toMatchObject({
      warn: true,
      text: expect.stringContaining('Creada el 9 de noviembre de 2026. Confirma con el paciente si algo cambió.'),
    });
  });

  it('nunca presenta como válida una firma que no se pudo comprobar', () => {
    const foreign: Opened = { ...demo, origin: 'UNVERIFIED', issuer: 'https://hospital.example' };
    expect(trust(foreign, now)).toMatchObject({ title: 'Firma sin comprobar', warn: true });
    expect(trust({ ...foreign, origin: 'TRUSTED_ISSUER' }, now).title).toBe('Firmada por https://hospital.example');
    expect(trust({ ...demo, origin: 'LINK', issuedAt: null }, now).text).toContain('sin firma');
  });
});

it('dibuja el código de la portada', async () => {
  expect(drawCard(await demoCard()).size).toBeGreaterThan(100);
});

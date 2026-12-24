import { createCipheriv, randomBytes } from 'node:crypto';
import { deflateRawSync } from 'node:zlib';
import { demoCard, openCard } from '../../core/build/dist/js/productionLibrary/chasqui-core.mjs';

export const contentType = 'application/fhir+json;fhirVersion=4.0.1';
const base64 = (data: string | Buffer): string => Buffer.from(data).toString('base64url');

/**
 * Cifra la ficha de la paciente ficticia como pide SMART Health Links, con las funciones de Node y no con las de
 * chasqui: así se comprueba que la página entiende el estándar y no solo a su propia app.
 */
export async function sealedDemo(key = randomBytes(32)): Promise<{ key: string; jwe: string }> {
  const now = Math.floor(Date.now() / 1000);
  const { fhir } = JSON.parse(await openCard(await demoCard(now), now));
  const header = base64(JSON.stringify({ alg: 'dir', enc: 'A256GCM', zip: 'DEF', cty: contentType }));
  const iv = randomBytes(12);
  const cipher = createCipheriv('aes-256-gcm', key, iv).setAAD(Buffer.from(header));
  const text = Buffer.concat([cipher.update(deflateRawSync(fhir)), cipher.final()]);
  return { key: base64(key), jwe: `${header}..${base64(iv)}.${base64(text)}.${base64(cipher.getAuthTag())}` };
}

export const shlink = (payload: object): string => `shlink:/${base64(JSON.stringify(payload))}`;

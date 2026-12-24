import { afterEach, expect, it, vi } from 'vitest';
import { findLink, LinkError, openLink } from './link';

const link = (extra: object = {}) =>
  `shlink:/${btoa(JSON.stringify({ url: 'https://enlaces.example/m/x', key: 'A'.repeat(43), ...extra })).replace(/=+$/, '')}`;
const answer = (status: number, body: unknown) =>
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify(body), { status })),
  );
const failure = (text = link()) => openLink(text, 'Dra. Vera', '').catch((error: unknown) => error);

afterEach(() => vi.unstubAllGlobals());

it('encuentra el enlace dentro de un mensaje', () => {
  expect(findLink(`Mira: https://visor.example/#${link()} gracias`)).toBe(link());
  expect(findLink('hola')).toBeNull();
});

it('no se conecta si el enlace ya venció', async () => {
  answer(200, {});
  expect(await failure(link({ exp: 1_600_000_000 }))).toEqual(new LinkError('Este enlace ya venció. Pide uno nuevo.'));
  expect(fetch).not.toHaveBeenCalled();
});

it.each([
  [401, { remainingAttempts: 1 }, 'El código de acceso no es correcto. Queda 1 intento.', true],
  [401, { remainingAttempts: 0 }, 'El enlace se bloqueó por demasiados intentos. Pide uno nuevo.', false],
  [404, {}, 'El enlace no existe, venció o el paciente lo anuló.', false],
  [429, {}, 'El servidor del enlace respondió 429. Prueba en un minuto.', true],
  [200, { files: [] }, 'El enlace no trae una ficha de salud.', false],
])('explica la respuesta %i del servidor', async (status, body, message, retry) => {
  answer(status, body);
  expect(await failure()).toMatchObject({ message, retry });
});

it('no sigue una dirección insegura', async () => {
  answer(200, { files: [{ contentType: 'application/fhir+json', location: 'http://otro.example' }] });
  expect(await failure()).toMatchObject({ message: 'El enlace no trae una ficha de salud.' });
  expect(fetch).toHaveBeenCalledTimes(1);
});

it('avisa cuando no hay red', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('red')));
  expect(await failure()).toMatchObject({ retry: true, message: expect.stringContaining('No hay conexión') });
});

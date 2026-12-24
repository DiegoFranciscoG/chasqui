import { describeLink, nowSeconds, type Opened, openLinkFile } from './core';

interface ManifestFile {
  contentType: string;
  embedded?: string;
  location?: string;
}

/** Error que la pantalla muestra tal cual. `retry` indica que se puede volver a intentar con otro código. */
export class LinkError extends Error {
  constructor(
    message: string,
    readonly retry = false,
  ) {
    super(message);
  }
}

/** Texto de enlace de salud dentro de lo que se escaneó o pegó, o null si es otra cosa. */
export function findLink(text: string): string | null {
  return text.match(/shlink:\/[A-Za-z0-9_-]+/)?.[0] ?? null;
}

export async function openLink(text: string, recipient: string, passcode: string): Promise<Opened> {
  const link = describeLink(text);
  if (link.expiresAt !== null && link.expiresAt < nowSeconds())
    throw new LinkError('Este enlace ya venció. Pide uno nuevo.');
  const body = { recipient: recipient.trim(), ...(passcode ? { passcode } : {}) };
  const response = await request(link.url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  if (response.status === 401) throw wrongPasscode(await response.json().catch(() => null));
  if (response.status === 404) throw new LinkError('El enlace no existe, venció o el paciente lo anuló.');
  if (!response.ok)
    throw new LinkError(`El servidor del enlace respondió ${response.status}. Prueba en un minuto.`, true);
  const manifest: { files?: ManifestFile[] } = await response.json();
  const file = manifest.files?.find(({ contentType }) => /fhir\+json|smart-health-card/.test(contentType));
  if (!file) throw new LinkError('El enlace no trae una ficha de salud.');
  return openLinkFile(text, await contentOf(file), file.contentType);
}

function wrongPasscode(body: { remainingAttempts?: number } | null): LinkError {
  const left = body?.remainingAttempts;
  if (left === 0) return new LinkError('El enlace se bloqueó por demasiados intentos. Pide uno nuevo.');
  const rest = left === undefined ? '' : left === 1 ? ' Queda 1 intento.' : ` Quedan ${left} intentos.`;
  return new LinkError(`El código de acceso no es correcto.${rest}`, true);
}

async function contentOf(file: ManifestFile): Promise<string> {
  if (file.embedded) return file.embedded;
  if (!file.location?.startsWith('https://')) throw new LinkError('El enlace no trae una ficha de salud.');
  return (await request(file.location, {})).text();
}

async function request(url: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(url, { ...init, cache: 'no-store', credentials: 'omit', referrerPolicy: 'no-referrer' });
  } catch {
    throw new LinkError(
      'No hay conexión con el servidor del enlace. El código QR sin internet sí se puede leer aquí.',
      true,
    );
  }
}

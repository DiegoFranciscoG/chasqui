import type { Page } from '@playwright/test';
import { contentType, sealedDemo, shlink } from '../scripts/sealed-demo.ts';

const server = 'https://enlaces.example/m/x';
const { key, jwe } = await sealedDemo();

export const link = shlink({ url: server, key, flag: 'P', label: 'Ficha' });

/** Hace de servidor de enlaces y devuelve las peticiones que recibió. */
export async function serveLink(page: Page, { passcode }: { passcode: string }): Promise<unknown[]> {
  const seen: { passcode?: string }[] = [];
  let left = 10;
  await page.route(server, async (route) => {
    const origin = route.request().headers().origin ?? '';
    const headers = { 'Access-Control-Allow-Origin': origin, 'Access-Control-Allow-Headers': 'Content-Type' };
    if (route.request().method() === 'OPTIONS') return route.fulfill({ status: 200, headers });
    const body = route.request().postDataJSON();
    seen.push(body);
    if (body.passcode !== passcode) {
      left -= 1;
      return route.fulfill({ status: 401, headers, json: { remainingAttempts: left } });
    }
    return route.fulfill({ headers, json: { status: 'finalized', files: [{ contentType, embedded: jwe }] } });
  });
  return seen;
}

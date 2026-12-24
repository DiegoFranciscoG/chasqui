import { readFile } from 'node:fs/promises';
import { AxeBuilder } from '@axe-core/playwright';
import { expect, type Page, test } from '@playwright/test';
import { link, serveLink } from './enlace';

const phone = 'tests/fixtures/codigo-en-el-telefono.png';

const openDemo = async (page: Page) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Abrir la ficha de Rosa Elena' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rosa Elena Paciente Ficticia');
};

test('lee el código de una captura real de la app', async ({ page }) => {
  await page.goto('./');
  await page.getByLabel('Foto del código').setInputFiles(phone);
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rosa Elena Paciente Ficticia');
  await expect(page.getByRole('region', { name: 'Alergias' })).toContainText('Grave. Hinchazón de la cara');
  await expect(page.getByRole('region', { name: 'Medicinas' }).getByRole('listitem')).toHaveCount(4);
  // El informe decía 0.90: perder el cero cambiaría la precisión del resultado.
  await expect(page.getByRole('region', { name: 'Exámenes' })).toContainText('0.90 mg/dL');
  await expect(page.getByText('Anotada y firmada por el paciente')).toBeVisible();
});

test('explica qué hacer cuando la foto no trae un código', async ({ page }) => {
  await page.goto('./');
  await page.getByLabel('Foto del código').setInputFiles('public/icono.png');
  await expect(page.getByRole('alert')).toContainText('No se ve un código en la foto');
});

test('abre la ficha sin internet después de la primera visita', async ({ page, context }) => {
  await page.goto('./');
  await page.evaluate(() => navigator.serviceWorker.ready);
  await page.reload();
  await context.setOffline(true);
  await page.reload();
  await page.getByLabel('Foto del código').setInputFiles(phone);
  await expect(page.getByRole('region', { name: 'Exámenes' })).toContainText('Creatinina');
});

test('abre un enlace con código de acceso y dice quién lo abre', async ({ page }) => {
  const seen = await serveLink(page, { passcode: 'capulí' });
  await page.goto(`./#${link}`);
  // La clave no se queda en la barra de direcciones.
  await expect(page).toHaveURL(/\/$/);
  await page.getByLabel('Tu nombre y dónde atiendes').fill('Dra. Vera, Centro de Salud 1');
  await page.getByLabel('Código de acceso').fill('otro');
  await page.getByRole('button', { name: 'Abrir ficha' }).click();
  await expect(page.getByRole('alert')).toHaveText('El código de acceso no es correcto. Quedan 9 intentos.');
  await page.getByLabel('Código de acceso').fill('capulí');
  await page.getByRole('button', { name: 'Abrir ficha' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rosa Elena Paciente Ficticia');
  await expect(page.getByText('Recibida por un enlace cifrado')).toBeVisible();
  expect(seen.at(-1)).toEqual({ recipient: 'Dra. Vera, Centro de Salud 1', passcode: 'capulí' });
});

test('guarda el archivo FHIR y copia el resumen', async ({ page, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write']);
  await openDemo(page);
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Guardar FHIR' }).click(),
  ]);
  expect(JSON.parse(await readFile(await download.path(), 'utf8')).resourceType).toBe('Bundle');
  await page.getByRole('button', { name: 'Copiar en texto' }).click();
  await expect(page.getByRole('button', { name: 'Copiado' })).toBeVisible();
  expect(await page.evaluate(() => navigator.clipboard.readText())).toContain(
    '- Losartán. 50 mg, 1 tableta cada mañana',
  );
});

test('cierra la ficha sola a los diez minutos', async ({ page }) => {
  await page.clock.install();
  await openDemo(page);
  await page.clock.fastForward('09:30');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rosa Elena Paciente Ficticia');
  await page.clock.fastForward('00:31');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Lee los nudos');
});

for (const colorScheme of ['light', 'dark'] as const) {
  test(`es accesible en modo ${colorScheme}`, async ({ page }) => {
    await page.emulateMedia({ colorScheme });
    await page.goto('./');
    await expect(page.locator('.code svg')).toBeVisible();
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
    await page.getByRole('button', { name: 'Abrir la ficha de Rosa Elena' }).click();
    await expect(page.locator('.quipu')).toBeVisible();
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBe(0);
  });
}

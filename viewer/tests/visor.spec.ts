import { readFile } from 'node:fs/promises';
import { AxeBuilder } from '@axe-core/playwright';
import { type BrowserContext, expect, type Page, test } from '@playwright/test';
import { link, serveLink } from './enlace';

const phone = 'tests/fixtures/codigo-en-el-telefono.png';
const official = 'tests/fixtures/catalogo.json';

/** El service worker hace sus propias peticiones: hay que responderlas en el contexto y no en la página. */
const publishListFromServer = (context: BrowserContext) =>
  context.route('**/catalogos/v1.json', (route) => route.fulfill({ path: official }));
const publishList = (page: Page) => page.route('**/catalogos/v1.json', (route) => route.fulfill({ path: official }));

/** Escribe una ficha corta empezando por una medicina, como lo haría una persona desde la portada. */
const writeSheet = async (page: Page) => {
  await page.goto('./');
  await page.getByLabel('¿Qué medicina tomas?').fill('metform');
  await page.getByRole('button', { name: 'Metformina', exact: true }).click();
  await page.getByLabel('Cantidad').fill('850 mg');
  await page.getByLabel('Cómo la tomas').fill('1 con el almuerzo');
  await page.getByRole('button', { name: 'Agregar medicina' }).click();
  await page.getByLabel('Nombres').fill('Ana');
  await page.getByLabel('Apellidos').fill('Prueba');
  await page.getByLabel('Fecha de nacimiento').fill('1961-05-09');
  await page.getByLabel('No tengo alergias').check();
  await expect(page.getByRole('img', { name: 'Código QR con tu ficha' })).toBeVisible();
};

const openDemo = async (page: Page) => {
  await page.goto('./');
  await page.getByLabel('Foto del código').setInputFiles(phone);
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

test('la portada muestra la lista oficial y los reportes de ARCSA con su fecha', async ({ page }) => {
  await publishList(page);
  await page.goto('./');
  await expect(page.getByText('medicinas del Cuadro Nacional')).toContainText('leído el 24 de diciembre de 2026');
  await expect(page.getByRole('link', { name: 'Metformina' })).toHaveAttribute('href', /controlsanitario\.gob\.ec/);
  await expect(page.getByText('Rosa Elena')).toHaveCount(0);
});

test('una persona escribe su ficha y ve lo que leerá el médico, con el aviso de ARCSA', async ({ page }) => {
  await publishList(page);
  const sent: string[] = [];
  page.on('request', (request) => request.method() !== 'GET' && sent.push(request.url()));
  await writeSheet(page);
  await page.getByRole('button', { name: 'Ver lo que lee el médico' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Ana Prueba');
  const medicines = page.getByRole('region', { name: 'Medicinas' });
  await expect(medicines).toContainText('850 mg, 1 con el almuerzo');
  await expect(medicines).toContainText('ARCSA publicó el 2 de julio de 2025 un reporte de seguridad: Metformina');
  await expect(medicines).toContainText('No dejes la medicina por tu cuenta, pregúntale a tu médico.');
  await expect(page.getByRole('region', { name: 'Alergias' })).toContainText('Dice que no tiene alergias conocidas.');
  await expect(page.getByRole('region', { name: 'Problemas de salud' })).toContainText('Sin información');
  await page.getByRole('button', { name: 'Volver a mi ficha' }).click();
  await expect(page.getByLabel('Nombres')).toHaveValue('Ana');
  expect(sent).toEqual([]);
});

test('la imagen guardada se puede leer después', async ({ page }) => {
  await writeSheet(page);
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Guardar el código' }).click(),
  ]);
  const picture = await download.path();
  await page.getByRole('button', { name: 'Borrar y salir' }).click();
  await page.getByLabel('Foto del código').setInputFiles({
    name: 'codigo.png',
    mimeType: 'image/png',
    buffer: await readFile(picture),
  });
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Ana Prueba');
});

test('lo escrito se borra al salir', async ({ page }) => {
  await writeSheet(page);
  await page.getByRole('button', { name: 'Borrar y salir' }).click();
  await page.getByRole('button', { name: 'Escribir mi ficha' }).click();
  await expect(page.getByLabel('Nombres')).toHaveValue('');
  await expect(page.getByRole('region', { name: 'Medicinas' }).getByRole('listitem')).toHaveCount(0);
});

test('sin internet usa la última lista oficial que llegó', async ({ page, context }) => {
  await publishListFromServer(context);
  await page.goto('./');
  await page.evaluate(() => navigator.serviceWorker.ready);
  await page.reload();
  await expect(page.getByText('medicinas del Cuadro Nacional')).toBeVisible();
  await context.unrouteAll();
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByText('medicinas del Cuadro Nacional')).toBeVisible();
});

for (const colorScheme of ['light', 'dark'] as const) {
  test(`es accesible en modo ${colorScheme}`, async ({ page }) => {
    await page.emulateMedia({ colorScheme });
    await publishList(page);
    await page.goto('./');
    await expect(page.locator('.reports')).toBeVisible();
    await page.getByLabel('¿Qué medicina tomas?').fill('metf');
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
    await writeSheet(page);
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
    await page.getByRole('button', { name: 'Ver lo que lee el médico' }).click();
    await expect(page.getByRole('button', { name: 'Volver a mi ficha' })).toBeVisible();
    expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBe(0);
  });
}

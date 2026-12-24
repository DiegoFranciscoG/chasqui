import { expect, test } from '@playwright/test';

// Con el sistema completo en marcha: CHASQUI_DEMO_LINK es la dirección que escribe el servicio "demo".
const link = process.env.CHASQUI_DEMO_LINK ?? '';
test.skip(!link, 'Necesita docker compose y CHASQUI_DEMO_LINK');

test('abre la ficha que guardó el servidor de enlaces', async ({ page }) => {
  await page.goto(link);
  await page.getByLabel('Tu nombre y dónde atiendes').fill('Dr. Prueba, consultorio 2');
  await page.getByLabel('Código de acceso').fill('capuli');
  await page.getByRole('button', { name: 'Abrir ficha' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rosa Elena Paciente Ficticia');
  await expect(page.getByRole('region', { name: 'Exámenes' })).toContainText('0.90 mg/dL');
});

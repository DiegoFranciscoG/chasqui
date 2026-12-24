// Sube al servidor de enlaces la ficha de la paciente ficticia y muestra cómo abrirla.
// Uso: CHASQUI_SERVER=http://localhost:8080 CHASQUI_VIEWER=http://localhost:8081 node scripts/demo-link.ts
import { contentType, sealedDemo, shlink } from './sealed-demo.ts';

const { CHASQUI_SERVER = 'http://localhost:8080', CHASQUI_VIEWER = 'http://localhost:8081' } = process.env;
const passcode = 'capuli';

const { key, jwe } = await sealedDemo();
const response = await fetch(`${CHASQUI_SERVER}/api/links`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ ciphertext: jwe, contentType, expiresInSeconds: 86_400, passcode }),
});
if (!response.ok) throw new Error(`El servidor respondió ${response.status}: ${await response.text()}`);
const { manifestUrl, expiresAt } = await response.json();
const link = shlink({ url: manifestUrl, key, exp: Date.parse(expiresAt) / 1000, flag: 'P', label: 'Rosa Elena, ficticia' });

console.log(`Ficha de prueba lista por 24 horas. Código de acceso: ${passcode}\n${CHASQUI_VIEWER}/#${link}`);

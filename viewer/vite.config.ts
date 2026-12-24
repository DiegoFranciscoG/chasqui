import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { svelte } from '@sveltejs/vite-plugin-svelte';
import type { Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

const core = fileURLToPath(new URL('../core/build/dist/js/productionLibrary/chasqui-core.mjs', import.meta.url));

/** Escribe el service worker con la lista exacta de archivos, para que la página abra sin internet. */
function offline(): Plugin {
  return {
    name: 'chasqui-offline',
    apply: 'build',
    generateBundle(_, bundle) {
      const files = Object.keys(bundle).filter((name) => !/\.(map|woff)$/.test(name));
      const version = createHash('sha256').update(files.sort().join()).digest('hex').slice(0, 12);
      const shell = [
        './',
        './manifest.webmanifest',
        './icono.png',
        ...files.filter((f) => f !== 'index.html').map((f) => `./${f}`),
      ];
      this.emitFile({ type: 'asset', fileName: 'sw.js', source: serviceWorker(version, shell) });
    },
  };
}

function serviceWorker(version: string, shell: string[]): string {
  return `const CACHE = 'chasqui-${version}';
const SHELL = ${JSON.stringify(shell)};
const LISTS = 'lista-oficial';
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', (event) => {
  const old = (names) => names.filter((name) => name.startsWith('chasqui-') && name !== CACHE);
  event.waitUntil(caches.keys().then((names) => Promise.all(old(names).map((name) => caches.delete(name)))).then(() => self.clients.claim()));
});
// Solo responde por los archivos de la página. Lo que viene de un enlace de salud nunca pasa por la caché.
self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== 'GET' || url.origin !== self.location.origin) return;
  // La lista oficial cambia cada día: primero la red, y sin internet la última que llegó.
  if (url.pathname.endsWith('/catalogos/v1.json')) {
    event.respondWith(caches.open(LISTS).then((lists) => fetch(event.request).then((fresh) => {
      if (fresh.ok) event.waitUntil(lists.put(event.request, fresh.clone()));
      return fresh;
    }).catch(() => lists.match(event.request).then((last) => last ?? Response.error()))));
    return;
  }
  event.respondWith(caches.match(event.request, { ignoreSearch: true, ignoreVary: true }).then((hit) => hit ?? fetch(event.request)));
});
`;
}

export default defineConfig({
  // Rutas relativas: la misma carpeta sirve en GitHub Pages, en Docker o en un servidor propio.
  base: './',
  plugins: [svelte(), offline()],
  resolve: { alias: { 'chasqui-core': core } },
  server: { fs: { allow: ['..'] } },
  build: { target: 'es2023', sourcemap: false },
  test: {
    include: ['src/**/*.test.ts'],
    // La cámara y las imágenes se prueban en un navegador real (carpeta tests/).
    coverage: {
      include: ['src/lib/**/*.ts'],
      exclude: ['src/lib/{scan,wool}.ts', '**/*.test.ts'],
      thresholds: { lines: 85 },
    },
  },
});

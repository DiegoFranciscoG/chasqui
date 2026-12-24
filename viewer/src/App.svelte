<script lang="ts">
import { onMount } from 'svelte';
import Landing from './components/Landing.svelte';
import LinkForm from './components/LinkForm.svelte';
import Scanner from './components/Scanner.svelte';
import Sheet from './components/Sheet.svelte';
import { describeLink, type LinkInfo, type Opened, openCard } from './lib/core';
import { findLink, LinkError, openLink } from './lib/link';
import { readQr } from './lib/scan';

type View =
  | { name: 'landing' }
  | { name: 'scanning' }
  | { name: 'link'; text: string; info: LinkInfo }
  | { name: 'sheet'; opened: Opened; now: Date };

const IDLE_MINUTES = 10;

let view = $state<View>({ name: 'landing' });
let failure = $state<string | null>(null);
let busy = $state(false);

function show(next: View) {
  failure = null;
  view = next;
  window.scrollTo(0, 0);
}

const home = () => show({ name: 'landing' });

function fail(message: string) {
  if (view.name === 'scanning') view = { name: 'landing' };
  failure = message;
}

async function attempt(work: () => Promise<void>) {
  busy = true;
  failure = null;
  try {
    await work();
  } catch (error) {
    fail(error instanceof Error ? error.message : 'No se pudo abrir el código');
  } finally {
    busy = false;
  }
}

const openText = (text: string) =>
  attempt(async () => {
    const link = findLink(text);
    if (link) show({ name: 'link', text: link, info: describeLink(link) });
    else show({ name: 'sheet', opened: await openCard(text), now: new Date() });
  });

const openPhoto = (photo: Blob) =>
  attempt(async () => {
    const text = await readQr(photo);
    if (!text)
      throw new Error('No se ve un código en la foto. Prueba más cerca, con el código completo y sin reflejos.');
    await openText(text);
  });

const openShared = (recipient: string, passcode: string) =>
  attempt(async () => {
    if (view.name !== 'link') return;
    try {
      show({ name: 'sheet', opened: await openLink(view.text, recipient, passcode), now: new Date() });
    } catch (error) {
      if (error instanceof LinkError && !error.retry) view = { name: 'landing' };
      throw error;
    }
  });

onMount(() => {
  const fromAddress = findLink(decodeURIComponent(location.hash));
  if (fromAddress) {
    // El enlace lleva la clave: se quita de la barra y del historial en cuanto se lee.
    history.replaceState(null, '', location.pathname + location.search);
    void openText(fromAddress);
  }
});

// En un equipo compartido, la ficha no queda abierta si el médico se va.
$effect(() => {
  if (view.name !== 'sheet') return;
  let timer = setTimeout(home, IDLE_MINUTES * 60_000);
  const restart = () => {
    clearTimeout(timer);
    timer = setTimeout(home, IDLE_MINUTES * 60_000);
  };
  const signs = ['pointerdown', 'keydown', 'scroll'] as const;
  for (const sign of signs) window.addEventListener(sign, restart, { passive: true });
  return () => {
    clearTimeout(timer);
    for (const sign of signs) window.removeEventListener(sign, restart);
  };
});
</script>

{#if view.name !== 'sheet'}
  <header class={{ 'on-yellow': view.name === 'landing' }}>
    <strong>chasqui</strong>
    <nav aria-label="Proyecto">
      <a href="./fhir/">Guía FHIR</a>
      <a href="https://github.com/DiegoFranciscoG/chasqui">Código</a>
    </nav>
  </header>
{/if}

{#if view.name === 'landing'}
  <Landing
    {failure}
    {busy}
    onScan={() => show({ name: 'scanning' })}
    onPhoto={openPhoto}
    onText={openText}
  />
{:else if view.name === 'scanning'}
  <Scanner onCode={openText} onClose={home} onFailure={fail} />
{:else if view.name === 'link'}
  <LinkForm
    link={view.info}
    {failure}
    {busy}
    onOpen={openShared}
    onClose={home}
  />
{:else}
  <Sheet opened={view.opened} now={view.now} onClose={home} />
{/if}

<style>
  header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    min-height: 4.5rem;
    padding: 0 clamp(1.25rem, 5vw, 5rem);
  }
  header strong {
    font-family: var(--display);
    font-size: 1.35rem;
    font-weight: 400;
    letter-spacing: -0.02em;
  }
  /* En la portada va encima de la imagen. */
  header.on-yellow {
    position: absolute;
    z-index: 1;
    width: 100%;
    background: none;
  }
  nav {
    display: flex;
    gap: 1.4rem;
    font-weight: 700;
  }
</style>

<script lang="ts">
import type { Opened } from '../lib/core';
import { alertSentence, identity, plainText, plural, sections, spokenDate, trust } from '../lib/format';
import { mainCord } from '../lib/wool';
import Cord from './Cord.svelte';

interface Props {
  opened: Opened;
  now: Date;
  /** La persona revisa la ficha que acaba de escribir. */
  own?: boolean;
  onClose: () => void;
}
let { opened, now, own = false, onClose }: Props = $props();
let copied = $state(false);
let person = $derived(opened.person);
let source = $derived(trust(opened, now));

async function copy() {
  await navigator.clipboard.writeText(plainText(opened, now));
  copied = true;
  setTimeout(() => (copied = false), 2500);
}

function save() {
  const url = URL.createObjectURL(new Blob([opened.fhir], { type: 'application/fhir+json' }));
  Object.assign(document.createElement('a'), { href: url, download: 'chasqui-ficha.json' }).click();
  URL.revokeObjectURL(url);
}
</script>

<main>
  <header class="on-yellow">
    <div class="person">
      <h1>{person.givenName} {person.familyName}</h1>
      <p class="identity">{identity(person, now)}</p>
      <p>
        Nació el {spokenDate(person.birthDate)}.
        {#if person.emergencyContact}
          En emergencia, llamar a {person.emergencyContact.name}: {person.emergencyContact.phone}
        {/if}
      </p>
    </div>
    <div class="actions no-print">
      <button class="button primary" onclick={onClose}>{own ? 'Volver a mi ficha' : 'Cerrar la ficha'}</button>
      <button class="button" onclick={copy}>{copied ? 'Copiado' : 'Copiar en texto'}</button>
      <button class="button" onclick={() => window.print()}>Imprimir</button>
      <button class="button" onclick={save}>Guardar FHIR</button>
    </div>
  </header>

  {#if opened.alerts.length}
    <div class="alarm" role="alert">
      <strong>Ojo con la medicación</strong>
      {#each opened.alerts as alert (alert.medicine + alert.because)}<p>{alertSentence(alert)}</p>{/each}
    </div>
  {/if}

  <div class="main-cord" style:background-image="url({mainCord})"></div>
  <div class="quipu">
    {#each sections(opened) as section (section.id)}<Cord {section} {own} />{/each}
  </div>

  <footer>
    <div class={{ warn: source.warn }}>
      <h2>{source.title}</h2>
      <p>{source.text}</p>
      {#if opened.skipped}
        <p>
          {plural(opened.skipped, 'dato venía', 'datos venían')} en un formato que esta página no muestra. Están en el archivo FHIR.
        </p>
      {/if}
    </div>
    <p>
      Los avisos comparan solo alergias y grupos ATC. No revisan interacciones ni dosis, y que no aparezcan no significa que la
      combinación sea segura.
    </p>
  </footer>
</main>

<style>
  header {
    display: flex;
    flex-wrap: wrap;
    gap: 1.6rem 3rem;
    justify-content: space-between;
    align-items: end;
    padding: clamp(1.5rem, 3vw, 2.6rem) clamp(1.25rem, 3vw, 3rem) 2.6rem;
  }
  h1 {
    max-width: 14em;
    font-size: clamp(2.1rem, 4.6vw, 4.1rem);
  }
  .identity {
    margin-top: 0.7rem;
    font-size: 1.35rem;
    font-weight: 700;
  }
  .actions {
    display: flex;
    flex-wrap: wrap;
    gap: 0.6rem;
  }
  .alarm {
    padding-inline: clamp(1.25rem, 3vw, 3rem);
    padding-bottom: 2.2rem;
  }

  /* La cuerda principal va montada entre la franja de color y la hoja, y de ella cuelgan las cinco partes. */
  .main-cord {
    position: relative;
    height: 38px;
    margin-top: -20px;
    background-repeat: repeat-x;
    background-position: center;
    background-size: auto 60px;
  }
  .quipu {
    display: grid;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    gap: 0 1.1rem;
    align-items: start;
    padding: 0 clamp(1.25rem, 3vw, 3rem);
  }
  footer {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 1.5rem clamp(1.5rem, 5vw, 5rem);
    margin: 3rem clamp(1.25rem, 3vw, 3rem) 3rem;
    padding-top: 1.6rem;
    border-top: 2px solid var(--ink);
  }
  footer h2 {
    margin-bottom: 0.5rem;
    font-size: 1.25rem;
    line-height: 1.15;
  }
  footer p {
    max-width: 38rem;
  }
  .warn {
    color: var(--allergies);
  }
  @media (max-width: 72rem) {
    .quipu {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
  }
  @media (max-width: 44rem) {
    .quipu,
    footer {
      grid-template-columns: minmax(0, 1fr);
    }
    .actions .button {
      flex: 1 1 calc(50% - 0.3rem);
      padding-inline: 0.5rem;
    }
  }
</style>

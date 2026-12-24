<script lang="ts">
import { type Draft, type Drawing, drawCard, type Suggestion, writeCard } from '../lib/core';
import { isReady, newAllergy, newCondition, newMedication, tidy, written } from '../lib/draft';
import { mainCord } from '../lib/wool';
import Cord from './Cord.svelte';
import Search from './Search.svelte';

interface Props {
  draft: Draft;
  /** Medicina elegida en la portada: abre directo sus detalles. */
  first: Suggestion | null;
  onRead: (code: string) => void;
  onClose: () => void;
}
let { draft = $bindable(), first, onRead, onClose }: Props = $props();

const BLOOD = ['O+', 'O-', 'A+', 'A-', 'B+', 'B-', 'AB+', 'AB-'];
const today = new Date().toISOString().slice(0, 10);
const address = `${location.host}${location.pathname}`.replace(/\/$/, '');

let medicine = $state<Suggestion | null>(null);
let strength = $state('');
let dosage = $state('');
let substance = $state<Suggestion | null>(null);
let severity = $state<'SEVERE' | 'MILD' | 'UNKNOWN'>('UNKNOWN');
let reaction = $state('');
let contact = $state(draft.person.emergencyContact ?? { name: '', phone: '' });
let made = $state<{ code: string; drawing: Drawing } | null>(null);
let failure = $state<string | null>(null);
let [allergies, medications, conditions] = $derived(written(draft));

$effect(() => {
  if (first) medicine = first;
});
$effect(() => {
  draft.person.emergencyContact = { ...contact };
});

// El código se vuelve a firmar con cada cambio. Si llega tarde uno viejo, se descarta.
let turn = 0;
$effect(() => {
  const current = tidy($state.snapshot(draft));
  const mine = ++turn;
  if (!isReady(current)) {
    made = null;
    failure = null;
    return;
  }
  const timer = setTimeout(async () => {
    try {
      const code = await writeCard(current);
      if (mine === turn) [made, failure] = [{ code, drawing: drawCard(code) }, null];
    } catch (error) {
      if (mine === turn) [made, failure] = [null, error instanceof Error ? error.message : 'Revisa los datos'];
    }
  }, 250);
  return () => clearTimeout(timer);
});

function addMedicine() {
  if (!medicine) return;
  draft.medications.push(newMedication(medicine, strength, dosage));
  draft.noMedications = false;
  medicine = null;
  strength = dosage = '';
}

function addAllergy() {
  if (!substance) return;
  draft.allergies.push(newAllergy(substance.concept, severity, reaction));
  draft.noKnownAllergies = false;
  substance = null;
  severity = 'UNKNOWN';
  reaction = '';
}

function addCondition({ concept }: Suggestion) {
  draft.conditions.push(newCondition(concept));
  draft.noConditions = false;
}

const without = <T extends { id: string }>(items: T[], id: string): T[] => items.filter((item) => item.id !== id);

/** Imagen con el código y, debajo, de quién es y dónde se lee: un código suelto no le dice nada a quien lo encuentra. */
function savePicture() {
  if (!made) return;
  const side = 1080;
  const margin = 60;
  const canvas = Object.assign(document.createElement('canvas'), { width: side, height: side + 170 });
  const pen = canvas.getContext('2d');
  if (!pen) return;
  pen.fillStyle = '#ffffff';
  pen.fillRect(0, 0, canvas.width, canvas.height);
  pen.fillStyle = '#16110d';
  pen.font = '56px "Special Gothic Expanded One", sans-serif';
  pen.fillText(`${draft.person.givenName} ${draft.person.familyName}`.trim(), margin, side + 50, side - 2 * margin);
  pen.font = '32px "Atkinson Hyperlegible Next Variable", sans-serif';
  pen.fillText(`Alergias y medicinas. Se lee en ${address}`, margin, side + 110, side - 2 * margin);
  const scale = (side - 2 * margin) / made.drawing.size;
  pen.setTransform(scale, 0, 0, scale, margin, margin);
  pen.fill(new Path2D(made.drawing.path));
  Object.assign(document.createElement('a'), {
    href: canvas.toDataURL('image/png'),
    download: 'chasqui-codigo.png',
  }).click();
}
</script>

<main>
  <div class="sheet">
    <section class="person on-yellow" aria-labelledby="person-title">
      <h1 id="person-title">Ata tus nudos</h1>
      <p>
        Cada cosa que anotas es un nudo en su cuerda, y el código cambia contigo. Nada sale de este navegador: al cerrar la página se
        borra, así que guarda el código antes de irte.
      </p>
      <div class="grid">
        <div class="field">
          <label for="given">Nombres</label>
          <input id="given" bind:value={draft.person.givenName} autocomplete="given-name" maxlength="60" />
        </div>
        <div class="field">
          <label for="family">Apellidos</label>
          <input id="family" bind:value={draft.person.familyName} autocomplete="family-name" maxlength="60" />
        </div>
        <div class="field">
          <label for="birth">Fecha de nacimiento</label>
          <input id="birth" type="date" min="1900-01-01" max={today} bind:value={draft.person.birthDate} autocomplete="bday" />
        </div>
        <div class="field">
          <label for="blood">Tipo de sangre</label>
          <select id="blood" bind:value={draft.person.bloodType}>
            <option value={null}>No sé</option>
            {#each BLOOD as type (type)}<option value={type}>{type}</option>{/each}
          </select>
        </div>
        <div class="field">
          <label for="contact">En una emergencia, llamar a</label>
          <input id="contact" bind:value={contact.name} autocomplete="off" maxlength="60" />
        </div>
        <div class="field">
          <label for="phone">Su teléfono</label>
          <input id="phone" type="tel" bind:value={contact.phone} autocomplete="off" maxlength="20" />
        </div>
      </div>
    </section>

    <div class="main-cord" style:background-image="url({mainCord})"></div>
    <div class="quipu">
      {#if allergies}
        <Cord section={allergies} onRemove={(id) => (draft.allergies = without(draft.allergies, id))}>
          {#if substance}
            <div class="details">
              <strong>{substance.concept.text}</strong>
              <div class="field">
                <label for="severity">¿Qué tan fuerte es?</label>
                <select id="severity" bind:value={severity}>
                  <option value="SEVERE">Grave: me faltó el aire o me hinché</option>
                  <option value="MILD">Leve</option>
                  <option value="UNKNOWN">No sé</option>
                </select>
              </div>
              <div class="field">
                <label for="reaction">¿Qué te pasa?</label>
                <input id="reaction" bind:value={reaction} maxlength="80" placeholder="ronchas, vómito" />
              </div>
              <button type="button" class="button primary" onclick={addAllergy}>Agregar alergia</button>
            </div>
          {:else}
            <Search id="allergen" kind="allergen" label="¿A qué tienes alergia?" onPick={(found) => (substance = found)} />
            {#if !draft.allergies.length}
              <label class="none"><input type="checkbox" bind:checked={draft.noKnownAllergies} /> No tengo alergias</label>
            {/if}
          {/if}
        </Cord>
      {/if}

      {#if medications}
        <Cord section={medications} onRemove={(id) => (draft.medications = without(draft.medications, id))}>
          {#if medicine}
            <div class="details">
              <strong>{medicine.concept.text}</strong>
              <div class="field">
                <label for="strength">Cantidad</label>
                <input id="strength" bind:value={strength} list="strengths" maxlength="40" />
                <datalist id="strengths">{#each medicine.strengths as option (option)}<option value={option}></option>{/each}</datalist>
              </div>
              <div class="field">
                <label for="dosage">Cómo la tomas</label>
                <input id="dosage" bind:value={dosage} maxlength="80" placeholder="1 tableta cada mañana" />
              </div>
              <button type="button" class="button primary" onclick={addMedicine}>Agregar medicina</button>
            </div>
          {:else}
            <Search id="medicine" kind="medicine" label="¿Qué medicina tomas?" onPick={(found) => (medicine = found)} />
            {#if !draft.medications.length}
              <label class="none"><input type="checkbox" bind:checked={draft.noMedications} /> No tomo medicinas</label>
            {/if}
          {/if}
        </Cord>
      {/if}

      {#if conditions}
        <Cord section={conditions} onRemove={(id) => (draft.conditions = without(draft.conditions, id))}>
          <Search id="condition" kind="condition" label="¿Qué enfermedad tienes?" onPick={addCondition} />
          {#if !draft.conditions.length}
            <label class="none"><input type="checkbox" bind:checked={draft.noConditions} /> No tengo enfermedades</label>
          {/if}
        </Cord>
      {/if}
    </div>
  </div>

  <aside aria-label="Tu código">
    <div class="code">
      {#if made}
        <svg viewBox="-4 -4 {made.drawing.size + 8} {made.drawing.size + 8}" role="img" aria-label="Código QR con tu ficha">
          <path d={made.drawing.path} shape-rendering="crispEdges" />
        </svg>
      {:else}
        <p>{failure ?? 'Con tu nombre, tu apellido y tu fecha de nacimiento aparece aquí tu código.'}</p>
      {/if}
    </div>
    <p>No lleva contraseña: quien lo escanee lee la ficha. Muéstralo a quien te atiende y no lo publiques.</p>
    <button class="button primary" disabled={!made} onclick={() => made && onRead(made.code)}>Ver lo que lee el médico</button>
    <button class="button" disabled={!made} onclick={savePicture}>Guardar el código</button>
    <button class="button" onclick={onClose}>Borrar y salir</button>
    <p class="notice">
      chasqui es un proyecto independiente. No reemplaza tu historia clínica y nadie externo ha revisado su seguridad. Lleva lo grave
      también en papel.
    </p>
  </aside>
</main>

<style>
  main {
    display: grid;
    grid-template-columns: minmax(0, 1fr) minmax(19rem, 24rem);
  }
  .person {
    padding: clamp(1.5rem, 3vw, 2.6rem) clamp(1.25rem, 3vw, 3rem) 3rem clamp(1.25rem, 5vw, 5rem);
  }
  h1 {
    font-size: clamp(2.6rem, 5.4vw, 4.8rem);
  }
  .person > p {
    max-width: 38rem;
    margin: 1rem 0 1.8rem;
    font-size: 1.12rem;
  }
  .grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(15rem, 1fr));
    gap: 1.1rem 1.25rem;
  }
  .person :is(input, select) {
    border-color: var(--black);
    background: #ffffff;
    color: var(--black);
    color-scheme: light;
  }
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
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 0 1.6rem;
    align-items: start;
    padding: 0 clamp(1.25rem, 3vw, 3rem) 3rem clamp(1.25rem, 5vw, 5rem);
  }
  .details {
    display: grid;
    gap: 0.9rem;
    padding: 1rem;
    background: var(--panel);
  }
  .none {
    display: flex;
    gap: 0.6rem;
    align-items: center;
    min-height: 3rem;
    font-weight: 700;
  }
  .none input {
    width: 1.35rem;
    height: 1.35rem;
    accent-color: var(--ink);
  }
  aside {
    display: grid;
    gap: 0.9rem;
    align-content: start;
    padding: clamp(1.5rem, 3vw, 2.6rem) clamp(1.25rem, 2.4vw, 2.2rem) 3rem;
    background: var(--crimson);
    color: #ffffff;
  }
  aside .button.primary {
    border-color: #ffffff;
    background: #ffffff;
    color: var(--black);
  }
  aside :focus-visible {
    outline-color: #ffffff;
  }
  .notice {
    margin-top: 0.6rem;
    font-size: 0.98rem;
  }
  .code {
    display: grid;
    place-items: center;
    aspect-ratio: 1;
    background: #ffffff;
    color: var(--black);
  }
  .code svg {
    display: block;
    width: 100%;
  }
  .code p {
    padding: 1.6rem;
    font-size: 1.2rem;
    font-weight: 700;
  }
  @media (min-width: 64rem) {
    aside {
      position: sticky;
      top: 0;
      min-height: 100svh;
    }
  }
  @media (max-width: 80rem) {
    .quipu {
      grid-template-columns: minmax(0, 1fr);
    }
  }
  @media (max-width: 64rem) {
    main {
      grid-template-columns: minmax(0, 1fr);
    }
  }
</style>

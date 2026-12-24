<script lang="ts">
import { onMount } from 'svelte';
import cover from '../../../art/portada.webp?url';
import { type Drawing, demoCard, drawCard } from '../lib/core';

interface Props {
  failure: string | null;
  busy: boolean;
  onScan: () => void;
  onPhoto: (photo: Blob) => void;
  onText: (text: string) => void;
}
let { failure, busy, onScan, onPhoto, onText }: Props = $props();
let pasted = $state('');
let demo = $state<{ code: string; drawing: Drawing } | null>(null);
let input: HTMLInputElement;

onMount(async () => {
  const code = await demoCard();
  demo = { code, drawing: drawCard(code) };
});

function choosePhoto() {
  const photo = input.files?.[0];
  if (photo) onPhoto(photo);
  input.value = '';
}
</script>

<main>
  <section class="cover on-yellow">
    <img src={cover} alt="Cinco cuerdas de lana de colores con nudos, atadas a una cuerda principal como en un quipu" />
    <div class="pitch">
      <h1>Lee los nudos</h1>
      <p>
        Tu paciente trae cinco cuerdas en el teléfono: alergias, medicinas, problemas, exámenes y vacunas. Cada nudo es algo que
        anotó. Escanea su código y las ves aquí, haya señal o no.
      </p>
      {#if failure}<p class="alarm" role="alert">{failure}</p>{/if}
      <div class="actions">
        <button class="button primary" onclick={onScan} disabled={busy}>Escanear el código</button>
        <button class="button" onclick={() => input.click()} disabled={busy}>Subir una foto</button>
        <input
          bind:this={input}
          class="visually-hidden"
          type="file"
          accept="image/*"
          tabindex="-1"
          aria-label="Foto del código"
          onchange={choosePhoto}
        />
      </div>
    </div>
  </section>

  <section class="demo">
    <div>
      <h2>Rosa Elena no existe. Su código sí.</h2>
      <p>
        Tiene 68 años, toma cuatro medicinas y la penicilina le hincha la cara. Todo eso está en este cuadro, firmado hace un
        momento por tu navegador. Ábrelo para ver cómo llega una ficha.
      </p>
      <button class="button" onclick={() => demo && onText(demo.code)} disabled={!demo || busy}>Abrir la ficha de Rosa Elena</button>
    </div>
    <div class="code">
      {#if demo}
        <svg viewBox="-4 -4 {demo.drawing.size + 8} {demo.drawing.size + 8}" role="img" aria-label="Código QR de la ficha de ejemplo">
          <path d={demo.drawing.path} shape-rendering="crispEdges" />
        </svg>
      {/if}
    </div>
  </section>

  <section class="trust">
    <h2>La firma dice que nadie lo cambió. No dice que sea cierto.</h2>
    <div class="columns">
      <p>
        Los datos los escribió el paciente en su teléfono. Sirven para saber qué preguntarle, sobre todo si llega solo, asustado o no
        recuerda los nombres.
      </p>
      <p>
        La ficha se abre dentro de este navegador y se cierra sola a los diez minutos sin uso. No queda copia. Si tu sistema lee FHIR,
        puedes guardar el archivo y cargarlo.
      </p>
      <form
        class="field"
        onsubmit={(event) => {
          event.preventDefault();
          onText(pasted);
        }}
      >
        <label for="paste">¿Te mandó un enlace en vez del código?</label>
        <div class="row">
          <input id="paste" bind:value={pasted} autocomplete="off" spellcheck="false" placeholder="shlink:/" />
          <button class="button primary" disabled={!pasted.trim() || busy}>Abrir</button>
        </div>
      </form>
    </div>
  </section>
</main>

<style>
  .cover {
    position: relative;
    display: grid;
    align-items: end;
    min-height: min(max(52rem, 64vw), 100svh);
    overflow: hidden;
  }
  .cover img {
    position: absolute;
    top: 3.4rem;
    right: 0;
    width: 100%;
    max-width: none;
    user-select: none;
    /* Funde los bordes con el fondo, menos arriba a la izquierda, donde la cuerda entra por la esquina. */
    mask:
      linear-gradient(90deg, #000 25%, transparent 45%) top / 100% 40% no-repeat,
      linear-gradient(transparent, #000 6%, #000 82%, transparent);
  }
  .pitch {
    position: relative;
    padding: 0 clamp(1.25rem, 5vw, 5rem) clamp(2rem, 5vw, 4rem);
  }
  h1 {
    max-width: 5em;
    font-size: clamp(3.6rem, 9.4vw, 9.5rem);
    line-height: 0.9;
  }
  .pitch p {
    max-width: min(33rem, 37vw);
    margin: 1.4rem 0 1.7rem;
    font-size: 1.22rem;
    line-height: 1.42;
  }
  .pitch .alarm {
    font-size: 1.05rem;
  }
  .actions {
    display: flex;
    flex-wrap: wrap;
    gap: 0.75rem;
  }
  .demo {
    display: grid;
    grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
    gap: clamp(2rem, 6vw, 6rem);
    align-items: center;
    padding: clamp(3rem, 7vw, 6.5rem) clamp(1.25rem, 5vw, 5rem);
    background: var(--crimson);
    color: #ffffff;
  }
  .demo h2,
  .trust h2 {
    font-size: clamp(2.1rem, 4.7vw, 4.5rem);
  }
  .demo p {
    max-width: 34rem;
    margin: 1.5rem 0 1.8rem;
    font-size: 1.15rem;
  }
  .demo :focus-visible {
    outline-color: #ffffff;
  }
  .code {
    aspect-ratio: 1;
    background: #ffffff;
  }
  .code svg {
    display: block;
    width: 100%;
  }
  .trust {
    padding: clamp(3rem, 7vw, 6.5rem) clamp(1.25rem, 5vw, 5rem);
  }
  .trust h2 {
    max-width: 17em;
  }
  .columns {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 2rem clamp(1.5rem, 4vw, 4rem);
    margin-top: 2.6rem;
  }
  .row {
    display: flex;
    gap: 0.5rem;
  }
  @media (max-width: 56rem) {
    .cover {
      min-height: 0;
    }
    .cover img {
      position: static;
      padding-top: 3.2rem;
      width: 168%;
      margin-left: -64%;
    }
    .pitch {
      margin-top: -3.5rem;
    }
    .pitch p {
      max-width: 33rem;
      margin: 1.1rem 0 1.4rem;
    }
    .actions .button {
      flex: 1 1 100%;
    }
    .demo,
    .columns {
      grid-template-columns: minmax(0, 1fr);
    }
  }
</style>
